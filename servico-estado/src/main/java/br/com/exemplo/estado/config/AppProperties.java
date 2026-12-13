package br.com.exemplo.estado.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Tudo que muda entre ambientes vem daqui (variáveis de ambiente no application.yml). */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        ServiceBus servicebus,
        String filaEntrada,
        String filaSaida,
        String mongoCollection,
        ApiAutorizacao apiAutorizacao) {

    public record ServiceBus(String connectionString) {}

    public record ApiAutorizacao(String url, Duration timeout) {}
}
