package br.com.exemplo.estado.dominio;

import java.time.Instant;

/**
 * Marcador de FIM do processamento de uma mensagem. É a última coisa gravada,
 * tanto no sucesso quanto na falha. Quem testa espera por ele em vez de usar sleep.
 */
public record Processamento(String eventoId, Status status, String detalhe, Instant finalizadoEm) {

    public enum Status { SUCESSO, FALHA }

    public static Processamento sucesso(String eventoId, String detalhe) {
        return new Processamento(eventoId, Status.SUCESSO, detalhe, Instant.now());
    }

    public static Processamento falha(String eventoId, String detalhe) {
        return new Processamento(eventoId, Status.FALHA, detalhe, Instant.now());
    }
}
