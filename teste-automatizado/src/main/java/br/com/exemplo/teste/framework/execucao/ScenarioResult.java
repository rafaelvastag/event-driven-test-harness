package br.com.exemplo.teste.framework.execucao;

import java.util.List;

public record ScenarioResult(String cenario, String runId, boolean sucesso, long duracaoMs,
                             String erro, List<StepResult> passos) {}
