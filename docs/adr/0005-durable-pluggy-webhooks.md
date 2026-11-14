# ADR 0005 — recebimento durável e worker de webhooks

- Estado: implementado localmente; implantação e registro na Pluggy pendentes.
- Data: 13/11/2026, horário de Fortaleza.
- Escopo: `item/created`, `item/updated` e `item/error` no serviço Node/Next existente.

## Problema e decisão

O exemplo recebido aguardava handlers dentro da requisição. Isso poderia atrasar a resposta ou perder processamento se apenas uma promessa fosse disparada sem persistência. O requisito do usuário é confirmar em menos de cinco segundos e executar trabalho pesado depois.

Adotar uma inbox SQLite local com WAL e `synchronous=FULL`, gravando o sinal imutável antes do 202, e um worker independente. A chave `(clientId, eventId)` evita duplicação; repetição com conteúdo central conflitante não sobrescreve o registro. Usar o SQLite nativo do Node evita um novo serviço externo nesta etapa. Não usar `after()`, `setTimeout` ou promessa descartada como fila durável.

O servidor e o worker devem compartilhar o mesmo arquivo em volume local persistente de um único host. Essa escolha não serve para discos efêmeros ou várias máquinas independentes; essas implantações precisam de uma fila/banco compartilhado antes da ativação. Limite curto de lock e deadline de corpo reduzem o caminho do ACK, mas não constituem SLA sob qualquer armazenamento ou carga.

## Autenticidade e confiança

Registrar o webhook com segredo em cabeçalho por `POST /webhooks`, verificá-lo com comparação de hashes de tamanho fixo e também conferir o `clientId`. Aceitar o segredo anterior durante rotação. Não inventar HMAC onde o contrato do fornecedor documenta segredo compartilhado. Não usar `webhookUrl` de Item/Connect Token, que não envia esses cabeçalhos. [Contrato oficial](https://docs.pluggy.ai/en/docs/developer-tools/webhooks-ref).

Manter somente os identificadores na inbox. O worker consulta o Item atual pelo SDK da aplicação, em vez de confiar em mensagens de erro ou dados financeiros do corpo. A projeção interna guarda apenas metadados de ciclo de vida e não estabelece vínculo de usuário. Login, associação autorizada de Item e importação para Android continuam pendentes.

## Concorrência e falhas

Reivindicação e conclusão usam transações; token e expiração do lease impedem escrita por worker antigo. Um Item tem somente um lease ativo. Conclusão e projeção são atômicas, e versões antigas não rebaixam a observação atual. Retry tem backoff e máximo de cinco tentativas, com recuperação administrativa explícita de eventos mortos.

O timeout do worker ignora resultados tardios, mas não cancela a requisição interna do SDK. Falhas de banco deixam o lease para recuperação e exigem reinício supervisionado. O receptor retorna 503 se a configuração ou o commit falhar; confirmar sem persistência esconderia uma perda. [Execução, limites e operação](../../server/WEBHOOKS.md).

## Evidência

Testes cobrem autenticação, envelope, duplicação, persistência após reinício, concorrência, perda de lease, rollback, reordenação, retries, deadlines e respostas sem vazamento. A [validação](../validation-pluggy-webhooks.md) separa tempos locais de garantia de hospedagem. Nenhuma credencial real foi lida ou alterada, nem houve registro de webhook, implantação ou chamada autenticada à Pluggy.
