package br.com.exemplo.cucumber.support.simulador;

import org.bson.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * "WireMock caseiro" para ambientes onde não dá pra subir Docker.
 *
 * As respostas programadas e as chamadas recebidas ficam no MONGO, não em memória:
 * funciona com várias réplicas da aplicação de teste (o cenário programa na réplica A,
 * a chamada da API pode chegar na réplica B).
 *
 * O cenário PROGRAMA a resposta antes de disparar a mensagem:
 *     simulador.programar("autorizacoes", registroId, RespostaProgramada.of(422, ...));
 * O controller da API falsa pergunta o que responder:
 *     simulador.responder("autorizacoes", registroId, corpoRecebido);
 */
@Component
public class SimuladorHttp {

    private final MongoTemplate mongo;
    private final String colRespostas;
    private final String colChamadas;

    public SimuladorHttp(MongoTemplate mongo,
                         @Value("${teste.mongo.colecao-simulador-respostas:harness_simulador_respostas}") String colRespostas,
                         @Value("${teste.mongo.colecao-simulador-chamadas:harness_simulador_chamadas}") String colChamadas) {
        this.mongo = mongo;
        this.colRespostas = colRespostas;
        this.colChamadas = colChamadas;
        // TTL: o próprio Mongo apaga o que sobrar de execuções interrompidas
        Index ttl = new Index().on("criadoEm", Sort.Direction.ASC).expire(Duration.ofDays(1));
        mongo.indexOps(colRespostas).createIndex(ttl);
        mongo.indexOps(colChamadas).createIndex(ttl);
    }

    public void programar(String rota, String chave, RespostaProgramada resposta) {
        mongo.save(new Document("_id", id(rota, chave))
                .append("status", resposta.status())
                .append("corpo", resposta.corpo())
                .append("atrasoMs", resposta.atraso().toMillis())
                .append("criadoEm", new Date()), colRespostas);
    }

    public ResponseEntity<Object> responder(String rota, String chave, String corpoRecebido) {
        mongo.insert(new Document("rota", rota)
                .append("chave", chave)
                .append("corpo", corpoRecebido)
                .append("criadoEm", new Date()), colChamadas);

        Document resposta = mongo.findById(id(rota, chave), Document.class, colRespostas);
        if (resposta == null) {
            // explícito: sem programação, o cenário quebra com uma mensagem clara
            return ResponseEntity.status(501)
                    .body(Map.of("erro", "Nenhuma resposta programada para " + rota + " / " + chave));
        }
        dormir(resposta.get("atrasoMs", Number.class).longValue());
        return ResponseEntity.status(resposta.getInteger("status")).body(resposta.get("corpo"));
    }

    public List<String> chamadasRecebidas(String rota, String chave) {
        return mongo.find(doRegistro(rota, chave).with(Sort.by("criadoEm")), Document.class, colChamadas)
                .stream().map(d -> d.getString("corpo")).toList();
    }

    public void limpar(String rota, String chave) {
        mongo.remove(Query.query(Criteria.where("_id").is(id(rota, chave))), colRespostas);
        mongo.remove(doRegistro(rota, chave), colChamadas);
    }

    private static Query doRegistro(String rota, String chave) {
        return Query.query(Criteria.where("rota").is(rota).and("chave").is(chave));
    }

    private static String id(String rota, String chave) {
        return rota + "|" + chave;
    }

    private static void dormir(long ms) {
        if (ms <= 0) return;
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
