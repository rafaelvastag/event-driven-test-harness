package br.com.exemplo.cucumber.dominio;

import io.cucumber.spring.ScenarioScope;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Estado de UM cenário, compartilhado entre as classes de steps.
 * @ScenarioScope: o Cucumber cria uma instância nova a cada cenário.
 */
@Component
@ScenarioScope
public class ContextoDoCenario {

    private final String registroId = "TESTE-" + UUID.randomUUID();
    private String ultimoEventoId;
    private TransicaoRecebida ultimaSaida;

    /** ID exclusivo do cenário: chave do registro e correlationId das mensagens. */
    public String registroId() { return registroId; }

    public String ultimoEventoId() {
        if (ultimoEventoId == null) {
            throw new IllegalStateException("Nenhum evento foi publicado neste cenário");
        }
        return ultimoEventoId;
    }

    public void ultimoEventoId(String eventoId) { this.ultimoEventoId = eventoId; }

    public TransicaoRecebida ultimaSaida() {
        if (ultimaSaida == null) {
            throw new IllegalStateException("Nenhuma mensagem de saída foi lida neste cenário");
        }
        return ultimaSaida;
    }

    public void ultimaSaida(TransicaoRecebida saida) { this.ultimaSaida = saida; }
}
