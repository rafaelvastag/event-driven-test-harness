package br.com.exemplo.teste.framework.execucao;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

/**
 * Estado de UMA execução de cenário.
 * - runId: identificador único, use como chave de negócio/correlationId para isolar o cenário.
 * - step(): registra cada passo no relatório.
 * - onCleanup(): ações executadas no final, mesmo se o cenário falhar.
 */
public class ScenarioContext {

    private final String runId = UUID.randomUUID().toString();
    private final List<StepResult> steps = Collections.synchronizedList(new ArrayList<>());
    private final List<ThrowingRunnable> cleanups = new ArrayList<>();

    public String runId() {
        return runId;
    }

    public void step(String descricao, ThrowingRunnable acao) throws Exception {
        step(descricao, () -> {
            acao.run();
            return null;
        });
    }

    /** Variante que devolve um valor, ex.: String eventoId = ctx.step("Envia", () -> enviar(...)); */
    public <T> T step(String descricao, Callable<T> acao) throws Exception {
        Instant inicio = Instant.now();
        try {
            T resultado = acao.call();
            steps.add(StepResult.ok(descricao, Duration.between(inicio, Instant.now())));
            return resultado;
        } catch (Throwable e) {
            steps.add(StepResult.falha(descricao, Duration.between(inicio, Instant.now()), e));
            throw e;
        }
    }

    public void onCleanup(ThrowingRunnable acao) {
        cleanups.add(acao);
    }

    List<StepResult> steps() {
        return List.copyOf(steps);
    }

    void runCleanups() {
        for (ThrowingRunnable cleanup : cleanups) {
            try {
                cleanup.run();
            } catch (Throwable ignored) {
                // limpeza nunca derruba o resultado do cenário
            }
        }
    }
}
