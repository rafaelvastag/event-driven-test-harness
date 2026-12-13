package br.com.exemplo.teste.cenarios.casos;

import br.com.exemplo.teste.cenarios.suporte.RegistroDriver;
import br.com.exemplo.teste.framework.execucao.Scenario;
import br.com.exemplo.teste.framework.execucao.ScenarioContext;
import org.bson.Document;
import org.springframework.stereotype.Component;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@Component
public class EventoDuplicadoScenario implements Scenario {

    private final RegistroDriver registro;

    public EventoDuplicadoScenario(RegistroDriver registro) {
        this.registro = registro;
    }

    @Override
    public String name() {
        return "evento-duplicado";
    }

    @Override
    public String description() {
        return "Mesmo evento recebido duas vezes não gera nova transição nem nova mensagem";
    }

    @Override
    public void execute(ScenarioContext ctx) throws Exception {
        String id = registro.novoRegistro(ctx);

        registro.avancar(ctx, id, "REGISTRO_CRIADO", "RECEBIDO");
        registro.avancar(ctx, id, "VALIDACAO_CONCLUIDA", "VALIDADO");

        ctx.step("Reenvia VALIDACAO_CONCLUIDA: estado e histórico não mudam", () -> {
            String eventoId = registro.enviar(id, "VALIDACAO_CONCLUIDA");
            Document doc = registro.aguardarProcessamento(id, eventoId);

            assertThat(doc.getString("estado")).isEqualTo("VALIDADO");
            assertThat(doc.getList("historico", Document.class)).hasSize(2);
        });

        ctx.step("Nenhuma mensagem de saída para o duplicado", () ->
                registro.garantirSemSaida(id, Duration.ofSeconds(1)));
    }
}
