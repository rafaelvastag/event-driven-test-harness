package br.com.exemplo.cucumber.dominio;

/** Mensagem que a aplicação publica na fila de saída. */
public record TransicaoRecebida(String registroId, String estadoAnterior, String estadoAtual, String eventoId) {}
