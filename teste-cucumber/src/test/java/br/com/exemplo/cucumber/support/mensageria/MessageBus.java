package br.com.exemplo.cucumber.support.mensageria;

import java.time.Duration;
import java.util.Optional;

/**
 * Publica e lê mensagens SOB DEMANDA (não há listener).
 * O cenário escolhe a fila, o payload e o correlationId que identifica a sua execução.
 */
public interface MessageBus {

    /** Serializa o payload em JSON e publica na fila. */
    void publish(String queue, Object payload, String correlationId);

    /**
     * Espera até {@code timeout} por uma mensagem da fila com esse correlationId
     * e devolve o corpo convertido para {@code type}. Vazio se não chegar a tempo.
     */
    <T> Optional<T> receive(String queue, String correlationId, Class<T> type, Duration timeout);
}
