package br.com.exemplo.cucumber.steps;

import br.com.exemplo.cucumber.dominio.ContextoDoCenario;
import br.com.exemplo.cucumber.dominio.RegistroDriver;
import br.com.exemplo.cucumber.dominio.TransicaoRecebida;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import org.bson.Document;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Steps de registro: fila de entrada, Mongo e fila de saída. */
public class RegistroSteps {

    /** Caminho feliz da máquina de estado: estado -> evento que leva até ele. */
    private static final Map<String, String> CAMINHO = new LinkedHashMap<>();
    static {
        CAMINHO.put("RECEBIDO", "REGISTRO_CRIADO");
        CAMINHO.put("VALIDADO", "VALIDACAO_CONCLUIDA");
        CAMINHO.put("APURADO", "APURACAO_CONCLUIDA");
    }

    private final ContextoDoCenario contexto;
    private final RegistroDriver registro;
    private final ObjectMapper mapper;

    public RegistroSteps(ContextoDoCenario contexto, RegistroDriver registro, ObjectMapper mapper) {
        this.contexto = contexto;
        this.registro = registro;
        this.mapper = mapper;
    }

    // ---------- Dado ----------

    /** Prepara o registro publicando os eventos do caminho feliz até o estado pedido. */
    @Dado("um registro no estado {string}")
    public void umRegistroNoEstado(String estadoDesejado) {
        assertThat(CAMINHO).as("estado sem caminho de preparação").containsKey(estadoDesejado);

        for (Map.Entry<String, String> passo : CAMINHO.entrySet()) {
            registro.publicarEAguardarSucesso(contexto.registroId(), passo.getValue());
            registro.aguardarSaida(contexto.registroId()); // consome a saída da preparação
            if (passo.getKey().equals(estadoDesejado)) {
                return;
            }
        }
    }

    // ---------- Quando ----------

    @Quando("o evento {string} é publicado na fila de entrada")
    public void oEventoEPublicado(String tipoEvento) {
        contexto.ultimoEventoId(registro.publicar(contexto.registroId(), tipoEvento));
    }

    // ---------- Então ----------

    @Entao("o processamento do evento termina com sucesso")
    public void oProcessamentoTerminaComSucesso() {
        Document fim = registro.aguardarFimDoProcessamento(contexto.registroId(), contexto.ultimoEventoId());
        assertThat(fim.getString("status"))
                .as("status do processamento (%s)", fim.getString("detalhe"))
                .isEqualTo("SUCESSO");
    }

    @Entao("o processamento do evento termina com falha contendo {string}")
    public void oProcessamentoTerminaComFalha(String trecho) {
        Document fim = registro.aguardarFimDoProcessamento(contexto.registroId(), contexto.ultimoEventoId());
        assertThat(fim.getString("status")).isEqualTo("FALHA");
        assertThat(fim.getString("detalhe")).contains(trecho);
    }

    @Entao("o registro está no estado {string} no Mongo")
    public void oRegistroEstaNoEstado(String estado) {
        assertThat(registro.registro(contexto.registroId()).getString("estado")).isEqualTo(estado);
    }

    @Entao("o histórico do registro tem {int} transições")
    public void oHistoricoTemTransicoes(int quantidade) {
        assertThat(registro.registro(contexto.registroId()).getList("historico", Document.class))
                .hasSize(quantidade);
    }

    @Entao("é publicada uma mensagem de saída com o estado {string}")
    public void ePublicadaMensagemDeSaida(String estado) {
        TransicaoRecebida saida = registro.aguardarSaida(contexto.registroId());
        contexto.ultimaSaida(saida);
        assertThat(saida.estadoAtual()).isEqualTo(estado);
        assertThat(saida.eventoId()).as("eventoId da saída").isEqualTo(contexto.ultimoEventoId());
    }

    @Entao("nenhuma mensagem de saída é publicada")
    public void nenhumaMensagemDeSaida() {
        // O marcador de fim já foi verificado: a saída, se existisse, já estaria na fila.
        registro.garantirSemSaida(contexto.registroId(), Duration.ofSeconds(1));
    }

    /**
     * Valida campo a campo a última mensagem de saída. Valores especiais:
     * {registro do cenário}, {último evento}, {nulo}
     */
    @Entao("a mensagem de saída tem os campos:")
    public void aMensagemDeSaidaTemOsCampos(DataTable tabela) {
        Map<String, Object> saida = mapper.convertValue(contexto.ultimaSaida(), Map.class);

        tabela.asMaps().forEach(linha -> {
            String campo = linha.get("campo");
            assertThat(saida).as("campos da mensagem").containsKey(campo);
            assertThat(saida.get(campo)).as("campo %s", campo).isEqualTo(resolver(linha.get("valor")));
        });
    }

    private Object resolver(String valor) {
        return switch (valor) {
            case "{registro do cenário}" -> contexto.registroId();
            case "{último evento}" -> contexto.ultimoEventoId();
            case "{nulo}" -> null;
            default -> valor;
        };
    }
}
