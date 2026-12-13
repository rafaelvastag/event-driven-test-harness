package br.com.exemplo.estado.infra;

import br.com.exemplo.estado.dominio.TransicaoPublicada;
import com.azure.messaging.servicebus.ServiceBusMessage;
import com.azure.messaging.servicebus.ServiceBusSenderClient;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

@Component
public class PublicadorSaida {

    private final ServiceBusSenderClient sender;
    private final ObjectMapper mapper;

    public PublicadorSaida(ServiceBusSenderClient sender, ObjectMapper mapper) {
        this.sender = sender;
        this.mapper = mapper;
    }

    public void publicar(TransicaoPublicada transicao) {
        try {
            var mensagem = new ServiceBusMessage(mapper.writeValueAsString(transicao))
                    .setContentType("application/json")
                    .setCorrelationId(transicao.registroId()); // permite filtrar a resposta no teste
            sender.sendMessage(mensagem);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Falha ao serializar transição", e);
        }
    }
}
