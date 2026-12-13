package br.com.exemplo.estado.infra;

import br.com.exemplo.estado.aplicacao.MaquinaDeEstadoService;
import br.com.exemplo.estado.dominio.Evento;
import com.azure.messaging.servicebus.ServiceBusErrorContext;
import com.azure.messaging.servicebus.ServiceBusReceivedMessageContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class EventoListener {

    private static final Logger log = LoggerFactory.getLogger(EventoListener.class);

    private final MaquinaDeEstadoService service;
    private final ObjectMapper mapper;

    public EventoListener(MaquinaDeEstadoService service, ObjectMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    public void onMessage(ServiceBusReceivedMessageContext context) {
        try {
            Evento evento = mapper.readValue(context.getMessage().getBody().toString(), Evento.class);
            service.processar(evento);
            context.complete();
        } catch (Exception e) {
            log.error("Erro processando mensagem {}", context.getMessage().getMessageId(), e);
            context.abandon(); // volta para a fila; após MaxDeliveryCount vai para a DLQ
        }
    }

    public void onError(ServiceBusErrorContext context) {
        log.error("Erro no Service Bus ({}): {}", context.getEntityPath(), context.getException().getMessage());
    }
}
