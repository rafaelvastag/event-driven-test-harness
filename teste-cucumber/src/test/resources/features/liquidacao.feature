# language: pt
@api-externa
Funcionalidade: Liquidação com autorização externa
  Ao receber LIQUIDACAO_CONCLUIDA, o serviço consulta a API de autorização
  e decide o estado final do registro conforme a resposta.

  Contexto:
    Dado um registro no estado "APURADO"

  Esquema do Cenário: API de autorização responde <resposta>
    Dado que a API de autorização vai responder "<resposta>"
    Quando o evento "LIQUIDACAO_CONCLUIDA" é publicado na fila de entrada
    Então o processamento do evento termina com sucesso
    E o registro está no estado "<estado_final>" no Mongo
    E é publicada uma mensagem de saída com o estado "<estado_final>"
    E a API de autorização foi chamada 1 vez

    Exemplos:
      | resposta | estado_final      |
      | ACEITO   | LIQUIDADO         |
      | NEGADO   | LIQUIDACAO_NEGADA |

  Cenário: API de autorização com erro
    Dado que a API de autorização vai responder "ERRO"
    Quando o evento "LIQUIDACAO_CONCLUIDA" é publicado na fila de entrada
    Então o processamento do evento termina com falha contendo "HTTP 500"
    E o registro está no estado "APURADO" no Mongo
    E nenhuma mensagem de saída é publicada
