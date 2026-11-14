# Preparação do plugin Open Finance / Pluggy

Status: endpoint protegido, frontend Pluggy Connect e webhook durável com worker preparados em `server/`; login, vínculo de conexão e importação são integração futura. Não é backend implantado nem conexão bancária validada. Consulta das fontes: 13/11/2026.

## Stack recomendada do endpoint

Para o backend novo do Katto, recomenda-se **Node.js com TypeScript e o SDK oficial `pluggy-sdk`**. A escolha favorece integração curta e contratos tipados, com exemplo oficial de emissão de token. Não significa que o Android precise abandonar Kotlin. C#/.NET e Java também possuem SDKs oficiais; Python e PHP podem usar a API REST. cURL serve para fazer requisições e diagnosticar o fluxo, não para hospedar um endpoint autenticado. A comparação, as hipóteses e o contrato estão no [ADR 0003](../adr/0003-connect-token-backend.md).

A stack foi adotada no endpoint Next.js preparado. Não há backend implantado, credenciais provisionadas ou conexão real ativada. O preview interativo usa somente dados locais de demonstração.

## Distinção do serviço

[Meu Pluggy](https://meu.pluggy.ai/) é apresentado pela Pluggy como carteira de dados para Open Finance do consumidor. O link não fornece, sozinho, uma API autenticada para o Katto. A integração de aplicativo deve seguir a [documentação oficial Pluggy](https://docs.pluggy.ai/en/docs/authentication) e usar o Connect Widget para consentimento e autenticação.

## Fronteira de confiança

A API Key da Pluggy é de acesso amplo e pertence ao servidor. `CLIENT_ID`, `CLIENT_SECRET` e API Keys nunca vão no APK, no banco local, em backups, em campos de configuração da UI, em logs nem no Git. O app recebe somente uma sessão própria e um Connect Token com escopo restrito. A documentação consultada informa validade de 30 minutos para Connect Token e recomenda um por nova conexão/atualização; tratar esses limites como contrato do provedor sujeito a revisão.

A API Key expira em duas horas e deve ser reutilizada até sua renovação no backend; não chamar `/auth` para cada requisição do aplicativo. Reutilizar a instância do SDK é a linha de base de cache por processo; testar renovação concorrente e coordenar instâncias quando necessário. Configurar limite próprio por usuário/IP no endpoint Katto e respeitar `429` do fornecedor. Esses controles são requisitos do futuro backend, não funcionalidades já ativas. [Autenticação](https://docs.pluggy.ai/en/reference/authentication), [limites](https://docs.pluggy.ai/en/reference/rate-limits).

Fluxo proposto:

1. Usuário autenticado no backend do Katto solicita conectar uma instituição e vê finalidade, dados acessados e política de exclusão.
2. Backend autentica na Pluggy e emite Connect Token com `options.clientUserId` derivado da identidade no servidor; não confiar em ID de usuário enviado pelo aplicativo.
3. App abre experiência Connect oficial aprovada, com OAuth/deep link configurado. Credenciais bancárias são tratadas pelo fluxo do provedor.
4. Resultado contém `itemId`; backend confirma propriedade da conexão antes de associar dados ao usuário.
5. Backend consulta contas, transações, faturas e investimentos segundo escopo e consentimento, normaliza e entrega ao app um snapshot paginado ou incremental.
6. App aplica importação em transação local e registra origem, ID externo, horário da última sincronização e cursor confirmado.

Somente leitura nesta fase. Não incluir criação de pagamentos, transferências ou alteração de dados bancários.

## Endpoint preparado

`POST /api/connect-token` está implementado em `server/app/api/connect-token/route.ts`. O adaptador de autenticação retorna `null` por padrão, portanto a rota responde 401 até configurar login. O usuário escolheu explicitamente deixar essa integração para depois.

O servidor usa `process.env.CLIENT_ID` e `process.env.CLIENT_SECRET`, configurados manualmente pelo usuário, apenas no módulo `server-only`. O corpo pode ser `{}`; `clientUserId` opcional precisa corresponder à sessão verificada. O SDK recebe `createConnectToken(undefined, { clientUserId: user.id, avoidDuplicates: true })`. A resposta bem-sucedida contém somente `accessToken`, sem cache. Não há suporte a reconexão/`itemId` nesta rota.

A implementação inclui limite por usuário/processo, validação de corpo de até 4 KiB e sanitização de erros. Não foram enviadas chamadas reais à Pluggy. Veja [execução e autenticação](../../server/README.md) e [evidência de validação](../validation-connect-token.md).

## Widget web preparado

`GET /open-finance` apresenta o componente React Pluggy Connect. A ação de conectar usa o endpoint POST existente; sem login, exibe erro recuperável 401 antes de carregar o SDK no navegador. Token fica no estado transitório da tentativa. Há cancelamento, tempo limite de preparação, nova tentativa, `onLoadError`, `onError` e proteção contra callbacks de tentativas anteriores. Não há logs de tokens ou de `itemData`.

A opção `includeSandbox` começa ativada, conforme o código solicitado; inclui instituições de teste e deve ser desativada em produção. Ela não limita a seleção aos conectores de teste. `onSuccess` fornece somente `item.id` ao callback opcional `onConnected`; a página não o envia a endpoint fictício. Persistência, autorização de propriedade e sincronização continuam pendentes. [Introdução oficial](https://docs.pluggy.ai/en/docs/connect-widget/introduction), [ambientes](https://docs.pluggy.ai/en/docs/connect-widget/environments), [validação local](../validation-connect-widget.md).

## Webhook preparado

`POST /api/webhooks/pluggy` verifica segredo configurado em `X-Pluggy-Webhook-Secret` e a aplicação (`clientId`). Registre pelo recurso `POST /webhooks`, pois `webhookUrl` em Item/Connect Token não envia cabeçalhos personalizados. Configuração ausente retorna 503. A inbox SQLite durável deduplica `(clientId, eventId)` e é confirmada antes do 202; trabalho pesado fica no processo `pnpm webhooks:worker`.

O worker trata os três sinais de Item consultando a fonte autorizada e grava somente metadados internos de status. Não confia em `clientUserId` ou erro do payload, não cria propriedade de usuário e não importa saldos/transações. Leases, transações, backoff, limite de tentativas e repetição administrativa evitam perda silenciosa e escrita por worker antigo. Requer host/volume local persistente compartilhado entre Next e worker; não é fila para armazenamento efêmero. [Operação e limites](../../server/WEBHOOKS.md), [decisão](../adr/0005-durable-pluggy-webhooks.md) e [evidência](../validation-pluggy-webhooks.md).

## Contrato proposto entre app e backend

Os caminhos abaixo são do Katto e não reproduzem endpoints da Pluggy. Precisam de implementação, autenticação, testes e revisão antes de ativação.

| Operação | Resposta mínima | Regras |
| --- | --- | --- |
| `GET /v1/openfinance/capabilities` | fornecedor, versão de contrato, produtos e estado | Sem dados de terceiros; distinguir indisponível de desconectado. |
| `POST /v1/openfinance/connect-sessions` | ID da sessão, token limitado ou URL de sessão, expiração | Usuário autenticado; rate limit; token sem cache persistente. |
| `POST /v1/openfinance/connections` | conexão confirmada, estado e produtos | Verificar posse do Item no servidor; pedido idempotente. |
| `GET /v1/openfinance/connections` | conexões do usuário e última atualização | Isolamento por usuário; sem expor credenciais. |
| `POST /v1/openfinance/connections/{id}/sync` | ID de trabalho, estado | Aceita chave de idempotência; trabalho assíncrono e limitado. |
| `GET /v1/openfinance/changes?cursor=...` | entidades, tombstones, próximo cursor | Cursor ligado ao usuário; paginação; datas e moeda explícitas. |
| `DELETE /v1/openfinance/connections/{id}` | confirmação de revogação/remoção | Distinguir revogar no provedor e apagar cópia local; preservar/excluir histórico conforme escolha. |

DTO de transação normalizada deve carregar `provider`, `connectionId`, `accountId`, `externalId`, `amountMinor`, `currency`, `occurredOn`, `description`, `status`, `updatedAt` e relação com fatura quando disponível. Não usar `Double` para centavos. Preservar metadados externos separadamente de campos ajustados pelo usuário.

Na criação da sessão, o servidor deriva `options.clientUserId` da identidade autenticada. Em reconexões, recebe no máximo um `connectionId` local, resolve o `itemId` e verifica propriedade antes de emitir o token. Não repassar `options`, `clientUserId`, webhook ou callback arbitrários do cliente. A resposta de token recebe `Cache-Control: no-store`. O SDK atual usa `createConnectToken(itemId?, options?)`; verificar assinatura e requisitos `engines` da versão fixada no lockfile ao implementar. [SDK Node](https://github.com/pluggyai/pluggy-node/blob/master/src/client.ts).

## Estados e tratamento de erro

`UNCONFIGURED` → `READY` → `CONNECTING` → `SYNCING` → `CONNECTED`. Estados adicionais: `USER_ACTION_REQUIRED`, `CONSENT_EXPIRED`, `TEMPORARILY_UNAVAILABLE`, `ERROR` e `DISCONNECTED`.

- Preparação inicial apresenta `UNCONFIGURED` e explica a dependência de backend; não cria dados fictícios como se tivessem vindo do banco.
- Sem internet: manter última cópia e informar sua data.
- Sessão expirada: obter nova sessão; não insistir em token vencido.
- MFA/consentimento: encaminhar ao Connect; não solicitar senha em formulário próprio.
- Falha parcial: manter cursor anterior até commit local completo; retomar com idempotência.
- Conta de moeda não suportada: mostrar como indisponível para consolidação em BRL, sem conversão inventada.

## Sincronização e reconciliação

A chave `(provider, connectionId, externalId)` impede duplicação. Eventos de atualização e exclusão do provedor precisam ser refletidos, inclusive transação pendente que muda de ID ou estado. Matching por valor e data pode sugerir conciliação de lançamento manual, mas não deve mesclar silenciosamente registros ambíguos. Pagamento de cartão e transferência entre contas próprias requerem classificação de natureza antes de consolidar o gráfico de consumo.

Webhooks HTTPS são recebidos pelo backend, não pelo Android. Aplicar a verificação de autenticidade suportada pelo contrato atual do provedor, controle de repetição, fila e verificação de propriedade. Reconsultar a fonte autorizada antes de confiar em conteúdo de evento. Não assumir entrega única ou ordem perfeita.

## Critérios antes de ativar conexão real

- Sandbox Pluggy validado, credenciais provisionadas no servidor e nenhum segredo extraído do APK ou dos backups.
- Autenticação do backend, isolamento entre dois usuários, revogação e expiração testados.
- Conexão, MFA, cancelamento, timeout, reautorização e erro de instituição testados.
- Importação paginada idempotente; atualização/exclusão externa; restauração local sem ressuscitar conexão revogada.
- Política de tratamento de dados e retenção apresentada no fluxo; coleta e telemetria mínimas.
- Observabilidade sem descrições financeiras, tokens ou saldos nos logs.
- Contrato e custos/cobertura do plano contratados pelo responsável. Preparar o plugin não contrata serviço.

## Fontes oficiais

- [Autenticação Pluggy](https://docs.pluggy.ai/en/docs/authentication)
- [Connect Widget: autenticação e proteção de credenciais](https://v2.docs.pluggy.ai/en/docs/connect-widget/authentication)
- [Connect Widget: plataformas e callbacks](https://v2.docs.pluggy.ai/en/docs/connect-widget/introduction)
- [Referência de API e sandbox](https://docs.pluggy.ai/en/reference)
- [Webhooks e eventos de dados](https://docs.pluggy.ai/en/docs/developer-tools/webhooks-ref)
- [SDKs server-side oficiais](https://docs.pluggy.ai/en/reference/server-sdks)
- [SDK oficial Node.js/TypeScript](https://github.com/pluggyai/pluggy-node)
- [Exemplo oficial de endpoint de Connect Token](https://github.com/pluggyai/quickstart/tree/master/examples/vercel-node-connect-token)
- [Limites por endpoint](https://docs.pluggy.ai/en/reference/rate-limits)
