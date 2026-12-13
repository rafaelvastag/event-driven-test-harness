package br.com.exemplo.teste.framework.execucao;

@FunctionalInterface
public interface ThrowingRunnable {
    void run() throws Exception;
}
