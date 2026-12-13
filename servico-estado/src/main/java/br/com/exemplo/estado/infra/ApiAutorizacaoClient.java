package br.com.exemplo.estado.infra;

import br.com.exemplo.estado.config.AppProperties;
import br.com.exemplo.estado.dominio.Estado;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * Cliente da API externa de autorização. A URL vem de API_AUTORIZACAO_URL:
 * em produção aponta para a API real; no teste, para o simulador da aplicação de teste.
 *
 * 200 -> LIQUIDADO | 422 -> LIQUIDACAO_NEGADA | qualquer outra coisa -> erro
 */
@Component
public class ApiAutorizacaoClient {

    private final RestClient rest;

    public ApiAutorizacaoClient(AppProperties props) {
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(props.apiAutorizacao().timeout());
        this.rest = RestClient.builder()
                .baseUrl(props.apiAutorizacao().url())
                .requestFactory(factory)
                .build();
    }

    public Estado decidirLiquidacao(String registroId) {
        return rest.post()
                .uri("/autorizacoes")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new PedidoAutorizacao(registroId))
                .exchange((request, response) -> switch (response.getStatusCode().value()) {
                    case 200 -> Estado.LIQUIDADO;
                    case 422 -> Estado.LIQUIDACAO_NEGADA;
                    default -> throw new IllegalStateException(
                            "API de autorização respondeu HTTP " + response.getStatusCode().value());
                });
    }

    record PedidoAutorizacao(String registroId) {}
}
