package br.com.exemplo.cucumber.dominio;

import br.com.exemplo.cucumber.support.banco.DocumentStore;
import br.com.exemplo.cucumber.support.mensageria.MessageBus;
import org.bson.Document;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Ações de negócio reutilizáveis pelos steps: publicar evento, esperar o fim do
 * processamento no Mongo, ler a mensagem de saída. Os steps ficam curtos e os
 * detalhes técnicos ficam aqui.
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

    /** Publica o evento na fila de entrada e devolve o eventoId gerado. */
    public String publicar(String registroId, String tipoEvento) {
        EventoPayload evento = EventoPayload.of(registroId, tipoEvento);
        bus.publish(alvo.filaEntrada(), evento, registroId);
        return evento.eventoId();
    }

    /**
     * Polling no Mongo até a aplicação gravar o marcador de fim desse evento
     * (SUCESSO ou FALHA). Devolve o marcador. Sem sleep.
     */
    public Document aguardarFimDoProcessamento(String registroId, String eventoId) {
        Document doc = await("fim do processamento do evento " + eventoId)
                .atMost(alvo.timeout())
                .pollInterval(Duration.ofMillis(200))
                .until(() -> store.findById(alvo.collection(), registroId)
                                .filter(d -> marcador(d, eventoId).isPresent()),
                        Optional::isPresent)
                .get();
        return marcador(doc, eventoId).orElseThrow();
    }

    /** Atalho: publica, espera o fim e exige SUCESSO. */
    public String publicarEAguardarSucesso(String registroId, String tipoEvento) {
        String eventoId = publicar(registroId, tipoEvento);
        Document fim = aguardarFimDoProcessamento(registroId, eventoId);
        assertThat(fim.getString("status"))
                .as("processamento de %s (%s)", tipoEvento, fim.getString("detalhe"))
                .isEqualTo("SUCESSO");
        return eventoId;
    }

    public Document registro(String registroId) {
        return store.findById(alvo.collection(), registroId)
                .orElseThrow(() -> new AssertionError("Registro " + registroId + " não existe no Mongo"));
    }

    /** Próxima mensagem de saída desse registro; falha se não chegar no timeout. */
    public TransicaoRecebida aguardarSaida(String registroId) {
        return bus.receive(alvo.filaSaida(), registroId, TransicaoRecebida.class, alvo.timeout())
                .orElseThrow(() -> new AssertionError("Nenhuma mensagem de saída para " + registroId));
    }

    /** Garante que NÃO chega mensagem de saída nesse intervalo. */
    public void garantirSemSaida(String registroId, Duration espera) {
        assertThat(bus.receive(alvo.filaSaida(), registroId, String.class, espera))
                .as("mensagem de saída inesperada")
                .isEmpty();
    }

    public void remover(String registroId) {
        store.deleteById(alvo.collection(), registroId);
    }

    private static Optional<Document> marcador(Document doc, String eventoId) {
        return doc.getList("processamentos", Document.class, List.of()).stream()
                .filter(p -> eventoId.equals(p.getString("eventoId")))
                .findFirst();
    }
}
