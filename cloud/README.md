# Katto — webhook em hospedagem gratuita

A desconexão persistente da versão 0.12.0 reutiliza o cron existente e dispensa migração de schema. Consulte o [contrato e a validação](../docs/validation-v12.md) antes de publicar o Worker atualizado.


Para oferecer **Entrar com Google**, ative o provedor Google em Authentication no projeto Firebase já usado pelo Katto e inclua o host do Worker em **Authentication → Configurações → Domínios autorizados**. Depois configure `FIREBASE_GOOGLE_LOGIN=true` no Worker. O navegador continua usando a sessão do aparelho e o servidor verifica o token Firebase e o mesmo e-mail autorizado. A identificação das conexões existentes continua baseada no proprietário já associado ao e-mail. A opção com senha permanece disponível na página de login.

## Integração Android 0.4.0

Este Worker também atende login por e-mail, sessões Connect, propriedade de conexões e consultas de contas/transações. O [contrato atual](../docs/specs/openfinance.md) descreve rotas, configuração Firebase e cache separado no Android. A entrada exige `AUTH_PROVIDER=firebase`, `FIREBASE_PROJECT_ID`, `FIREBASE_API_KEY` e `AUTH_ALLOWED_EMAIL_SHA256`; sem configuração completa, fica fechada. Use o Firebase Spark sem faturamento e confirme o usuário permitido. Nunca registre o endereço pessoal em Git.

Prepare a fonte com `python3 ../preview/assets/fonts/fetch-fonts.py --cloud`. A fonte original é ignorada pelo Git e servida pelo binding ASSETS. Após validar o código, aplique as migrações aditivas 0002 e 0003 via Wrangler antes de publicar; preserve os segredos e cadastros de webhook existentes. `scripts/sync-secrets.mjs` envia também os campos opcionais de autenticação definidos no ambiente, sem imprimir valores. O pareamento administrativo fica desabilitado em produção.

`pnpm test:runtime` inclui D1 real local com saídas financeiras simuladas. `pnpm test`, `pnpm typecheck` e `pnpm build` verificam as demais camadas. Um teste de runtime não comprova login Firebase ou conexão bancária real. As seções históricas abaixo descrevem o receptor publicado anteriormente; a publicação da versão integrada precisa de evidência própria.


Receptor público para Cloudflare Workers Free, com banco D1 e Cloudflare Queues. Um subdomínio `workers.dev` fornece HTTPS sem comprar domínio. Este serviço hospeda somente o webhook e seu processamento; não publica o Android, a interface Next.js ou o login ainda pendente.

O projeto mantém a versão local em [server/](../server/README.md). Workers não possui o disco persistente e o processo Node contínuo exigidos por aquela versão, portanto o adaptador em nuvem usa serviços nativos.

## Fluxo e proteção

1. `POST /api/webhooks/pluggy` verifica `X-Pluggy-Webhook-Secret`, aplicação, envelope e tamanho.
2. O evento é gravado no D1 antes de retornar 202. Duplicatas persistidas retornam 200; conflitos não sobrescrevem dados.
3. Uma mensagem acorda o consumidor. Se o envio falhar ou a mensagem expirar, um Cron de cinco minutos encontra os eventos pendentes no D1 e recria o aviso.
4. O consumidor reconsulta o Item pela API oficial, registra apenas metadados de ciclo de vida e conclui o job em transação. Não há importação financeira ou vínculo de usuário.

São processados `item/created`, `item/updated` e `item/error`. Outros eventos autenticados da mesma aplicação são confirmados como ignorados. Apenas o caminho exato do webhook aceita POST; consultas e outras rotas não expõem dados, painel ou segredos.

O corpo tem limite de 64 KiB e prazo de 1,5 segundo; o commit tem orçamento de dois segundos. A meta do ACK é inferior a cinco segundos, a verificar também na publicação. Timeout do commit pode terminar antes da operação do D1; se ela concluir depois, deduplicação e Cron preservam o sinal. Nenhuma consulta à Pluggy ocorre dentro do ACK.

Leases de dois minutos, exclusão mútua por Item e commits condicionados impedem a escrita de um consumidor antigo. São no máximo cinco tentativas, com esperas de 5/10/20/40 segundos. A concorrência é um e o lote é uma mensagem. Versões antigas não rebaixam a observação atual. Um Item com erro de negócio pode ser processado com sucesso; isso não é falha da fila.

## Cotas gratuitas

Verificação das fontes: 13/11/2026. Não há contratação automática de plano pago.

| Serviço | Limite gratuito consultado |
| --- | --- |
| Workers | 100 mil requisições/dia; 10 ms de CPU por execução. |
| D1 | 5 milhões de linhas lidas/dia, 100 mil gravadas/dia; 500 MB por banco e 5 GB totais. |
| Queues | 10 mil operações/dia; retenção de 24 horas. Entrega e repetição consomem operações adicionais. |

