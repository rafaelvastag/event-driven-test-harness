package br.com.exemplo.cucumber.support.simulador;

import java.time.Duration;

/** O que o simulador devolve: status HTTP, corpo e um atraso opcional (para simular lentidão/timeout). */
public record RespostaProgramada(int status, Object corpo, Duration atraso) {

    public static RespostaProgramada of(int status, Object corpo) {
        return new RespostaProgramada(status, corpo, Duration.ZERO);
    }

    public RespostaProgramada comAtraso(Duration atraso) {
        return new RespostaProgramada(status, corpo, atraso);
    }
}
