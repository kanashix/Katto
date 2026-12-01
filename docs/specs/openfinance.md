# Open Finance — contrato 0.5.0

Implementação Android Kotlin + serviço TypeScript Cloudflare Workers. O protótipo Next.js em `server/` é histórico e permanece fechado. A existência de código e testes simulados não comprova acesso a um banco real; consulte o relatório de validação antes de ativar.

## Login por e-mail

Firebase Authentication no plano Spark identifica o usuário. O backend exige token RS256 com emissor, audiência, expiração e e-mail confirmado, e compara o SHA-256 do e-mail normalizado com a configuração autorizada. Nenhum endereço pessoal ou senha entra no Git. A interface oferece entrar, confirmar e-mail e redefinir senha; o usuário inicial deve ser criado pelo administrador no Firebase. A API pública Firebase pode permitir cadastro externo: a lista autorizada do Katto continua sendo a fronteira que concede acesso ao app.

1. Android gera verifier e estado aleatórios, salva-os de forma cifrada com Keystore e envia somente o desafio S256.
2. `POST /api/auth/login-sessions` recebe `{codeChallenge,state,deviceName}` e retorna `{id,url,expiresAt}`. A tentativa dura dez minutos.
3. O navegador envia a senha diretamente ao Firebase e apresenta o ID token ao endpoint de aprovação, na mesma origem do Katto.
4. `POST /login/email/approve` valida identidade e devolve `katto://open-finance/login?request=...&state=...&code=...`. O navegador recebe somente um código de uso único, válido por até dois minutos.
5. Android confere pedido, estado e validade antes de `POST /api/auth/login-sessions/exchange {id,code,codeVerifier}`. A troca atômica devolve `{accessToken,deviceId,expiresAt}`. O bearer dura até 90 dias e fica protegido por Keystore; no D1 fica apenas seu hash.

Sem provedor ou allowlist configurados, a rota responde 503. Sessões de navegador não concedem acesso à API bancária. Não existe concessão de login por polling; interceptar o deep link sem o verifier não permite trocar o código. Sair revoga o aparelho e limpa cache e credenciais locais.

## Configuração gratuita

Crie um projeto Firebase Spark sem ativar faturamento. Em Authentication, habilite e-mail/senha. Obtenha o ID do projeto e a API key pública de um app web. Crie o usuário permitido no console e deixe a definição/redefinição de senha e confirmação do e-mail com seu titular. A chave pública não substitui o token autenticado.

No ambiente privado do servidor, configure:

```dotenv
AUTH_PROVIDER=firebase
FIREBASE_PROJECT_ID=seu-projeto
FIREBASE_API_KEY=chave-publica-do-projeto
AUTH_ALLOWED_EMAIL_SHA256=sha256-do-email-normalizado
CLIENT_ID=credencial-privada-pluggy
CLIENT_SECRET=credencial-privada-pluggy
PLUGGY_WEBHOOK_SECRET=segredo-privado-do-webhook
```

Use `cloud/scripts/sync-secrets.mjs` com o arquivo privado de ambiente e o Wrangler autenticado. O helper transmite via stdin e não mostra valores. Não adicione `NEXT_PUBLIC_` a credenciais Pluggy. Restrinja a chave pública Firebase às APIs e origens necessárias após validar o fluxo. O backend também suporta verificação Cloudflare Access, mas essa alternativa não foi configurada.

## API usada pelo Android

Origem fixa: `https://katto-pluggy-webhooks.katto-pluggy-cloud.workers.dev`.

| Operação | Contrato |
| --- | --- |
| `GET /api/open-finance/capabilities` | Informa estado de configuração; sem dados bancários. |
| `POST /api/open-finance/connect-sessions` | Bearer do aparelho; `{}` ou `{connectionId}` para reconexão própria. Retorna ID, URL e expiração. |
| `GET /api/open-finance/connect-sessions/:id` | Estado da própria tentativa. |
| `GET /api/open-finance/connections` | Metadados das conexões próprias. |
| `GET /api/open-finance/connections/:id/accounts` | Contas normalizadas e `snapshotVersion` da versão estável do Item. |
| `GET /api/open-finance/connections/:id/accounts/:accountId/transactions?cursor=...` | Exige `X-Katto-Snapshot` recebido com as contas. Cursor opaco vinculado ao usuário, conta e versão do Item. |
| `DELETE /api/open-finance/connections/:id` | Remove conexão própria no provedor; tombstone impede ressurreição por webhook atrasado. |
| `DELETE /api/devices/current` | Revoga o aparelho e sessões Connect em andamento. |

Rotas internas de navegador bootstrap/complete/cancel aceitam somente a capacidade efêmera da tentativa. O ticket vai no fragmento da URL e é removido do histórico antes de carregar o SDK oficial. `clientUserId` é derivado no servidor como `katto:ownerUUID:sessionUUID`. Nenhum ID arbitrário recebido do Android pode escolher um usuário ou Item externo.

