package br.com.exemplo.estado.dominio;

/** Mensagem que chega na fila de entrada. */
public record Evento(String eventoId, String registroId, TipoEvento tipo) {}
