package br.com.exemplo.teste.cenarios.suporte;

import br.com.exemplo.teste.framework.execucao.ScenarioContext;
import br.com.exemplo.teste.framework.simulador.RespostaProgramada;
import br.com.exemplo.teste.framework.simulador.SimuladorHttp;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * API externa de autorização, falsa.
 * A aplicação testada chega aqui porque API_AUTORIZACAO_URL aponta para
 * http://teste-automatizado:8080/simulador
 *
 * Os cenários usam aceitar/negar/falhar para escolher a resposta de cada registro.
 */
@RestController
@RequestMapping("/simulador/autorizacoes")
public class AutorizacaoSimulada {

    private static final String ROTA = "autorizacoes";

    private final SimuladorHttp simulador;
    private final ObjectMapper mapper;

    public AutorizacaoSimulada(SimuladorHttp simulador, ObjectMapper mapper) {
        this.simulador = simulador;
        this.mapper = mapper;
    }

    // ---- endpoint que a aplicação testada chama ----

    @PostMapping
    public ResponseEntity<Object> autorizar(@RequestBody String corpo) throws Exception {
        JsonNode pedido = mapper.readTree(corpo);
        return simulador.responder(ROTA, pedido.path("registroId").asText(), corpo);
    }

    // ---- o que os cenários usam ----

    public void aceitar(ScenarioContext ctx, String registroId) {
        programar(ctx, registroId, RespostaProgramada.of(200, Map.of("status", "ACEITO")));
    }

    public void negar(ScenarioContext ctx, String registroId) {
        programar(ctx, registroId, RespostaProgramada.of(422, Map.of("status", "NEGADO")));
    }

    public void falhar(ScenarioContext ctx, String registroId) {
        programar(ctx, registroId, RespostaProgramada.of(500, Map.of("erro", "falha simulada")));
    }

    public List<String> chamadasRecebidas(String registroId) {
        return simulador.chamadasRecebidas(ROTA, registroId);
    }

    private void programar(ScenarioContext ctx, String registroId, RespostaProgramada resposta) {
        simulador.programar(ROTA, registroId, resposta);
        ctx.onCleanup(() -> simulador.limpar(ROTA, registroId));
    }
}
