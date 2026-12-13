package br.com.exemplo.teste.cenarios.casos;

import br.com.exemplo.teste.cenarios.suporte.AutorizacaoSimulada;
import br.com.exemplo.teste.cenarios.suporte.RegistroDriver;
import br.com.exemplo.teste.framework.execucao.Scenario;
import br.com.exemplo.teste.framework.execucao.ScenarioContext;
import org.bson.Document;
import org.springframework.stereotype.Component;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@Component
public class ApiExternaComErroScenario implements Scenario {

    private final RegistroDriver registro;
    private final AutorizacaoSimulada autorizacao;

    public ApiExternaComErroScenario(RegistroDriver registro, AutorizacaoSimulada autorizacao) {
        this.registro = registro;
        this.autorizacao = autorizacao;
    }

    @Override
    public String name() {
        return "api-externa-com-erro";
    }

    @Override
    public String description() {
        return "API externa responde 500: processamento registra FALHA e o estado não muda";
    }

    @Override
    public void execute(ScenarioContext ctx) throws Exception {
        String id = registro.novoRegistro(ctx);
        autorizacao.falhar(ctx, id); // API externa vai responder 500 para este registro

        registro.avancar(ctx, id, "REGISTRO_CRIADO", "RECEBIDO");
        registro.avancar(ctx, id, "VALIDACAO_CONCLUIDA", "VALIDADO");
        registro.avancar(ctx, id, "APURACAO_CONCLUIDA", "APURADO");

        String eventoId = ctx.step("Envia LIQUIDACAO_CONCLUIDA", () ->
                registro.enviar(id, "LIQUIDACAO_CONCLUIDA"));

        ctx.step("Marcador de fim registra FALHA com o motivo", () -> {
            Document fim = registro.aguardarMarcadorDeFim(id, eventoId);
            assertThat(fim.getString("status")).isEqualTo("FALHA");
            assertThat(fim.getString("detalhe")).contains("HTTP 500");
        });

        ctx.step("Estado continua APURADO e nada é publicado", () -> {
            assertThat(registro.buscar(id).orElseThrow().getString("estado")).isEqualTo("APURADO");
            registro.garantirSemSaida(id, Duration.ofSeconds(1));
        });
    }
}
