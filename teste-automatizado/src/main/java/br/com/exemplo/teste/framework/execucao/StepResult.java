package br.com.exemplo.teste.framework.execucao;

import java.time.Duration;

public record StepResult(String descricao, boolean sucesso, long duracaoMs, String erro) {

    static StepResult ok(String descricao, Duration duracao) {
        return new StepResult(descricao, true, duracao.toMillis(), null);
    }

    static StepResult falha(String descricao, Duration duracao, Throwable erro) {
        return new StepResult(descricao, false, duracao.toMillis(), Erros.mensagem(erro));
    }
}
