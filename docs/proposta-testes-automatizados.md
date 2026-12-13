# Proposta: Testes automatizados de componente para serviços orientados a eventos

> Documento para discussão com os times. Objetivo: definir um **padrão único** para testar, de ponta a ponta e de forma automatizada, serviços que consomem e produzem mensagens no Azure Service Bus, gravam no MongoDB e chamam APIs externas.

---

## 1. Contexto e problema

Nossos serviços da reforma tributária:

- consomem mensagens do **Azure Service Bus**;
- executam regras de negócio, normalmente uma **máquina de estado que só avança**;
- gravam e atualizam registros no **MongoDB**;
- publicam mensagens de saída;
- em alguns fluxos, chamam **APIs externas**.

Hoje, validar um fluxo completo depende de teste manual. Os testes unitários não cobrem a integração entre as peças: fila → processamento → Mongo → fila de saída → API externa.

**Restrições do ambiente corporativo**

- Não podemos subir Docker no ambiente oficial (sem WireMock, sem Testcontainers).
- O que conseguimos isolar é a **aplicação testada**, numa instância apartada da produtiva.
- A aplicação de teste roda com **duas réplicas** atrás de um balanceador.
- Não teremos **duas execuções simultâneas**.

---

## 2. Visão geral da solução

Duas aplicações:

| Aplicação | Papel |
|---|---|
| **Aplicação testada** (já existe) | Roda numa instância isolada, apontando por variáveis de ambiente para **filas, collection e URLs de API exclusivas de teste**. |
| **Aplicação de teste** (nova) | Expõe um endpoint que recebe a lista de cenários, executa cada um (publica mensagens, valida Mongo e filas de saída) e devolve o resultado detalhado. Também **simula as APIs externas**. |

```mermaid
sequenceDiagram
    participant P as Pipeline / Dev
    participant T as Aplicação de teste
    participant SB as Service Bus (filas de teste)
    participant A as Aplicação testada (instância isolada)
    participant M as MongoDB
    participant API as API externa simulada (na app de teste)

    P->>T: POST /execucoes {cenarios: [...]}
    T->>M: programa resposta da API para o registro
    T->>SB: publica evento (fila de entrada de teste)
    SB->>A: entrega a mensagem
    A->>M: cria/atualiza registro
    A->>API: chama API externa (URL de teste)
    API-->>A: resposta programada (200/422/500)
    A->>M: grava marcador de FIM (SUCESSO/FALHA)
    A->>SB: publica mensagem de saída
    T->>M: polling até o marcador de fim
    T->>SB: lê saída sob demanda (por correlationId)
    T-->>P: relatório por cenário e por passo
```

### Por que não JUnit / Cucumber?

Avaliamos usar o JUnit Platform Launcher por trás do endpoint. Ele traz seleção por tag, paralelismo e relatório prontos, mas adiciona complexidade: os testes ficam fora do Spring, precisam de extensions para injeção, etc.

**Decisão proposta:** um executor próprio e simples (padrão Command/Strategy + registry), usando apenas **AssertJ** (asserções) e **Awaitility** (espera assíncrona), que funcionam sem JUnit.

---

## 3. Princípios

1. **Isolamento total da produção**: filas, collection e URLs de API vêm de variáveis de ambiente, e no ambiente de teste apontam para recursos exclusivos.
2. **Isolamento entre cenários**: cada cenário gera um ID único (`runId`) e o usa como chave de negócio e `correlationId`. Assim os cenários não se misturam e podem rodar em paralelo.
3. **Nunca usar `Thread.sleep`**: toda espera é feita por polling com timeout (Awaitility), baseada num **sinal explícito de fim de processamento**.
4. **Leitura sob demanda**: a aplicação de teste não tem listener. O cenário publica e lê a fila quando precisa.
5. **Sem estado em memória que dependa de réplica**: tudo o que pode ser acessado por outra réplica fica no Mongo (simulador de APIs).
6. **Framework genérico e cenários de negócio separados**: o framework não conhece o domínio, e cada time escreve só os seus cenários e drivers.

---

## 4. O que a aplicação testada precisa ter (pré-requisitos)

