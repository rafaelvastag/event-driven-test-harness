# Harness de teste – Reforma Tributária

> 🥒 Versão com **Cucumber/Gherkin** dos mesmos cenários: [`teste-cucumber/`](teste-cucumber/README.md).
>
> 📄 A proposta de padrão para os times (contexto, decisões, passo a passo e pontos em aberto) está em [`docs/proposta-testes-automatizados.md`](docs/proposta-testes-automatizados.md).

Dois projetos e um ambiente Docker isolado:

| Projeto | Papel |
|---|---|
| `servico-estado` | Aplicação **testada**. Ouve a fila de entrada, avança a máquina de estado no Mongo (nunca recua) e publica cada transição na fila de saída. |
| `teste-automatizado` | Aplicação **de teste**. Recebe pelo endpoint a lista de cenários, executa e devolve o resultado de cada um, passo a passo. Publica e lê as filas **sob demanda** (não tem listener). |

## Subindo

```bash
docker compose up -d --build
```

Sobe: Mongo, SQL Server (dependência do emulador), emulador do Service Bus, `servico-estado`, **duas réplicas** do `teste-automatizado` (`REPLICAS_TESTE`, padrão 2) e um nginx como `balanceador` na porta 8080, imitando o ambiente corporativo.

As filas ficam em `servicebus/Config.json`: `rt-entrada`/`rt-saida` (simulando as produtivas) e `rt-entrada-teste`/`rt-saida-teste` (as exclusivas do teste, usadas por padrão).

### Variáveis de ambiente (iguais nas duas aplicações)

| Variável | Padrão no compose |
|---|---|
| `FILA_ENTRADA` | `rt-entrada-teste` |
| `FILA_SAIDA` | `rt-saida-teste` |
| `MONGO_COLLECTION` | `registros_teste` |
| `MONGO_DATABASE` | `reforma_tributaria` |
| `MONGO_URI` | `mongodb://mongo:27017` |
| `SERVICEBUS_CONNECTION_STRING` | connection string do emulador |
| `API_AUTORIZACAO_URL` (só testada) | `http://teste-automatizado:8080/simulador` |
| `TIMEOUT_CENARIO` (só teste) | `30s` |
| `THREADS_PARALELO` (só teste) | `4` |

Para trocar: `FILA_ENTRADA=outra-fila docker compose up -d` ou um arquivo `.env` na raiz.
Fila nova precisa existir no `Config.json` do emulador.

## Usando

```bash
# cenários disponíveis
curl localhost:8080/cenarios

# executa os escolhidos, em sequência
curl -X POST localhost:8080/execucoes -H 'Content-Type: application/json' \
  -d '{"cenarios": ["fluxo-completo", "nao-retrocede"]}'

# todos, em paralelo
curl -X POST localhost:8080/execucoes -H 'Content-Type: application/json' -d '{"paralelo": true}'
```

Respostas: **200** todos passaram · **422** algum falhou · **400** cenário inexistente.

```json
{
  "sucesso": false, "total": 1, "sucessos": 0, "falhas": 1, "duracaoMs": 30118,
  "cenarios": [{
    "cenario": "publica-transicao", "runId": "af00057b-...", "sucesso": false,
    "erro": "Condition ... didn't complete within 30 seconds ...",
    "passos": [
      { "descricao": "Publica REGISTRO_CRIADO na fila de entrada", "sucesso": true, "duracaoMs": 14 },
      { "descricao": "Registro gravado no Mongo como RECEBIDO", "sucesso": false, "duracaoMs": 30100, "erro": "..." }
    ]
  }]
}
```

## Estrutura do `teste-automatizado`

```
framework/            ← genérico, não conhece o domínio (vira biblioteca para outros times)
  mensageria/         MessageBus (publish/receive sob demanda) + ServiceBusMessageBus
  banco/              DocumentStore (findById/deleteById) + MongoDocumentStore
  execucao/           Scenario, ScenarioContext, ScenarioExecutor, relatórios
  simulador/          SimuladorHttp: respostas programadas por chave + registro de chamadas
api/                  ExecucaoController (GET /cenarios, POST /execucoes)
cenarios/
  suporte/            RegistroDriver: ações de negócio reutilizáveis (enviar, aguardar, ler saída)
                      AutorizacaoSimulada: a API externa falsa + aceitar/negar/falhar
  casos/              um arquivo por cenário
```

