package br.com.exemplo.estado.dominio;

import java.time.Instant;

public record Transicao(Estado de, Estado para, String eventoId, Instant em) {}