A aplicação já existe. Estes são os **ajustes mínimos** para ela ser testável nesse modelo.

### 4.1 Tudo que é endereço vem de variável de ambiente

```yaml
app:
  fila-entrada: ${FILA_ENTRADA:rt-entrada}
  fila-saida: ${FILA_SAIDA:rt-saida}
  mongo-collection: ${MONGO_COLLECTION:registros}
  api-autorizacao:
    url: ${API_AUTORIZACAO_URL:https://api-real.exemplo}
    timeout: ${API_AUTORIZACAO_TIMEOUT:5s}
```

Se a collection for configurável, use `MongoTemplate` com o nome vindo da configuração, em vez de `@Document(collection = "...")` fixo:

```java
public Optional<Registro> buscar(String id) {
    return Optional.ofNullable(mongo.findById(id, Registro.class, props.mongoCollection()));
}
```

### 4.2 Marcador de fim de processamento ⭐

É a peça mais importante. Como a aplicação faz **vários updates** por mensagem, não dá para saber pelo `atualizadoEm` quando ela terminou. A solução é a aplicação gravar, **como última escrita**, um marcador por mensagem, **inclusive em caso de falha**:

```java
public void processar(Evento evento) {
    Registro registro = carregarOuCriar(evento);
    try {
        String detalhe = aplicar(registro, evento);          // todos os updates intermediários
        repository.registrarProcessamento(registro.getId(),
                Processamento.sucesso(evento.eventoId(), detalhe));
    } catch (RuntimeException e) {
        repository.registrarProcessamento(registro.getId(),
                Processamento.falha(evento.eventoId(), e.getMessage()));
        throw e;                                             // mantém o retry/DLQ normal
    }
}
```

```java
// $push atômico: não sobrescreve o documento
public void registrarProcessamento(String id, Processamento p) {
    mongo.updateFirst(Query.query(Criteria.where("_id").is(id)),
            new Update().push("processamentos", p), collection);
}
```

Documento resultante:

```json
{
  "_id": "TESTE-3f2a...",
  "estado": "APURADO",
  "historico": [ ... ],
  "processamentos": [
    { "eventoId": "a1...", "status": "SUCESSO", "detalhe": "AVANCOU: VALIDADO -> APURADO" },
    { "eventoId": "b2...", "status": "FALHA",   "detalhe": "API de autorização respondeu HTTP 500" }
  ]
}
```

> Se a aplicação já tem um array de *steps*, o marcador pode ser um último item desse array, desde que carregue o **`eventoId` da mensagem** e seja gravado **também no `catch`**.

O que isso permite ao teste:

| Marcador encontrado | Comportamento do teste |
|---|---|
| `SUCESSO` | valida o resultado |
| `FALHA` | falha **na hora**, com o motivo, sem esperar o timeout |
| nenhum (timeout) | só acontece se a aplicação morreu ou nem gravou o registro |

### 4.3 `eventoId` e `correlationId` nas mensagens

- Toda mensagem de entrada carrega um **`eventoId` único**, gerado por quem publica.
- A mensagem de saída carrega um **`correlationId`** que permite ao teste identificar de qual registro ela é. Sugestão: o ID do registro.

```java
new ServiceBusMessage(json)
        .setContentType("application/json")
        .setCorrelationId(registro.getId());
```

### 4.4 A chamada à API externa leva uma chave que o teste controla

O simulador precisa saber **de qual cenário** é cada chamada. O payload enviado à API deve conter um campo que o teste conhece, como o ID do registro. Se não houver, a alternativa é um header repassado pela aplicação.

### 4.5 Robustez (vale também para produção)

| Item | Por quê |
|---|---|
| `spring.main.keep-alive: true` (se a app não tem servidor web) | As threads do Service Bus são daemon. Se a primeira conexão falhar, a JVM encerra sozinha. |
| `maxAutoLockRenewDuration` acima do pior caso de processamento | Evita o lock expirar no meio e a mensagem ser processada duas vezes. |
| Idempotência por `eventoId` | Se já existe marcador SUCESSO para o `eventoId`, só faz `complete()`. Evita efeitos colaterais duplicados. |
| `@Version` (lock otimista) ou **Sessions** (`sessionId = registroId`) | Duas mensagens do mesmo registro em paralelo (duas réplicas ou `maxConcurrentCalls > 1`) podem sobrescrever uma à outra. |
| Timeout curto nas chamadas externas | Uma API travada segura o processamento e o lock junto. |

