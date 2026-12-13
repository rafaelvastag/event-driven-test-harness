package br.com.exemplo.estado.config;

import br.com.exemplo.estado.infra.EventoListener;
import com.azure.messaging.servicebus.ServiceBusClientBuilder;
import com.azure.messaging.servicebus.ServiceBusProcessorClient;
import com.azure.messaging.servicebus.ServiceBusSenderClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ServiceBusConfig {

    @Bean
    public ServiceBusClientBuilder serviceBusClientBuilder(AppProperties props) {
        return new ServiceBusClientBuilder().connectionString(props.servicebus().connectionString());
    }

    @Bean(destroyMethod = "close")
    public ServiceBusSenderClient senderSaida(ServiceBusClientBuilder builder, AppProperties props) {
        return builder.sender().queueName(props.filaSaida()).buildClient();
    }

    @Bean(initMethod = "start", destroyMethod = "close")
    public ServiceBusProcessorClient processorEntrada(ServiceBusClientBuilder builder,
                                                      AppProperties props,
                                                      EventoListener listener) {
        return builder.processor()
                .queueName(props.filaEntrada())
                .disableAutoComplete()
                .maxConcurrentCalls(4)
                .processMessage(listener::onMessage)
                .processError(listener::onError)
                .buildProcessorClient();
    }
}
