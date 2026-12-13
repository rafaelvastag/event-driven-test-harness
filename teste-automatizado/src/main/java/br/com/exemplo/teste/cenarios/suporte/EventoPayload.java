package br.com.exemplo.teste.cenarios.suporte;

import java.util.UUID;

/** Mensagem que o teste publica na fila de entrada da aplicação. */
public record EventoPayload(String eventoId, String registroId, String tipo) {

    public static EventoPayload of(String registroId, String tipo) {
        return new EventoPayload(UUID.randomUUID().toString(), registroId, tipo);
    }
}