---

## 5. Arquitetura da aplicação de teste

```
teste-automatizado/
└── src/main/java/.../teste/
    ├── framework/                 ← GENÉRICO: não conhece o domínio (candidato a lib compartilhada)
    │   ├── mensageria/            MessageBus + ServiceBusMessageBus
    │   ├── banco/                 DocumentStore + MongoDocumentStore
    │   ├── simulador/             SimuladorHttp + RespostaProgramada (APIs externas falsas)
    │   └── execucao/              Scenario, ScenarioContext, ScenarioExecutor, relatórios
    ├── api/                       ExecucaoController (GET /cenarios, POST /execucoes)
    └── cenarios/                  ← ESPECÍFICO DO TIME
        ├── suporte/               Drivers de negócio + APIs simuladas do domínio
        └── casos/                 Um arquivo por cenário
```

**Padrões usados**

| Padrão | Onde | Para quê |
|---|---|---|
| Command / Strategy | `Scenario` | Cada cenário é uma implementação independente |
| Registry (via Spring) | `ScenarioExecutor` | Todo `@Component` que implementa `Scenario` é descoberto automaticamente |
| Driver (Page Object para backend) | `RegistroDriver` | Cenários falam a língua do negócio, e os detalhes técnicos ficam no driver |
| Ports & Adapters (leve) | `MessageBus`, `DocumentStore` | Trocar broker ou banco sem mexer nos cenários |
| Test Data Builder | `EventoPayload.of(...)` | Montagem de mensagens padronizada |

MVC × hexagonal: para a aplicação de teste, **um MVC simples é suficiente**. O que importa é a separação acima (framework, drivers e cenários).

---

## 6. Componentes do framework (com código)

### 6.1 `MessageBus`: publicar e ler sob demanda

```java
public interface MessageBus {

    void publish(String queue, Object payload, String correlationId);

    /** Espera até timeout por uma mensagem com esse correlationId. Vazio se não chegar. */
    <T> Optional<T> receive(String queue, String correlationId, Class<T> type, Duration timeout);
}
```

Pontos da implementação (`ServiceBusMessageBus`):

- um `ServiceBusSenderClient` e um `ServiceBusReceiverClient` por fila, criados sob demanda e reutilizados;
- tudo o que é lido vai para uma **caixa de entrada em memória**, separada por `correlationId`, e cada cenário retira só o que é dele. Isso permite cenários em paralelo na mesma execução;
- leitura em lotes curtos (`receiveMessages(20, 500ms)`) até o timeout.

```java
public <T> Optional<T> receive(String queue, String correlationId, Class<T> type, Duration timeout) {
    Instant limite = Instant.now().plus(timeout);
    do {
        String corpo = caixa(queue, correlationId).poll();
        if (corpo != null) return Optional.of(converter(corpo, type));
        buscarNaFila(queue);   // lê um lote, guarda na caixa por correlationId, faz complete()
    } while (Instant.now().isBefore(limite));
    return Optional.empty();
}
```

> **Premissa:** uma execução por vez. Como a leitura é sob demanda e só a réplica que recebeu a request lê a fila, a caixa em memória é suficiente. Se um dia houver execuções simultâneas, a caixa vai para o Mongo (`findAndRemove`).

### 6.2 `DocumentStore`: leitura do banco da aplicação testada

```java
public interface DocumentStore {
    Optional<Document> findById(String collection, Object id);
    void deleteById(String collection, Object id);
}
```

### 6.3 `Scenario` e `ScenarioContext`

```java
public interface Scenario {
    String name();                         // nome usado na requisição; único
    default String description() { return ""; }
    void execute(ScenarioContext ctx) throws Exception;   // qualquer exceção = falha
}
```

