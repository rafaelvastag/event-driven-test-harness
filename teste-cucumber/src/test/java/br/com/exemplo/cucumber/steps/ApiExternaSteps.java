package br.com.exemplo.cucumber.steps;

import br.com.exemplo.cucumber.dominio.AutorizacaoSimulada;
import br.com.exemplo.cucumber.dominio.ContextoDoCenario;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Entao;

import static org.assertj.core.api.Assertions.assertThat;

/** Steps da API externa simulada. */
public class ApiExternaSteps {

    private final ContextoDoCenario contexto;
    private final AutorizacaoSimulada autorizacao;

    public ApiExternaSteps(ContextoDoCenario contexto, AutorizacaoSimulada autorizacao) {
        this.contexto = contexto;
        this.autorizacao = autorizacao;
    }

    /** Programa a resposta ANTES de publicar o evento: ACEITO (200), NEGADO (422) ou ERRO (500). */
    @Dado("que a API de autorização vai responder {string}")
    public void queAApiVaiResponder(String resposta) {
        autorizacao.programar(contexto.registroId(), resposta);
    }

    @Entao("a API de autorização foi chamada {int} vez(es)")
    public void aApiFoiChamada(int vezes) {
        assertThat(autorizacao.chamadasRecebidas(contexto.registroId())).hasSize(vezes);
    }
}
