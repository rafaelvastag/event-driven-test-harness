package br.com.exemplo.teste.framework.execucao;

import java.util.Collection;
import java.util.List;

public class CenarioInexistenteException extends RuntimeException {

    public CenarioInexistenteException(List<String> inexistentes, Collection<String> disponiveis) {
        super("Cenários inexistentes: " + inexistentes + ". Disponíveis: " + disponiveis);
    }
}
