package br.com.exemplo.teste.api;

import br.com.exemplo.teste.framework.execucao.CenarioInexistenteException;
import br.com.exemplo.teste.framework.execucao.ExecutionReport;
import br.com.exemplo.teste.framework.execucao.ScenarioExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
public class ExecucaoController {

    private final ScenarioExecutor executor;

    public ExecucaoController(ScenarioExecutor executor) {
        this.executor = executor;
    }

    /** Lista os cenários disponíveis. */
    @GetMapping("/cenarios")
    public List<Map<String, String>> cenarios() {
        return executor.disponiveis().stream()
                .map(s -> Map.of("nome", s.name(), "descricao", s.description()))
                .toList();
    }

    /**
     * Executa os cenários informados (vazio = todos) e devolve o resultado de cada um.
     * 200 se todos passaram, 422 se algum falhou.
     */
    @PostMapping("/execucoes")
    public ResponseEntity<ExecutionReport> executar(@RequestBody(required = false) ExecucaoRequest request) {
        var req = request == null ? new ExecucaoRequest(List.of(), false) : request;
        ExecutionReport report = executor.executar(req.cenarios(), req.paralelo());
        return ResponseEntity.status(report.sucesso() ? HttpStatus.OK : HttpStatus.UNPROCESSABLE_ENTITY).body(report);
    }

    @ExceptionHandler(CenarioInexistenteException.class)
    public ResponseEntity<Map<String, String>> cenarioInexistente(CenarioInexistenteException e) {
        return ResponseEntity.badRequest().body(Map.of("erro", e.getMessage()));
    }

    public record ExecucaoRequest(List<String> cenarios, boolean paralelo) {}
}
