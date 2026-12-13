package br.com.exemplo.teste.cenarios.casos;

import br.com.exemplo.teste.cenarios.suporte.RegistroDriver;
import br.com.exemplo.teste.cenarios.suporte.TransicaoRecebida;
import br.com.exemplo.teste.framework.execucao.Scenario;
import br.com.exemplo.teste.framework.execucao.ScenarioContext;
import org.springframework.stereotype.Component;

import static org.assertj.core.api.Assertions.assertThat;

/** Exemplo de cenário "na mão", sem o atalho avancar(): cada validação é um passo. */
@Component
public class PublicaTransicaoScenario implements Scenario {

    private final RegistroDriver registro;

    public PublicaTransicaoScenario(RegistroDriver registro) {
        this.registro = registro;
    }

    @Override
    public String name() {
        return "publica-transicao";
    }

    @Override
    public String description() {
        return "Criação do registro grava RECEBIDO no Mongo e publica a transição com o contrato esperado";
    }

    @Override
    public void execute(ScenarioContext ctx) throws Exception {
        String id = registro.novoRegistro(ctx);
        String eventoId = ctx.step("Publica REGISTRO_CRIADO na fila de entrada", () ->
                registro.enviar(id, "REGISTRO_CRIADO"));

        ctx.step("Registro gravado no Mongo como RECEBIDO", () ->
                assertThat(registro.aguardarProcessamento(id, eventoId).getString("estado"))
                        .isEqualTo("RECEBIDO"));

        ctx.step("Mensagem de saída com o contrato correto", () -> {
            TransicaoRecebida saida = registro.aguardarSaida(id);
            assertThat(saida.registroId()).isEqualTo(id);
            assertThat(saida.estadoAnterior()).isNull();
            assertThat(saida.estadoAtual()).isEqualTo("RECEBIDO");
            assertThat(saida.eventoId()).isEqualTo(eventoId);
        });
    }
}
