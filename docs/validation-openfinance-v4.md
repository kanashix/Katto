# Validação integrada Open Finance 0.4.0

Data: 20/11/2026. Estado: implementação e infraestrutura publicadas; login real e conexão bancária ainda não concluídos.

## Evidências locais

- `pnpm test`: 132 testes aprovados, zero falhas. SQLite real nas fixtures de propriedade, sessões e códigos; assinaturas RS256 sintéticas no login. Inclui controle de concorrência, PKCE, repetição, expiração, revogação, isolamento, paginação e normalização de moedas.
- `pnpm typecheck`: aprovado. `pnpm build`: Worker compilado, 142,68 KiB antes da compressão, fonte local servida pelo binding ASSETS.
- `pnpm test:runtime`: três cenários Workerd/Miniflare aprovados. D1 real local com migrações 0001/0002/0003; troca concorrente de código emite somente um bearer; revogação bloqueia leitura. Snapshot ausente retorna 400, divergente 409; nenhuma chamada financeira real nos cenários de runtime.
- Android: 72 testes, lint sem ocorrências e APK 0.4.0. [Detalhes, hash e reprodução](validation-pluggy-android.md).
- Revisão cruzada encontrou e corrigiu limites de texto/conexões entre Android e Worker, versão do Item por snapshot e revalidação de autorização após espera pelo provedor. Observação antiga não pode concluir reconexão se a versão persistida é mais recente.

Os dados dos testes são sintéticos. O gateway carrega SDK oficial fixado por versão e SRI, com sandbox desativado. Fontes originais são baixadas pelo helper com licença documentada e não entram no Git. Não há anúncio ou telemetria financeira.

## Evidências remotas

As migrações aditivas 0002 e 0003 foram aplicadas no D1 existente. O Worker foi publicado na origem `https://katto-pluggy-webhooks.katto-pluggy-cloud.workers.dev`; a publicação de código retornou versão `6115ffe9-6d44-48fa-ae47-89997b1b8e7a`. A configuração de segredos posterior preservou credenciais Pluggy e webhook e adicionou o provedor de login e hash da allowlist. Nenhum segredo ou e-mail foi exposto na saída.

Uma requisição real à Pluggy confirmou autenticação 200 e emissão de Connect Token 200. O token não foi mostrado nem persistido e nenhuma conexão bancária foi criada. Isso verifica a credencial do provedor, sem comprovar consentimento, MFA ou acesso a contas.

Após a publicação:

| Verificação | Resultado |
| --- | --- |
| Capabilities público | 200, `ready:false`, sem cache |
| Conexões sem sessão | 401 `AUTH_REQUIRED` |
| Login sem projeto Firebase | 503 `EMAIL_LOGIN_NOT_CONFIGURED` |
| Pareamento administrativo | 404, desabilitado |
| Webhook sem segredo | 401, proteção preservada |

## Pendências e limites

Falta criar/selecionar projeto Firebase Spark, habilitar e-mail/senha, configurar project ID e API key pública e cadastrar/confirmar o titular autorizado. A aba do console está na autenticação Google; senha e autenticação pertencem ao usuário. O backend permanece fechado até configuração completa.

Ainda não houve login Firebase real, troca de código em aparelho físico, consentimento bancário, MFA, reconexão real ou sincronização de contas reais. Essas etapas são necessárias antes de declarar a integração pronta para uso. O plano do provedor pode limitar conexões e cadência de atualização. O cache admite até 100 contas no total e 50 mil transações; exceder limites interrompe a atualização e preserva a cópia anterior. Não existe conciliação automática com lançamentos manuais nem câmbio calculado.
