# teste-cucumber

Cenários **Cucumber (Gherkin em português)** contra uma instância isolada da aplicação testada (`servico-estado`). Os cenários publicam na fila de entrada, esperam o fim do processamento no MongoDB, validam o documento e a fila de saída, e simulam a API externa.

## Rodando

Pré-requisito: Mongo + emulador do Service Bus e o `servico-estado` rodando, apontando para as filas de teste:

```bash
# na raiz do repositório
docker compose up -d mongo sqlserver servicebus-emulator

cd servico-estado && mvn package -DskipTests
FILA_ENTRADA=rt-entrada-teste FILA_SAIDA=rt-saida-teste MONGO_COLLECTION=registros_teste \
API_AUTORIZACAO_URL=http://localhost:8080/simulador \
  java -jar target/servico-estado-1.0.0.jar
```

Depois:

```bash
cd teste-cucumber
mvn test                                              # todos os cenários
mvn test -Dcucumber.filter.tags="@smoke"              # só os marcados com @smoke
mvn test -Dcucumber.filter.tags="@api-externa"        # só a liquidação
mvn test -Dcucumber.filter.tags="not @api-externa"
```

Relatórios: `target/cucumber-report.html` e `target/cucumber-report.json`.

> Durante o `mvn test` sobe um servidor web na porta `8080` (`PORT`), que é a **API externa simulada**. A aplicação testada precisa conseguir chegar nela (`API_AUTORIZACAO_URL`).

### Variáveis de ambiente

| Variável | Padrão |
|---|---|
| `FILA_ENTRADA` / `FILA_SAIDA` | `rt-entrada-teste` / `rt-saida-teste` |
| `MONGO_URI` / `MONGO_DATABASE` / `MONGO_COLLECTION` | `mongodb://localhost:27017` / `reforma_tributaria` / `registros_teste` |
| `SERVICEBUS_CONNECTION_STRING` | emulador local |
| `TIMEOUT_CENARIO` | `30s` |
| `PORT` (API simulada) | `8080` |

## Estrutura

```
src/test/
├── resources/
│   ├── features/                    ← cenários em Gherkin (o que o time lê e escreve)
│   │   ├── maquina_de_estado.feature
│   │   ├── liquidacao.feature
│   │   └── contrato_saida.feature
│   ├── application.yml              ← filas, Mongo, timeout (variáveis de ambiente)
│   └── junit-platform.properties    ← plugins de relatório, glue
└── java/br/com/exemplo/cucumber/
    ├── RunCucumberTest.java         ← suíte JUnit 5 que executa os .feature
    ├── config/                      ← Spring + Cucumber (@CucumberContextConfiguration)
    ├── support/                     ← GENÉRICO: MessageBus, DocumentStore, SimuladorHttp
    ├── dominio/                     ← drivers de negócio, API simulada, estado do cenário
    └── steps/                       ← step definitions (frases do Gherkin -> código) + hooks
```

## Como as peças se conectam

| Peça | Papel |
|---|---|
| `.feature` | Descreve o comportamento em linguagem de negócio |
| `steps/*Steps` | Cada frase vira um método (`@Dado`, `@Quando`, `@Entao`). Ficam curtos e delegam ao driver |
| `ContextoDoCenario` (`@ScenarioScope`) | Estado de **um** cenário compartilhado entre as classes de steps: `registroId` único, último `eventoId`, última mensagem de saída |
| `RegistroDriver` | Publicar evento, esperar o marcador de fim no Mongo (polling, sem sleep), ler a saída |
| `AutorizacaoSimulada` | Endpoint falso da API externa + programação da resposta por registro |
| `Hooks` | `@After` limpa o Mongo e o simulador, mesmo se o cenário falhar |

### Exemplo

```gherkin
Esquema do Cenário: API de autorização responde <resposta>
  Dado um registro no estado "APURADO"
  E que a API de autorização vai responder "<resposta>"
  Quando o evento "LIQUIDACAO_CONCLUIDA" é publicado na fila de entrada
  Então o processamento do evento termina com sucesso
  E o registro está no estado "<estado_final>" no Mongo
  E é publicada uma mensagem de saída com o estado "<estado_final>"
  E a API de autorização foi chamada 1 vez

  Exemplos:
    | resposta | estado_final      |
    | ACEITO   | LIQUIDADO         |
    | NEGADO   | LIQUIDACAO_NEGADA |
```

```java
@Quando("o evento {string} é publicado na fila de entrada")
public void oEventoEPublicado(String tipoEvento) {
    contexto.ultimoEventoId(registro.publicar(contexto.registroId(), tipoEvento));
}

@Entao("o processamento do evento termina com sucesso")
public void oProcessamentoTerminaComSucesso() {
    Document fim = registro.aguardarFimDoProcessamento(contexto.registroId(), contexto.ultimoEventoId());
    assertThat(fim.getString("status")).isEqualTo("SUCESSO");
}
```

## Criando um cenário novo

1. Escreva o cenário no `.feature`, reaproveitando as frases que já existem.
2. Rode `mvn test`: se uma frase não tiver step, o Cucumber imprime o esqueleto do método para você copiar.
3. Implemente o step delegando ao driver. Lógica técnica nova vai para o driver, não para o step.

## Observações

- **Versão do JUnit**: o Cucumber 7.34 precisa do JUnit Platform 1.13+, então o `pom.xml` sobrescreve `junit-jupiter.version` (o Spring Boot 3.5 traz o 5.12).
- **Acentos no console**: se aparecerem como `?`, é o locale da máquina. Rode com `LANG=C.UTF-8`. Os relatórios HTML/JSON não são afetados.
- **API simulada e rede**: se o Cucumber rodar num agente de pipeline que a instância isolada não alcança, a API simulada precisa ficar num serviço acessível (por exemplo, a aplicação `teste-automatizado` deste repositório, que já expõe o simulador com o estado no Mongo).
