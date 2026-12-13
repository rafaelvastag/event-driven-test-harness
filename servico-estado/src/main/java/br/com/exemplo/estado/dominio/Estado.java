package br.com.exemplo.estado.dominio;

/**
 * Cada estado tem um nível. Só se avança para um nível MAIOR que o atual.
 * LIQUIDADO e LIQUIDACAO_NEGADA são finais (mesmo nível): chegou num, não vai pro outro.
 */
public enum Estado {
    RECEBIDO(1),
    VALIDADO(2),
    APURADO(3),
    LIQUIDADO(4),
    LIQUIDACAO_NEGADA(4);

    private final int nivel;

    Estado(int nivel) {
        this.nivel = nivel;
    }

    public boolean estaDepoisDe(Estado outro) {
        return outro == null || this.nivel > outro.nivel;
    }
}
