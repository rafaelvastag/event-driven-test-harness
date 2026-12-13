package br.com.exemplo.estado.dominio;

/** Mensagem que a aplicação publica na fila de saída a cada avanço de estado. */
public record TransicaoPublicada(String registroId, Estado estadoAnterior, Estado estadoAtual, String eventoId) {}
