package br.com.exemplo.teste.cenarios.casos;

import br.com.exemplo.teste.cenarios.suporte.AutorizacaoSimulada;
import br.com.exemplo.teste.cenarios.suporte.RegistroDriver;
import br.com.exemplo.teste.framework.execucao.Scenario;
import br.com.exemplo.teste.framework.execucao.ScenarioContext;
import org.springframework.stereotype.Component;

import static org.assertj.core.api.Assertions.assertThat;

@Component
public class LiquidacaoNegadaScenario implements Scenario {

    private final RegistroDriver registro;
    private final AutorizacaoSimulada autorizacao;

    public LiquidacaoNegadaScenario(RegistroDriver registro, AutorizacaoSimulada autorizacao) {
        this.registro = registro;
        this.autorizacao = autorizacao;
    }

    @Override
    public String name() {
        return "liquidacao-negada";
    }

    @Override
    public String description() {
        return "API externa responde 422: registro vai para LIQUIDACAO_NEGADA";
    }

    @Override
    public void execute(ScenarioContext ctx) throws Exception {
        String id = registro.novoRegistro(ctx);
        autorizacao.negar(ctx, id); // API externa vai responder 422 para este registro

        registro.avancar(ctx, id, "REGISTRO_CRIADO", "RECEBIDO");
        registro.avancar(ctx, id, "VALIDACAO_CONCLUIDA", "VALIDADO");
        registro.avancar(ctx, id, "APURACAO_CONCLUIDA", "APURADO");
        registro.avancar(ctx, id, "LIQUIDACAO_CONCLUIDA", "LIQUIDACAO_NEGADA");

        ctx.step("API externa chamada uma única vez com o registro", () -> {
            assertThat(autorizacao.chamadasRecebidas(id)).hasSize(1);
            assertThat(autorizacao.chamadasRecebidas(id).get(0)).contains(id);
        });
    }
}
