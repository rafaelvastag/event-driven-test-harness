package br.com.exemplo.cucumber.config;

import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Liga o Cucumber ao Spring: os steps recebem beans por injeção.
 *
 * DEFINED_PORT sobe um servidor web de verdade na porta configurada (server.port),
 * para a aplicação testada conseguir chamar a API externa simulada.
 */
@CucumberContextConfiguration
@SpringBootTest(classes = TestApplication.class, webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
public class CucumberSpringConfiguration {
}
