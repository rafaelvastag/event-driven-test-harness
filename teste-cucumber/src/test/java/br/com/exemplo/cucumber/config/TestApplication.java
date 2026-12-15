package br.com.exemplo.cucumber.config;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Contexto Spring dos testes: MessageBus, Mongo, simulador e steps. */
@SpringBootApplication(scanBasePackages = "br.com.exemplo.cucumber")
@ConfigurationPropertiesScan("br.com.exemplo.cucumber")
public class TestApplication {
}
