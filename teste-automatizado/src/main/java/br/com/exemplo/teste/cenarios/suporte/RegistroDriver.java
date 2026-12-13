package br.com.exemplo.teste.cenarios.suporte;

import br.com.exemplo.teste.framework.banco.DocumentStore;
import br.com.exemplo.teste.framework.execucao.ScenarioContext;
import br.com.exemplo.teste.framework.mensageria.MessageBus;
import org.bson.Document;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Ações de negócio reutilizáveis pelos cenários: enviar evento, esperar o
 * processamento no Mongo, ler a mensagem de saída.
 * Os cenários falam a língua do domínio; os detalhes técnicos ficam aqui.
 */
@Component
public class RegistroDriver {

    private final MessageBus bus;
    private final DocumentStore store;
    private final AlvoProperties alvo;

    public RegistroDriver(MessageBus bus, DocumentStore store, AlvoProperties alvo) {
        this.bus = bus;
        this.store = store;
        this.alvo = alvo;
    }

    /** Gera um registroId exclusivo do cenário e agenda a limpeza no Mongo ao final. */
    public String novoRegistro(ScenarioContext ctx) {
        String registroId = "TESTE-" + ctx.runId();
        ctx.onCleanup(() -> store.deleteById(alvo.collection(), registroId));
        return registroId;
    }

    /** Publica o evento na fila de entrada e devolve o eventoId gerado. */
    public String enviar(String registroId, String tipoEvento) {
        EventoPayload evento = EventoPayload.of(registroId, tipoEvento);
        bus.publish(alvo.filaEntrada(), evento, registroId);
        return evento.eventoId();
    }

    /**
     * Espera o marcador de fim desse evento e exige SUCESSO.
     * Se a aplicação gravou FALHA, o cenário quebra NA HORA, com o motivo, sem esperar o timeout.
     */
    public Document aguardarProcessamento(String registroId, String eventoId) {
        Document doc = aguardarFim(registroId, eventoId);
        Document fim = marcador(doc, eventoId).orElseThrow();
        if (!"SUCESSO".equals(fim.getString("status"))) {
            throw new AssertionError("Processamento do evento " + eventoId + " falhou: " + fim.getString("detalhe"));
        }
        return doc;
    }

    /** Para cenários de erro: espera o marcador de fim e devolve o marcador (sucesso ou falha). */
    public Document aguardarMarcadorDeFim(String registroId, String eventoId) {
        return marcador(aguardarFim(registroId, eventoId), eventoId).orElseThrow();
    }

    /** Polling no Mongo até existir o marcador de fim desse eventoId (ou estourar o timeout). */
    private Document aguardarFim(String registroId, String eventoId) {
        return await("fim do processamento do evento " + eventoId)
                .atMost(alvo.timeout())
                .pollInterval(Duration.ofMillis(200))
                .until(() -> store.findById(alvo.collection(), registroId)
                                .filter(doc -> marcador(doc, eventoId).isPresent()),
                        Optional::isPresent)
                .get();
    }

    private static Optional<Document> marcador(Document doc, String eventoId) {
        return doc.getList("processamentos", Document.class, List.of()).stream()
                .filter(p -> eventoId.equals(p.getString("eventoId")))
                .findFirst();
    }

    /** Lê a próxima mensagem de saída desse registro; falha se não chegar no timeout. */
    public TransicaoRecebida aguardarSaida(String registroId) {
        return bus.receive(alvo.filaSaida(), registroId, TransicaoRecebida.class, alvo.timeout())
                .orElseThrow(() -> new AssertionError("Nenhuma mensagem de saída para " + registroId));
    }

    /** Garante que NÃO chega mensagem de saída nesse intervalo. */
    public void garantirSemSaida(String registroId, Duration espera) {
        Optional<String> msg = bus.receive(alvo.filaSaida(), registroId, String.class, espera);
        assertThat(msg).as("mensagem de saída inesperada").isEmpty();
    }

    public Optional<Document> buscar(String registroId) {
        return store.findById(alvo.collection(), registroId);
    }

    /**
     * Atalho para o caminho feliz: envia o evento, espera o estado no Mongo
     * e a mensagem de saída correspondente.
     */
    public void avancar(ScenarioContext ctx, String registroId, String tipoEvento, String estadoEsperado) throws Exception {
        ctx.step("Envia " + tipoEvento + " e espera estado " + estadoEsperado, () -> {
            String eventoId = enviar(registroId, tipoEvento);

            Document doc = aguardarProcessamento(registroId, eventoId);
            assertThat(doc.getString("estado")).isEqualTo(estadoEsperado);

            TransicaoRecebida saida = aguardarSaida(registroId);
            assertThat(saida.estadoAtual()).isEqualTo(estadoEsperado);
            assertThat(saida.eventoId()).isEqualTo(eventoId);
        });
    }
}
