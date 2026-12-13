package br.com.exemplo.teste.cenarios.suporte;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Onde a aplicação testada lê, escreve e grava. Vem das variáveis de ambiente. */
@ConfigurationProperties(prefix = "alvo")
public record AlvoProperties(String filaEntrada, String filaSaida, String collection, Duration timeout) {}