```java
public class ScenarioContext {
    private final String runId = UUID.randomUUID().toString();

    public String runId() { return runId; }

    /** Cada passo vira uma linha no relatório (descrição, sucesso, duração, erro). */
    public void step(String descricao, ThrowingRunnable acao) throws Exception { ... }
    public <T> T step(String descricao, Callable<T> acao) throws Exception { ... }

    /** Executado no final, mesmo se o cenário falhar. */
    public void onCleanup(ThrowingRunnable acao) { ... }
}
```

### 6.4 `ScenarioExecutor`: seleção e execução

```java
@Service
public class ScenarioExecutor {

    private final Map<String, Scenario> registry;

    public ScenarioExecutor(List<Scenario> scenarios) {          // Spring injeta todos
        this.registry = scenarios.stream()
                .collect(toMap(Scenario::name, identity(), (a, b) -> {
                    throw new IllegalStateException("Cenário duplicado: " + a.name());
                }, LinkedHashMap::new));
    }

    public ExecutionReport executar(List<String> nomes, boolean paralelo) {
        List<Scenario> fila = montarFila(nomes);   // vazio = todos; nome inexistente = 400
        List<ScenarioResult> resultados = paralelo
                ? fila.stream().map(s -> supplyAsync(() -> executar(s), pool)).toList()
                      .stream().map(CompletableFuture::join).toList()
                : fila.stream().map(this::executar).toList();
        return ExecutionReport.of(resultados, ...);
    }

    private ScenarioResult executar(Scenario s) {
        ScenarioContext ctx = new ScenarioContext();
        try {
            s.execute(ctx);
            return ScenarioResult.ok(s, ctx);
        } catch (Throwable e) {
            return ScenarioResult.falha(s, ctx, e);   // um cenário falho não interrompe os outros
        } finally {
            ctx.runCleanups();
        }
    }
}
```

### 6.5 `SimuladorHttp`: APIs externas falsas, compartilhadas entre réplicas

Como não podemos subir WireMock, a própria aplicação de teste simula as APIs externas. A aplicação testada chega até ela porque a variável de URL da API aponta para a aplicação de teste.

**Por que no Mongo:** o cenário programa a resposta na réplica A, mas a chamada da aplicação testada passa pelo balanceador e pode cair na réplica B. O Mongo é o lugar que as duas enxergam.

```java
public record RespostaProgramada(int status, Object corpo, Duration atraso) {
    public static RespostaProgramada of(int status, Object corpo) { ... }
    public RespostaProgramada comAtraso(Duration atraso) { ... }   // simula lentidão
}
```

```java
@Component
public class SimuladorHttp {

    /** O cenário programa ANTES de disparar a mensagem. */
    public void programar(String rota, String chave, RespostaProgramada resposta) {
        mongo.save(new Document("_id", rota + "|" + chave)
                .append("status", resposta.status())
                .append("corpo", resposta.corpo())
                .append("atrasoMs", resposta.atraso().toMillis())
                .append("criadoEm", new Date()), colRespostas);
    }

    /** O controller da API falsa pergunta o que responder (em qualquer réplica). */
    public ResponseEntity<Object> responder(String rota, String chave, String corpoRecebido) {
        registrarChamada(rota, chave, corpoRecebido);
        Document r = mongo.findById(rota + "|" + chave, Document.class, colRespostas);
        if (r == null) {
            return ResponseEntity.status(501).body(Map.of("erro", "Nenhuma resposta programada para " + chave));
        }
        return ResponseEntity.status(r.getInteger("status")).body(r.get("corpo"));
    }

    public List<String> chamadasRecebidas(String rota, String chave) { ... }
    public void limpar(String rota, String chave) { ... }
}
```

- Collections `harness_simulador_respostas` e `harness_simulador_chamadas`, com **índice TTL de 1 dia** (limpeza automática de execuções interrompidas).
- Sem resposta programada, a API falsa devolve **501 com uma mensagem clara**, em vez de um comportamento implícito.

> **Alternativa discutida:** decidir a resposta pelo final do ID (final 1 = aceito, final 2 = negado...). Funciona, mas é uma convenção escondida. Programar a resposta deixa o cenário autoexplicativo, funciona em paralelo e permite verificar as chamadas recebidas.

### 6.6 Endpoint

