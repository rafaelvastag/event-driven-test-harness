package br.com.exemplo.teste.framework.execucao;

/**
 * Um cenário de teste. Para criar um novo: implemente esta interface e anote com @Component.
 * Ele aparece sozinho no endpoint, sem registrar em lugar nenhum.
 *
 * Falhou? Lance qualquer exceção (as asserções do AssertJ já fazem isso).
 */
public interface Scenario {

    /** Nome usado na requisição para selecionar o cenário. Precisa ser único. */
    String name();

    default String description() {
        return "";
    }

    void execute(ScenarioContext ctx) throws Exception;
}
