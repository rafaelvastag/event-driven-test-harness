package br.com.exemplo.estado.aplicacao;

import br.com.exemplo.estado.dominio.Estado;
import br.com.exemplo.estado.dominio.Evento;
import br.com.exemplo.estado.dominio.Processamento;
import br.com.exemplo.estado.dominio.Registro;
import br.com.exemplo.estado.dominio.TipoEvento;
import br.com.exemplo.estado.dominio.TransicaoPublicada;
import br.com.exemplo.estado.infra.ApiAutorizacaoClient;
import br.com.exemplo.estado.infra.PublicadorSaida;
import br.com.exemplo.estado.infra.RegistroRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class MaquinaDeEstadoService {

    private static final Logger log = LoggerFactory.getLogger(MaquinaDeEstadoService.class);

    private final RegistroRepository repository;
    private final PublicadorSaida publicador;
    private final ApiAutorizacaoClient autorizacao;

    public MaquinaDeEstadoService(RegistroRepository repository, PublicadorSaida publicador,
                                  ApiAutorizacaoClient autorizacao) {
        this.repository = repository;
        this.publicador = publicador;
        this.autorizacao = autorizacao;
    }

    /**
     * Processa a mensagem e, no final, SEMPRE grava o marcador de fim (sucesso ou falha).
     * Esse marcador é o sinal de "terminei" para quem testa.
     */
    public void processar(Evento evento) {
        var existente = repository.buscar(evento.registroId());
        if (existente.isEmpty() && evento.tipo() != TipoEvento.REGISTRO_CRIADO) {
            log.warn("Evento {} para registro inexistente {}: ignorado", evento.tipo(), evento.registroId());
            return;
        }
        Registro registro = existente.orElseGet(() -> new Registro(evento.registroId()));

        try {
            String detalhe = aplicar(registro, evento);
            repository.registrarProcessamento(registro.getId(), Processamento.sucesso(evento.eventoId(), detalhe));
            log.info("Registro {} | {} | {}", registro.getId(), evento.tipo(), detalhe);
        } catch (RuntimeException e) {
            repository.registrarProcessamento(registro.getId(), Processamento.falha(evento.eventoId(), e.getMessage()));
            throw e; // o listener faz abandon: a mensagem volta e, depois do limite, vai para a DLQ
        }
    }

    private String aplicar(Registro registro, Evento evento) {
        Estado anterior = registro.getEstado();
        if (!registro.podeAvancarPara(evento.tipo().destino())) {
            return "IGNORADO: registro já está em " + anterior;
        }

        Estado destino = evento.tipo() == TipoEvento.LIQUIDACAO_CONCLUIDA
                ? autorizacao.decidirLiquidacao(registro.getId()) // chamada à API externa
                : evento.tipo().destino();

        registro.avancar(destino, evento.eventoId());
        repository.salvar(registro);
        publicador.publicar(new TransicaoPublicada(registro.getId(), anterior, destino, evento.eventoId()));
        return "AVANCOU: " + anterior + " -> " + destino;
    }
}
