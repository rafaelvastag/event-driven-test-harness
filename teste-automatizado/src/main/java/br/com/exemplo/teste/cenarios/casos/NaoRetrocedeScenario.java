package br.com.exemplo.teste.cenarios.casos;

import br.com.exemplo.teste.cenarios.suporte.RegistroDriver;
import br.com.exemplo.teste.framework.execucao.Scenario;
import br.com.exemplo.teste.framework.execucao.ScenarioContext;
import org.bson.Document;
import org.springframework.stereotype.Component;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@Component
public class NaoRetrocedeScenario implements Scenario {

    private final RegistroDriver registro;

    public NaoRetrocedeScenario(RegistroDriver registro) {
        this.registro = registro;
    }

    @Override
    public String name() {
        return "nao-retrocede";
    }

    @Override
    public String description() {
        return "Evento de um estado anterior é ignorado: a máquina nunca volta";
    }

    @Override
    public void execute(ScenarioContext ctx) throws Exception {
        String id = registro.novoRegistro(ctx);

        registro.avancar(ctx, id, "REGISTRO_CRIADO", "RECEBIDO");
        registro.avancar(ctx, id, "VALIDACAO_CONCLUIDA", "VALIDADO");
        registro.avancar(ctx, id, "APURACAO_CONCLUIDA", "APURADO");

        ctx.step("Envia VALIDACAO_CONCLUIDA (estado anterior): continua APURADO", () -> {
            String eventoId = registro.enviar(id, "VALIDACAO_CONCLUIDA");
            Document doc = registro.aguardarProcessamento(id, eventoId);

            assertThat(doc.getString("estado")).isEqualTo("APURADO");
            assertThat(doc.getList("historico", Document.class)).hasSize(3);
        });

        ctx.step("Nenhuma mensagem de saída para o evento ignorado", () ->
                registro.garantirSemSaida(id, Duration.ofSeconds(1)));
    }
}