### Criando um cenário

Uma classe, anotada com `@Component`. Ela aparece sozinha no endpoint:

```java
@Component
public class MeuCenario implements Scenario {

    private final RegistroDriver registro;

    public MeuCenario(RegistroDriver registro) { this.registro = registro; }

    public String name() { return "meu-cenario"; }

    public void execute(ScenarioContext ctx) throws Exception {
        String id = registro.novoRegistro(ctx);            // id exclusivo + limpeza automática

        String eventoId = ctx.step("Envia criação", () ->  // cada step vira linha no relatório
                registro.enviar(id, "REGISTRO_CRIADO"));

        ctx.step("Mongo em RECEBIDO", () ->
                assertThat(registro.aguardarProcessamento(id, eventoId).getString("estado"))
                        .isEqualTo("RECEBIDO"));
    }
}
```

Qualquer exceção = falha (as asserções do AssertJ já lançam). Esperas usam Awaitility, nunca `sleep`.

## Decisões importantes

- **Isolamento por `runId`**: cada cenário usa um `registroId` próprio e o manda como `correlationId`. Por isso cenários podem rodar em paralelo contra a mesma instância.
- **Caixa de entrada em memória**: ao ler uma fila, o `ServiceBusMessageBus` guarda tudo o que leu separado por `correlationId`, e cada cenário só pega o que é dele.
- **Marcador de fim de processamento**: no final de cada mensagem, a aplicação faz um `$push` em `processamentos` com `{eventoId, status: SUCESSO|FALHA, detalhe}`. É SEMPRE a última escrita, mesmo quando o evento é ignorado ou dá erro (o `catch` grava FALHA e relança). O teste faz polling até aparecer o marcador do seu `eventoId`:
  - `SUCESSO` → valida o resultado;
  - `FALHA` → o cenário quebra na hora, com o motivo, sem esperar o timeout;
  - nada → timeout (só acontece se a aplicação morreu ou nem chegou a gravar o registro).
- **API externa simulada**: a URL da API vem de `API_AUTORIZACAO_URL`. No teste, ela aponta para `/simulador/autorizacoes` da própria aplicação de teste. Antes de disparar a mensagem, o cenário programa a resposta para o seu registro (`autorizacao.aceitar/negar/falhar(ctx, id)`), e o `SimuladorHttp` guarda também as chamadas recebidas para verificação. Rota sem programação responde 501 com uma mensagem clara.
- **Várias réplicas da aplicação de teste**: a chamada da API externa pode cair em qualquer réplica, então as respostas programadas e as chamadas recebidas pelo simulador ficam no Mongo (`harness_simulador_respostas` e `harness_simulador_chamadas`, com TTL de 1 dia).
- **Uma execução por vez (premissa)**: a caixa de entrada das filas fica em memória. A leitura é sob demanda e quem lê é sempre a réplica que recebeu a request, então as outras réplicas não consomem a fila. Se um dia houver execuções simultâneas, a caixa precisa ir para o Mongo.
- **Limpeza**: `ctx.onCleanup(...)` roda ao final mesmo com falha (`novoRegistro` já agenda a remoção do documento).

## Escalando para outros times

1. Extrair o pacote `framework` para um artefato Maven próprio (ex.: `test-harness-core`).
2. Cada time cria o seu `teste-automatizado` dependendo dele, com o seu `Driver` de domínio e os seus cenários.
3. Para outro broker ou banco, basta uma nova implementação de `MessageBus` ou `DocumentStore`. Os cenários não mudam.

## Observações

- O `Dockerfile` baixa as dependências do Maven Central. Na rede corporativa, aponte para o Nexus/Artifactory com um `settings.xml`.
- A imagem `mssql/server` é amd64. Em Mac com Apple Silicon, habilite a emulação Rosetta no Docker Desktop.
- O emulador pede cerca de 2 GB de RAM livres.
