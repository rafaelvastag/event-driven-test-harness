package br.com.exemplo.teste.framework.execucao;

final class Erros {

    private Erros() {}

    /** Mensagem legível, sem stack trace. */
    static String mensagem(Throwable e) {
        Throwable raiz = e;
        while (raiz.getCause() != null && raiz.getMessage() == null) {
            raiz = raiz.getCause();
        }
        String msg = raiz.getMessage() == null ? raiz.getClass().getSimpleName() : raiz.getMessage();
        return msg.strip();
    }
}