O endereço é estável enquanto o recurso e a conta existirem, mas não é domínio próprio nem promessa de gratuidade ilimitada. O D1 é a fonte durável além da retenção da fila. Eventos concluídos e observações são retidos; monitorar o consumo e definir retenção antes de alto volume. Exceder cotas pode suspender processamento até a renovação; não habilitar cobrança sem decisão explícita do usuário.

Fontes: [Workers](https://developers.cloudflare.com/workers/platform/limits/), [D1](https://developers.cloudflare.com/d1/platform/pricing/), [limites D1](https://developers.cloudflare.com/d1/platform/limits/), [Queues](https://developers.cloudflare.com/queues/platform/pricing/).

## Instalar e verificar

Requisitos: Node 24.22.1 ou posterior e pnpm 11.25.0.

```bash
cd cloud
pnpm install --frozen-lockfile --ignore-scripts
pnpm test
pnpm typecheck
pnpm build
pnpm test:runtime
```

Os testes não precisam de conta Cloudflare ou credenciais Pluggy. Os testes de runtime usam workerd/Miniflare com D1 real local e saídas externas bloqueadas. Um segundo cenário exercita o Fetch nativo do provider, incluindo auth simulada, 404 e recusa de redirect. As migrações são schema-only em `migrations/`; não editar uma migração já aplicada.

## Publicar na sua conta

Crie uma conta gratuita Cloudflare, **confirme o e-mail** e autorize o Wrangler. A verificação do e-mail é exigida para publicar Workers.

```bash
pnpm exec wrangler login
```

Use os recursos já declarados no `wrangler.jsonc` desta implantação. Para uma conta nova, crie um banco e uma fila próprios, substitua o identificador D1 pelo retornado pelo provedor e não reutilize IDs de outra conta:

```bash
pnpm exec wrangler d1 create katto-pluggy-inbox
pnpm exec wrangler queues create katto-pluggy-events --message-retention-period-secs 86400
pnpm exec wrangler d1 migrations apply katto-pluggy-inbox --remote
pnpm deploy
```

O primeiro deploy sem segredos permanece fechado em 503. Configure `CLIENT_ID`, `CLIENT_SECRET` e `PLUGGY_WEBHOOK_SECRET` como **secrets do Worker**, nunca como `vars` do código ou argumentos do shell. O segredo anterior é opcional durante rotação. O helper abaixo lê o ambiente privado existente e envia os valores ao Wrangler por stdin, sem imprimi-los:

```bash
node --env-file=../server/.env.local scripts/sync-secrets.mjs
pnpm deploy
```

Não coloque `.env.local`, `.dev.vars`, OAuth, API keys ou respostas de autenticação no Git. O SDK REST deste Worker usa somente a origem oficial, recusa redirects, limita respostas a 256 KiB e aplica timeout real de dez segundos por chamada. A API key fica apenas em memória por até 110 minutos; 401 invalida esse cache. Nenhum payload ou erro bruto é logado.

## Cadastrar na Pluggy

Depois de testar a URL real retornada pelo deploy, registre-a pelo recurso **`POST /webhooks`**, incluindo `X-Pluggy-Webhook-Secret` nos headers. O campo `webhookUrl` isolado de um Item/Connect Token não envia esses cabeçalhos; apenas preencher aquele campo não autentica este receptor.

Um registro `all` pode apontar para este serviço; somente os três eventos implementados serão enfileirados. Preserve registros anteriores de outras aplicações/destinos e confira o cadastro por GET sem imprimir headers sensíveis. O subdomínio `workers.dev` tem verificações da borda: validar acesso de cliente automatizado e uma entrega da Pluggy antes de depender do fluxo. [Pluggy](https://docs.pluggy.ai/en/docs/developer-tools/webhooks-ref), [workers.dev](https://developers.cloudflare.com/workers/configuration/routing/workers-dev/).

## Estado desta entrega

Publicado e cadastrado na nova aplicação Pluggy com registros ativos `all` e `item/created`, ambos com cabeçalho secreto. A migração de 13/11/2026 preservou o segredo do webhook e os bancos; os dois callbacks gerenciados anteriores foram desativados, sem exclusão. Endereço do receptor:

```text
https://katto-pluggy-webhooks.katto-pluggy-cloud.workers.dev/api/webhooks/pluggy
```

A URL recebe POST; abrir no navegador usa GET e retorna 405, como esperado. Não é uma página de configuração pública. Os três eventos de Item são processados; os demais são ignorados após autenticação. Após a troca, a autenticação das novas credenciais retornou 200; um evento sintético não implementado foi ignorado com 200 em 213 ms, a aplicação anterior foi rejeitada com 403 e uma requisição sem segredo retornou 401. O serviço local também aceitou o evento ignorado e rejeitou a aplicação anterior; Connect Token continua em 401 sem login.

Na implantação inicial, antes da migração, o teste HTTPS retornou 202 após commit em 451 ms e 200 para duplicata. Queue e autenticação do provider foram então verificados com um Item sintético inexistente; os registros de teste foram removidos. Esses resultados históricos não validam o processamento de Item com as credenciais novas. Não houve conexão bancária real. [Relatório](../docs/validation-cloud-webhook.md) e [metadados sem segredos](deployment.json).
