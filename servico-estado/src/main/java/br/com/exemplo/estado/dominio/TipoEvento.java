package br.com.exemplo.estado.dominio;

/** Cada evento leva o registro para um estado de destino. */
public enum TipoEvento {
    REGISTRO_CRIADO(Estado.RECEBIDO),
    VALIDACAO_CONCLUIDA(Estado.VALIDADO),
    APURACAO_CONCLUIDA(Estado.APURADO),
    LIQUIDACAO_CONCLUIDA(Estado.LIQUIDADO);

    private final Estado destino;

    TipoEvento(Estado destino) {
        this.destino = destino;
    }

    public Estado destino() {
        return destino;
    }
}
