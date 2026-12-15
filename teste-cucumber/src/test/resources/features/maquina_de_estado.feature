# language: pt
@maquina-de-estado
Funcionalidade: Máquina de estado do registro
  Como serviço da reforma tributária
  Quero avançar o registro conforme os eventos que chegam na fila
  Para que ele siga o fluxo e nunca volte para um estado anterior

  @smoke
  Cenário: Criação do registro
    Quando o evento "REGISTRO_CRIADO" é publicado na fila de entrada
    Então o processamento do evento termina com sucesso
    E o registro está no estado "RECEBIDO" no Mongo
    E é publicada uma mensagem de saída com o estado "RECEBIDO"

  Esquema do Cenário: Avanço de <estado_atual> para <novo_estado>
    Dado um registro no estado "<estado_atual>"
    Quando o evento "<evento>" é publicado na fila de entrada
    Então o processamento do evento termina com sucesso
    E o registro está no estado "<novo_estado>" no Mongo
    E é publicada uma mensagem de saída com o estado "<novo_estado>"

    Exemplos:
      | estado_atual | evento              | novo_estado |
      | RECEBIDO     | VALIDACAO_CONCLUIDA | VALIDADO    |
      | VALIDADO     | APURACAO_CONCLUIDA  | APURADO     |

  Cenário: Evento duplicado não gera nova transição
    Dado um registro no estado "VALIDADO"
    Quando o evento "VALIDACAO_CONCLUIDA" é publicado na fila de entrada
    Então o processamento do evento termina com sucesso
    E o registro está no estado "VALIDADO" no Mongo
    E o histórico do registro tem 2 transições
    E nenhuma mensagem de saída é publicada

  Cenário: Evento de um estado anterior é ignorado
    Dado um registro no estado "APURADO"
    Quando o evento "VALIDACAO_CONCLUIDA" é publicado na fila de entrada
    Então o processamento do evento termina com sucesso
    E o registro está no estado "APURADO" no Mongo
    E o histórico do registro tem 3 transições
    E nenhuma mensagem de saída é publicada
