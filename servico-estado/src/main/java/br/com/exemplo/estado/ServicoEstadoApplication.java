package br.com.exemplo.estado;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ServicoEstadoApplication {
    public static void main(String[] args) {
        SpringApplication.run(ServicoEstadoApplication.class, args);
    }
}
