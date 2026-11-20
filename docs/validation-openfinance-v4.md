# Validação integrada Open Finance 0.4.0

Data: 20/11/2026. Estado: implementação e infraestrutura publicadas; Firebase Spark configurado; cadastro/confirmação do titular, login real e conexão bancária ainda não concluídos.

## Evidências locais

- `pnpm test`: 132 testes aprovados, zero falhas. SQLite real nas fixtures de propriedade, sessões e códigos; assinaturas RS256 sintéticas no login. Inclui controle de concorrência, PKCE, repetição, expiração, revogação, isolamento, paginação e normalização de moedas.
- `pnpm typecheck`: aprovado. `pnpm build`: Worker compilado, 142,68 KiB antes da compressão, fonte local servida pelo binding ASSETS.
- `pnpm test:runtime`: quatro cenários Workerd/Miniflare aprovados. O quarto exercita o verificador Firebase X.509/RS256, recusa redirecionamento e exige e-mail verificado; certificados são sintéticos e efêmeros, gerados com OpenSSL. D1 real local com migrações 0001/0002/0003; troca concorrente de código emite somente um bearer; revogação bloqueia leitura. Snapshot ausente retorna 400, divergente 409; nenhuma chamada financeira real nos cenários de runtime.
- Android: 72 testes, lint sem ocorrências e APK 0.4.0. [Detalhes, hash e reprodução](validation-pluggy-android.md).
- Revisão cruzada encontrou e corrigiu limites de texto/conexões entre Android e Worker, versão do Item por snapshot e revalidação de autorização após espera pelo provedor. Observação antiga não pode concluir reconexão se a versão persistida é mais recente.

Os dados dos testes são sintéticos. O gateway carrega SDK oficial fixado por versão e SRI, com sandbox desativado. Fontes originais são baixadas pelo helper com licença documentada e não entram no Git. Não há anúncio ou telemetria financeira.

## Evidências remotas

As migrações aditivas 0002 e 0003 foram aplicadas no D1 existente. O Worker foi publicado na origem `https://katto-pluggy-webhooks.katto-pluggy-cloud.workers.dev`; a publicação de código retornou versão `6115ffe9-6d44-48fa-ae47-89997b1b8e7a`. A configuração de segredos posterior preservou credenciais Pluggy e webhook e adicionou o provedor de login e hash da allowlist. Nenhum segredo ou e-mail foi exposto na saída.

Uma requisição real à Pluggy confirmou autenticação 200 e emissão de Connect Token 200. O token não foi mostrado nem persistido e nenhuma conexão bancária foi criada. Isso verifica a credencial do provedor, sem comprovar consentimento, MFA ou acesso a contas.

Após a publicação, antes de configurar o projeto Firebase:

| Verificação | Resultado |
| --- | --- |
| Capabilities público | 200, `ready:false`, sem cache |
| Conexões sem sessão | 401 `AUTH_REQUIRED` |
| Login sem projeto Firebase | 503 `EMAIL_LOGIN_NOT_CONFIGURED` |
| Pareamento administrativo | 404, desabilitado |
| Webhook sem segredo | 401, proteção preservada |

## Pendências e limites

O projeto Firebase Spark `katto-7d03e` foi criado, sem faturamento, com e-mail/senha habilitado, aplicação web Katto Login registrada e origem HTTPS do Katto autorizada. Project ID e API key pública foram provisionados no Worker, mantendo a allowlist privada. Capabilities passou a retornar `ready:true`, e iniciar uma sessão PKCE real retornou 201.

Falta cadastrar/confirmar o titular e validar o login. A aba do console foi entregue ao usuário para criar sua própria senha; a política de uso do navegador exige essa etapa humana. Nenhum bearer de usuário real foi emitido nesta verificação. Os checks Cloudflare e Android do commit 970e150 passaram no GitHub Actions.

Ainda não houve login Firebase real, troca de código em aparelho físico, consentimento bancário, MFA, reconexão real ou sincronização de contas reais. Essas etapas são necessárias antes de declarar a integração pronta para uso. O plano do provedor pode limitar conexões e cadência de atualização. O cache admite até 100 contas no total e 50 mil transações; exceder limites interrompe a atualização e preserva a cópia anterior. Não existe conciliação automática com lançamentos manuais nem câmbio calculado.


## Correção de recarga do login

A página removia a query da tentativa com `history.replaceState`; recarregá-la abria uma URL sem pedido/estado e produzia erro genérico. A query de uma tentativa PKCE válida agora permanece até o encerramento: não contém senha, ID token ou bearer; aprovação ainda exige e-mail verificado e a troca exige o verifier do aparelho. `no-store` e `no-referrer` permanecem ativos. Um teste cobre duas aberturas da mesma URL e a orientação de recuperação no caminho sem parâmetros. O cadastro do usuário no Firebase foi confirmado; login real permanece pendente de confirmação pelo titular.


A correção passou em 133 testes cloud e na checagem TypeScript, foi publicada como Worker `dfe868d0-8c57-4f56-8abe-301a03ff2dc7` e validada remotamente: duas leituras da mesma tentativa retornaram 200, a URL incompleta apresentou a instrução de recuperação com 400 e recarregar a aba manteve o formulário de login. Nenhum fluxo de autorização foi contornado.
