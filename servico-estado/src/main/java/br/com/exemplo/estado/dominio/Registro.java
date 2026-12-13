package br.com.exemplo.estado.dominio;

import org.springframework.data.annotation.Id;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Documento no Mongo. */
public class Registro {

    @Id
    private String id;
    private Estado estado;
    private Instant atualizadoEm;
    /** Transições de estado que de fato aconteceram. */
    private List<Transicao> historico = new ArrayList<>();
    /** Um marcador de fim por mensagem processada (sucesso ou falha). */
    private List<Processamento> processamentos = new ArrayList<>();

    public Registro() {}

    public Registro(String id) {
        this.id = id;
    }

    public boolean podeAvancarPara(Estado destino) {
        return destino.estaDepoisDe(estado);
    }

    public void avancar(Estado destino, String eventoId) {
        if (!podeAvancarPara(destino)) {
            throw new IllegalStateException("Transição inválida: " + estado + " -> " + destino);
        }
        atualizadoEm = Instant.now();
        historico.add(new Transicao(estado, destino, eventoId, atualizadoEm));
        estado = destino;
    }

    public String getId() { return id; }
    public Estado getEstado() { return estado; }
    public Instant getAtualizadoEm() { return atualizadoEm; }
    public List<Transicao> getHistorico() { return historico; }
    public List<Processamento> getProcessamentos() { return processamentos; }
}
