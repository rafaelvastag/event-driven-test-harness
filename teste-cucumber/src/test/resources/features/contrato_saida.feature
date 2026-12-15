# language: pt
@contrato
Funcionalidade: Contrato da mensagem de saída
  A mensagem publicada a cada transição precisa ter os campos que os
  consumidores esperam.

  @smoke
  Cenário: Mensagem de saída da criação do registro
    Quando o evento "REGISTRO_CRIADO" é publicado na fila de entrada
    Então é publicada uma mensagem de saída com o estado "RECEBIDO"
    E a mensagem de saída tem os campos:
      | campo          | valor                |
      | registroId     | {registro do cenário} |
      | eventoId       | {último evento}      |
      | estadoAnterior | {nulo}               |
      | estadoAtual    | RECEBIDO             |
