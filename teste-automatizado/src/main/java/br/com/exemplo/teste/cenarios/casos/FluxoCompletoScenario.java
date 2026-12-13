package br.com.exemplo.teste.cenarios.casos;

import br.com.exemplo.teste.cenarios.suporte.AutorizacaoSimulada;
import br.com.exemplo.teste.cenarios.suporte.RegistroDriver;
import br.com.exemplo.teste.framework.execucao.Scenario;
import br.com.exemplo.teste.framework.execucao.ScenarioContext;
import org.bson.Document;
import org.springframework.stereotype.Component;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Component
public class FluxoCompletoScenario implements Scenario {

    private final RegistroDriver registro;
    private final AutorizacaoSimulada autorizacao;

    public FluxoCompletoScenario(RegistroDriver registro, AutorizacaoSimulada autorizacao) {
        this.registro = registro;
        this.autorizacao = autorizacao;
    }

    @Override
    public String name() {
        return "fluxo-completo";
    }

    @Override
    public String description() {
        return "Registro percorre todos os estados até LIQUIDADO, publicando cada transição";
    }

    @Override
    public void execute(ScenarioContext ctx) throws Exception {
        String id = registro.novoRegistro(ctx);
        autorizacao.aceitar(ctx, id); // API externa vai responder 200 para este registro

        registro.avancar(ctx, id, "REGISTRO_CRIADO", "RECEBIDO");
        registro.avancar(ctx, id, "VALIDACAO_CONCLUIDA", "VALIDADO");
        registro.avancar(ctx, id, "APURACAO_CONCLUIDA", "APURADO");
        registro.avancar(ctx, id, "LIQUIDACAO_CONCLUIDA", "LIQUIDADO");

        ctx.step("Histórico tem as 4 transições", () -> {
            Document doc = registro.buscar(id).orElseThrow();
            assertThat(doc.getList("historico", Document.class)).hasSize(4);
            assertThat(doc.getList("historico", Document.class).stream().map(t -> t.getString("para")))
                    .containsExactlyElementsOf(List.of("RECEBIDO", "VALIDADO", "APURADO", "LIQUIDADO"));
        });
    }
}
