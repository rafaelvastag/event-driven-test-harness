package br.com.exemplo.cucumber.dominio;

import br.com.exemplo.cucumber.support.simulador.RespostaProgramada;
import br.com.exemplo.cucumber.support.simulador.SimuladorHttp;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * API externa de autorização, falsa. Sobe junto com os testes (porta server.port).
 * A aplicação testada chega aqui com API_AUTORIZACAO_URL=http://<host-dos-testes>:8080/simulador
 */
@RestController
@RequestMapping("/simulador/autorizacoes")
public class AutorizacaoSimulada {

    private static final String ROTA = "autorizacoes";

    /** Respostas que os .feature podem pedir. */
    private static final Map<String, RespostaProgramada> RESPOSTAS = Map.of(
            "ACEITO", RespostaProgramada.of(200, Map.of("status", "ACEITO")),
            "NEGADO", RespostaProgramada.of(422, Map.of("status", "NEGADO")),
            "ERRO", RespostaProgramada.of(500, Map.of("erro", "falha simulada")));

    private final SimuladorHttp simulador;
    private final ObjectMapper mapper;

    public AutorizacaoSimulada(SimuladorHttp simulador, ObjectMapper mapper) {
        this.simulador = simulador;
        this.mapper = mapper;
    }

    // ---- endpoint que a aplicação testada chama ----

    @PostMapping
    public ResponseEntity<Object> autorizar(@RequestBody String corpo) throws Exception {
        String registroId = mapper.readTree(corpo).path("registroId").asText();
        return simulador.responder(ROTA, registroId, corpo);
    }

    // ---- o que os steps usam ----

    public void programar(String registroId, String resposta) {
        RespostaProgramada programada = RESPOSTAS.get(resposta.toUpperCase());
        if (programada == null) {
            throw new IllegalArgumentException("Resposta desconhecida: " + resposta + ". Use " + RESPOSTAS.keySet());
        }
        simulador.programar(ROTA, registroId, programada);
    }

    public List<String> chamadasRecebidas(String registroId) {
        return simulador.chamadasRecebidas(ROTA, registroId);
    }

    public void limpar(String registroId) {
        simulador.limpar(ROTA, registroId);
    }
}