O backend reconsulta o Item na Pluggy antes de confirmar vínculo. Webhooks são sinais para reconsulta, nunca fonte de identidade. Um Item só pode originar vínculo por sessão ativa; conexões removidas não são reativadas. O Connect usa sandbox desativado e callback OAuth fixo. A API key Pluggy permanece no servidor, com cache e renovação agrupada; somente o Connect Token limitado chega ao widget.

## Dados e sincronização

A API usa `/v2/transactions`, preserva moeda, direção DEBIT/CREDIT e valores inteiros em centavos. Não converte câmbio: uma compra em USD pode pertencer a cartão em BRL. Saldo pode ser negativo. Paginação externa é validada e convertida em cursor interno com expiração; não se aceita URL arbitrária do cliente.

Contas e transações ficam em cache separado dos lançamentos manuais e são projetadas no mesmo extrato. Identificadores conta+transação permitem refletir alterações e remoções sem repetir lançamentos. Categoria, categoryId e operationType opcionais são normalizados no servidor; classificação usa a taxonomia oficial e regras locais, com marcação de revisão quando faltam dados confiáveis. A sincronização só troca a cópia após terminar as páginas e confirmar que o Item não mudou; atualização em andamento, mudança de versão ou falha mantém a cópia anterior. Não se soma saldo bancário a receitas importadas: isso duplicaria caixa. Pagamento de cartão, transferência própria identificada, principal de investimentos/empréstimos e créditos de cartão são neutros no consumo. Estornos ficam separados da compra original até conciliação apropriada. Categorias de entradas e saídas são validadas por direção, e correções persistem em tabela local; regras opcionais usam descrição exata normalizada, direção e tipo de conta. Vínculos manuais explícitos são 1:1, reversíveis e deixam ambos os registros visíveis sem dobrar gráficos. Exclusões externas aparecem na substituição integral de um snapshot bem-sucedido. Cache, credenciais, regras e correções bancárias não entram no backup manual.

O plano Meu Pluggy pode impor limites de conexões e atualização diária. O app consulta os dados disponíveis e não promete atualização forçada. Cobertura da instituição, MFA, consentimento e disponibilidade continuam sujeitos ao provedor.

## Operação e verificação

D1 guarda hashes de sessões, propriedade e metadados mínimos; dados financeiros consultados são entregues ao app. Migrações 0002 e 0003 são aditivas; não editar 0001 aplicada. O cron elimina capacidades expiradas em lotes limitados. Webhook existente permanece autenticado por cabeçalho secreto, com ACK após inbox durável e trabalho assíncrono em Queue. A preparação pública não habilita o endpoint administrativo de pareamento (`DEVICE_PAIRING_ENABLED` fica ausente).

Aceite exige testes de isolamento, repetição, expiração, revogação, PKCE, paginação, concorrência e snapshot parcial; build/lint Android e Worker; e teste real de login, retorno ao aparelho e consentimento bancário pelo titular. Fluxos ainda não executados devem constar como pendentes, sem dados fictícios apresentados como reais.

Fontes: [Pluggy Connect](https://docs.pluggy.ai/docs/pluggy-connect), [webhooks](https://docs.pluggy.ai/docs/webhooks), [Meu Pluggy pessoal](https://docs.pluggy.ai/en/docs/guides/meu-pluggy-personal-use), [Firebase: verificar tokens](https://firebase.google.com/docs/auth/admin/verify-id-tokens), [planos Firebase](https://firebase.google.com/pricing), [limites Authentication](https://firebase.google.com/docs/auth/limits).


## Atualização do extrato no Android

Leitura ao retomar o app com intervalo mínimo de cinco minutos, botão Atualizar bancos e WorkManager horário sob rede/bateria. O usuário pode desligar a atualização automática. Um mutex serializa sync/desconexão; geração de identidade impede retorno antigo de repor cache removido ou de outro usuário. Views observam revisões do cache e projetam fora da UI thread. Saldo bancário reportado é exibido separado do caixa manual; transações bancárias não são somadas novamente a esse saldo. Despesas confirmadas BRL entram nos gráficos, exceto cópias reconciliadas; pendentes e outras moedas permanecem visíveis no extrato.


## Parcelas e conciliação

O Worker repassa número, total, data da compra e mês previsto da fatura quando enviados pela Pluggy. O cache local aceita snapshots antigos sem esses campos. O mês da última parcela é estimado somando as parcelas restantes ao mês de cobrança conhecido. Nenhuma parcela futura é criada pelo Katto a partir desses dados.

O app classifica salários quando há categoria específica, código de folha ou descrição explícita em uma entrada compatível. Recebimentos confirmados do mês aparecem em Recorrências, sem gerar uma previsão mensal. Etiquetas de serviços e moradia podem ser cadastradas numa recorrência ou inferidas pelo nome.

O cruzamento exige mesmo tipo e valor em reais, janela de até três dias e descrição compatível ou etiqueta de uma recorrência. Parcelas manuais exigem data original, número e total coincidentes. Uma correspondência ambígua permanece para revisão. O Extrato geral mostra uma linha por par conciliado, com os registros manuais ainda acessíveis pelo filtro Manuais. A opção Manter separados grava a decisão no cache local de classificações.
