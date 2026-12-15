package br.com.exemplo.cucumber.steps;

import br.com.exemplo.cucumber.dominio.AutorizacaoSimulada;
import br.com.exemplo.cucumber.dominio.ContextoDoCenario;
import br.com.exemplo.cucumber.dominio.RegistroDriver;
import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.Scenario;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Antes e depois de CADA cenário. O @After roda mesmo se o cenário falhar. */
public class Hooks {

    private static final Logger log = LoggerFactory.getLogger(Hooks.class);

    private final ContextoDoCenario contexto;
    private final RegistroDriver registro;
    private final AutorizacaoSimulada autorizacao;

    public Hooks(ContextoDoCenario contexto, RegistroDriver registro, AutorizacaoSimulada autorizacao) {
        this.contexto = contexto;
        this.registro = registro;
        this.autorizacao = autorizacao;
    }

    @Before
    public void inicio(Scenario cenario) {
        log.info("▶ {} (registro {})", cenario.getName(), contexto.registroId());
    }

    @After
    public void limpeza(Scenario cenario) {
        // Anexa o registroId ao relatório: facilita investigar uma falha no Mongo
        cenario.log("registroId: " + contexto.registroId());
        registro.remover(contexto.registroId());
        autorizacao.limpar(contexto.registroId());
    }
}
