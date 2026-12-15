package br.com.exemplo.cucumber.support.mensageria;

import com.azure.messaging.servicebus.ServiceBusClientBuilder;
import com.azure.messaging.servicebus.ServiceBusMessage;
import com.azure.messaging.servicebus.ServiceBusReceivedMessage;
import com.azure.messaging.servicebus.ServiceBusReceiverClient;
import com.azure.messaging.servicebus.ServiceBusSenderClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Implementação para Azure Service Bus.
 *
 * Os cenários de uma execução (inclusive em paralelo) leem a mesma fila. Tudo o que é
 * lido vai para uma "caixa de entrada" em memória, separada por correlationId, e cada
 * cenário só pega o que é dele.
 *
 * Premissa: uma execução por vez. A leitura é sob demanda e quem lê é sempre a réplica
 * que recebeu a request, então outras réplicas não consomem a fila. Se um dia houver
 * execuções simultâneas em réplicas diferentes, a caixa precisa ir para um armazenamento
 * compartilhado (ex.: uma collection no Mongo com findAndRemove).
 */
@Component
public class ServiceBusMessageBus implements MessageBus {

    private final ServiceBusClientBuilder builder;
    private final ObjectMapper mapper;

    private final Map<String, ServiceBusSenderClient> senders = new ConcurrentHashMap<>();
    private final Map<String, ServiceBusReceiverClient> receivers = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Queue<String>>> caixaDeEntrada = new ConcurrentHashMap<>();

    public ServiceBusMessageBus(@Value("${teste.servicebus.connection-string}") String connectionString,
                                ObjectMapper mapper) {
        this.builder = new ServiceBusClientBuilder().connectionString(connectionString);
        this.mapper = mapper;
    }

    @Override
    public void publish(String queue, Object payload, String correlationId) {
        try {
            var mensagem = new ServiceBusMessage(mapper.writeValueAsString(payload))
                    .setContentType("application/json")
                    .setCorrelationId(correlationId);
            sender(queue).sendMessage(mensagem);
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao publicar na fila " + queue, e);
        }
    }

    @Override
    public <T> Optional<T> receive(String queue, String correlationId, Class<T> type, Duration timeout) {
        Instant limite = Instant.now().plus(timeout);
        do {
            String corpo = retirarDaCaixa(queue, correlationId);
            if (corpo != null) {
                return Optional.of(converter(corpo, type));
            }
            buscarNaFila(queue);
        } while (Instant.now().isBefore(limite));

        return Optional.ofNullable(retirarDaCaixa(queue, correlationId)).map(c -> converter(c, type));
    }

    /** Lê um lote da fila e guarda na caixa de entrada. Um leitor por fila por vez. */
    private void buscarNaFila(String queue) {
        ServiceBusReceiverClient receiver = receiver(queue);
        synchronized (receiver) {
            for (ServiceBusReceivedMessage msg : receiver.receiveMessages(20, Duration.ofMillis(500))) {
                caixa(queue, msg.getCorrelationId()).add(msg.getBody().toString());
                receiver.complete(msg);
            }
        }
    }

    private String retirarDaCaixa(String queue, String correlationId) {
        return caixa(queue, correlationId).poll();
    }

    private Queue<String> caixa(String queue, String correlationId) {
        String chave = correlationId == null ? "" : correlationId;
        return caixaDeEntrada
                .computeIfAbsent(queue, q -> new ConcurrentHashMap<>())
                .computeIfAbsent(chave, c -> new ConcurrentLinkedQueue<>());
    }

    private <T> T converter(String corpo, Class<T> type) {
        try {
            return type == String.class ? type.cast(corpo) : mapper.readValue(corpo, type);
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao converter mensagem para " + type.getSimpleName(), e);
        }
    }

    private ServiceBusSenderClient sender(String queue) {
        return senders.computeIfAbsent(queue, q -> builder.sender().queueName(q).buildClient());
    }

    private ServiceBusReceiverClient receiver(String queue) {
        return receivers.computeIfAbsent(queue, q -> builder.receiver().queueName(q).buildClient());
    }

    @PreDestroy
    void fechar() {
        senders.values().forEach(ServiceBusSenderClient::close);
        receivers.values().forEach(ServiceBusReceiverClient::close);
    }
}