| Método | Rota | Descrição |
|---|---|---|
| `GET` | `/cenarios` | Lista nome e descrição dos cenários disponíveis |
| `POST` | `/execucoes` | Executa os cenários informados |

```json
// request (cenarios vazio ou ausente = todos)
{ "cenarios": ["fluxo-completo", "liquidacao-negada"], "paralelo": false }
```

```json
// response: 200 todos passaram | 422 algum falhou | 400 cenário inexistente
{
  "sucesso": false, "total": 2, "sucessos": 1, "falhas": 1, "duracaoMs": 36780,
  "cenarios": [
    {
      "cenario": "liquidacao-negada", "runId": "af00...", "sucesso": false, "duracaoMs": 30116,
      "erro": "Processamento do evento b2... falhou: API de autorização respondeu HTTP 500",
      "passos": [
        { "descricao": "Envia REGISTRO_CRIADO e espera estado RECEBIDO", "sucesso": true, "duracaoMs": 1227 },
        { "descricao": "Envia LIQUIDACAO_CONCLUIDA e espera LIQUIDACAO_NEGADA", "sucesso": false, "erro": "..." }
      ]
    }
  ]
}
```

> Se a suíte crescer a ponto de a chamada síncrona estourar o timeout do gateway, evoluir para `POST` → `202 + executionId` e `GET /execucoes/{id}`, sem mexer no executor.

---

## 7. Camada do time: drivers e cenários

### 7.1 Driver de negócio

Concentra as ações reutilizáveis do domínio. Os cenários não falam com Service Bus ou Mongo diretamente.

```java
@Component
public class RegistroDriver {

    /** ID exclusivo do cenário + limpeza automática no Mongo. */
    public String novoRegistro(ScenarioContext ctx) {
        String id = "TESTE-" + ctx.runId();
        ctx.onCleanup(() -> store.deleteById(alvo.collection(), id));
        return id;
    }

    /** Publica o evento na fila de entrada e devolve o eventoId. */
    public String enviar(String registroId, String tipoEvento) {
        EventoPayload evento = EventoPayload.of(registroId, tipoEvento);
        bus.publish(alvo.filaEntrada(), evento, registroId);
        return evento.eventoId();
    }

    /** Polling até o marcador de fim desse eventoId. FALHA = quebra na hora. */
    public Document aguardarProcessamento(String registroId, String eventoId) {
        Document doc = await("fim do evento " + eventoId)
                .atMost(alvo.timeout())
                .pollInterval(Duration.ofMillis(200))
                .until(() -> store.findById(alvo.collection(), registroId)
                                  .filter(d -> marcador(d, eventoId).isPresent()),
                       Optional::isPresent)
                .get();
        Document fim = marcador(doc, eventoId).orElseThrow();
        if (!"SUCESSO".equals(fim.getString("status"))) {
            throw new AssertionError("Processamento falhou: " + fim.getString("detalhe"));
        }
        return doc;
    }

    public TransicaoRecebida aguardarSaida(String registroId) {
        return bus.receive(alvo.filaSaida(), registroId, TransicaoRecebida.class, alvo.timeout())
                .orElseThrow(() -> new AssertionError("Nenhuma mensagem de saída para " + registroId));
    }

    /** Atalho do caminho feliz: envia, espera o estado no Mongo e a mensagem de saída. */
    public void avancar(ScenarioContext ctx, String id, String tipoEvento, String estadoEsperado) throws Exception {
        ctx.step("Envia " + tipoEvento + " e espera " + estadoEsperado, () -> {
            String eventoId = enviar(id, tipoEvento);
            assertThat(aguardarProcessamento(id, eventoId).getString("estado")).isEqualTo(estadoEsperado);
            assertThat(aguardarSaida(id).estadoAtual()).isEqualTo(estadoEsperado);
        });
    }
}
```

### 7.2 API externa simulada do domínio

