package br.com.exemplo.teste.framework.execucao;

import java.util.List;

public record ExecutionReport(boolean sucesso, int total, long sucessos, long falhas,
                              long duracaoMs, List<ScenarioResult> cenarios) {

    static ExecutionReport of(List<ScenarioResult> resultados, long duracaoMs) {
        long sucessos = resultados.stream().filter(ScenarioResult::sucesso).count();
        return new ExecutionReport(sucessos == resultados.size(), resultados.size(),
                sucessos, resultados.size() - sucessos, duracaoMs, resultados);
    }
}
