package br.com.exemplo.teste.framework.execucao;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Recebe a lista de cenários, monta a fila de execução e roda.
 * Os cenários são encontrados automaticamente: todo @Component que implementa Scenario.
 */
@Service
public class ScenarioExecutor {

    private static final Logger log = LoggerFactory.getLogger(ScenarioExecutor.class);

    private final Map<String, Scenario> registry;
    private final ExecutorService pool;

    public ScenarioExecutor(List<Scenario> scenarios, @Value("${teste.threads-paralelo:4}") int threads) {
        this.registry = scenarios.stream().collect(Collectors.toMap(
                Scenario::name, Function.identity(),
                (a, b) -> { throw new IllegalStateException("Cenário duplicado: " + a.name()); },
                LinkedHashMap::new));
        this.pool = Executors.newFixedThreadPool(threads);
    }

    public Collection<Scenario> disponiveis() {
        return registry.values();
    }

    /** Lista vazia = executa todos. */
    public ExecutionReport executar(List<String> nomes, boolean paralelo) {
        List<Scenario> fila = montarFila(nomes);
        Instant inicio = Instant.now();

        List<ScenarioResult> resultados = paralelo
                ? fila.stream().map(s -> CompletableFuture.supplyAsync(() -> executar(s), pool)).toList()
                      .stream().map(CompletableFuture::join).toList()
                : fila.stream().map(this::executar).toList();

        return ExecutionReport.of(resultados, Duration.between(inicio, Instant.now()).toMillis());
    }

    private List<Scenario> montarFila(List<String> nomes) {
        if (nomes == null || nomes.isEmpty()) {
            return List.copyOf(registry.values());
        }
        List<String> inexistentes = nomes.stream().filter(n -> !registry.containsKey(n)).toList();
        if (!inexistentes.isEmpty()) {
            throw new CenarioInexistenteException(inexistentes, registry.keySet());
        }
        return nomes.stream().map(registry::get).toList();
    }

    private ScenarioResult executar(Scenario scenario) {
        ScenarioContext ctx = new ScenarioContext();
        Instant inicio = Instant.now();
        log.info("▶ {} (runId={})", scenario.name(), ctx.runId());
        try {
            scenario.execute(ctx);
            log.info("✔ {}", scenario.name());
            return resultado(scenario, ctx, inicio, null);
        } catch (Throwable e) {
            log.warn("✘ {}: {}", scenario.name(), Erros.mensagem(e));
            return resultado(scenario, ctx, inicio, Erros.mensagem(e));
        } finally {
            ctx.runCleanups();
        }
    }

    private ScenarioResult resultado(Scenario s, ScenarioContext ctx, Instant inicio, String erro) {
        return new ScenarioResult(s.name(), ctx.runId(), erro == null,
                Duration.between(inicio, Instant.now()).toMillis(), erro, ctx.steps());
    }

    @PreDestroy
    void encerrar() {
        pool.shutdownNow();
    }
}