```java
@RestController
@RequestMapping("/simulador/autorizacoes")
public class AutorizacaoSimulada {

    // endpoint que a aplicação testada chama
    @PostMapping
    public ResponseEntity<Object> autorizar(@RequestBody String corpo) throws Exception {
        String registroId = mapper.readTree(corpo).path("registroId").asText();
        return simulador.responder("autorizacoes", registroId, corpo);
    }

    // o que os cenários usam
    public void aceitar(ScenarioContext ctx, String id) { programar(ctx, id, RespostaProgramada.of(200, Map.of("status", "ACEITO"))); }
    public void negar(ScenarioContext ctx, String id)   { programar(ctx, id, RespostaProgramada.of(422, Map.of("status", "NEGADO"))); }
    public void falhar(ScenarioContext ctx, String id)  { programar(ctx, id, RespostaProgramada.of(500, Map.of("erro", "falha simulada"))); }
}
```

### 7.3 Cenário

```java
@Component
public class LiquidacaoNegadaScenario implements Scenario {

    private final RegistroDriver registro;
    private final AutorizacaoSimulada autorizacao;

    // construtor...

    public String name() { return "liquidacao-negada"; }
    public String description() { return "API externa responde 422: registro vai para LIQUIDACAO_NEGADA"; }

    public void execute(ScenarioContext ctx) throws Exception {
        String id = registro.novoRegistro(ctx);
        autorizacao.negar(ctx, id);                     // programa a API ANTES de disparar

        registro.avancar(ctx, id, "REGISTRO_CRIADO", "RECEBIDO");
        registro.avancar(ctx, id, "VALIDACAO_CONCLUIDA", "VALIDADO");
        registro.avancar(ctx, id, "APURACAO_CONCLUIDA", "APURADO");
        registro.avancar(ctx, id, "LIQUIDACAO_CONCLUIDA", "LIQUIDACAO_NEGADA");

        ctx.step("API externa chamada uma única vez", () ->
                assertThat(autorizacao.chamadasRecebidas(id)).hasSize(1));
    }
}
```

### 7.4 Catálogo mínimo de cenários para máquina de estado

| Cenário | O que garante |
|---|---|
| Fluxo completo | Todas as transições válidas, com Mongo e mensagens de saída corretos |
| Evento duplicado | Mesmo evento duas vezes não gera nova transição nem nova mensagem |
| Não retrocede | Evento de estado anterior é ignorado |
| Contrato de saída | Mensagem publicada tem os campos e valores esperados |
| API externa: aceito / negado / erro | Cada resposta leva ao estado correto. Erro registra FALHA e não muda o estado |
| API externa lenta | Resposta mais lenta que o lock não causa processamento duplicado |
| Mensagem inválida | Vai para a DLQ após o `MaxDeliveryCount` |
| Eventos fora de ordem | Comportamento definido e estável |

---

## 8. Passo a passo de implementação

### Fase 0: alinhamento (este documento)
- [ ] Discutir e aprovar o padrão com os times
- [ ] Definir os pontos em aberto (seção 11)

### Fase 1: ajustes na aplicação testada
- [ ] Externalizar filas, collection e URLs de APIs externas em variáveis de ambiente (4.1)
- [ ] Implementar o **marcador de fim de processamento** com `eventoId`, gravado no sucesso **e** na falha (4.2)
- [ ] Garantir `eventoId` na entrada e `correlationId` na saída (4.3)
- [ ] Garantir uma chave controlável pelo teste no payload das APIs externas (4.4)
- [ ] Revisar os itens de robustez: keep-alive, lock renew, idempotência, concorrência (4.5)

### Fase 2: infraestrutura de teste
- [ ] Criar as filas exclusivas de teste (entrada e saída) no namespace de teste
- [ ] Definir a collection de teste no Mongo
- [ ] Subir a instância isolada da aplicação testada apontando para os recursos de teste
- [ ] Apontar as URLs de APIs externas da instância isolada para a aplicação de teste (`.../simulador`)

### Fase 3: aplicação de teste (framework)
- [ ] Criar o projeto Spring Boot (web, data-mongodb, azure-messaging-servicebus, assertj-core, awaitility)
- [ ] Implementar `MessageBus` / `ServiceBusMessageBus` (6.1)
- [ ] Implementar `DocumentStore` / `MongoDocumentStore` (6.2)
- [ ] Implementar `Scenario`, `ScenarioContext`, `ScenarioExecutor` e relatórios (6.3, 6.4)
- [ ] Implementar `SimuladorHttp` no Mongo com TTL (6.5)
- [ ] Implementar `ExecucaoController` (6.6)

### Fase 4: camada do time
- [ ] Criar o driver de negócio (7.1)
- [ ] Criar as APIs simuladas do domínio (7.2)
- [ ] Implementar os cenários do catálogo mínimo (7.4)

### Fase 5: pipeline
- [ ] Etapa no pipeline: deploy da instância isolada → `POST /execucoes` → falhar o pipeline se o retorno não for 200
- [ ] Publicar o JSON de resultado como artefato da execução

### Fase 6: escala para outros times
- [ ] Extrair o pacote `framework` para um artefato Maven (ex.: `test-harness-core`)
- [ ] Cada time cria a sua aplicação de teste dependendo dele, com seus drivers e cenários
- [ ] Documentar o guia "como criar um cenário"

---

## 9. Convenções

| Item | Convenção |
|---|---|
| Nome do cenário | `kebab-case`, descrevendo o comportamento: `liquidacao-negada`, `evento-duplicado` |
| Classe do cenário | `<Comportamento>Scenario`, um arquivo por cenário em `cenarios/casos` |
| ID de registro de teste | `TESTE-<runId>`, fácil de identificar e limpar |
| Passos | Um `ctx.step` por ação ou validação relevante, com descrição em linguagem de negócio |
| Asserções | AssertJ (`assertThat`), nunca `if` + `throw` manual |
| Esperas | Awaitility ou `MessageBus.receive` com timeout, **nunca** `Thread.sleep` |
| Limpeza | Sempre via `ctx.onCleanup` (o driver já faz isso em `novoRegistro`) |
| APIs externas | Sempre programar a resposta antes de disparar a mensagem |

---

## 10. Execução local e debug

1. Subir Mongo e o emulador do Service Bus com `docker compose` (só localmente).
2. Rodar as duas aplicações no IntelliJ em modo debug, com a aplicação testada apontando para as filas de teste.
3. Ao debugar com breakpoints:
   - aumentar `TIMEOUT_CENARIO` (ex.: `10m`) na aplicação de teste;
   - aumentar o `LockDuration` da fila no emulador (máximo `PT5M`), para a mensagem não ser reentregue enquanto o código está parado.

---

## 11. Pontos em aberto para discussão

1. **Marcador de fim**: novo array `processamentos` ou último item no array de *steps* já existente?
2. **Chave nas APIs externas**: todos os payloads têm um campo que o teste controla? Onde não houver, usar header?
3. **Concorrência no mesmo registro**: `@Version` (lock otimista) ou Sessions no Service Bus?
4. **Idempotência por `eventoId`**: implementar já nesta fase?
5. **Collections do harness** (`harness_*`): no mesmo database da aplicação ou num database próprio?
6. **Resposta síncrona** do `POST /execucoes`: qual é o timeout do gateway? Precisamos já da versão assíncrona?
7. **Dono do `test-harness-core`**: qual time mantém a biblioteca compartilhada?

---

## 12. Riscos e limitações

| Risco | Mitigação |
|---|---|
| Duas execuções simultâneas em réplicas diferentes competindo pela fila de saída | Premissa de uma execução por vez. Se mudar, mover a caixa de entrada para o Mongo |
| Lixo de execuções interrompidas | TTL de 1 dia nas collections do harness + IDs `TESTE-*` fáceis de limpar |
| Mensagens pendentes na fila de entrada após uma falha | Filas de teste exclusivas. Cenários usam IDs únicos e não são afetados |
| Teste passa, mas a aplicação real usa outra configuração | A instância isolada usa a **mesma imagem** da produtiva, mudando só variáveis de ambiente |
| Timeout do gateway em suítes longas | Evoluir para execução assíncrona (202 + polling) |

---

## Referência

Há um projeto de exemplo funcional, com aplicação testada, aplicação de teste, `docker-compose` com emulador do Service Bus, Mongo, duas réplicas e balanceador, e 6 cenários. Ele foi validado de ponta a ponta em sequência e em paralelo e pode servir de ponto de partida para a Fase 3.
