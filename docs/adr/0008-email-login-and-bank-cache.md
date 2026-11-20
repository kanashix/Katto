# ADR 0008 — Login por e-mail e cache bancário separado

Data: 20/11/2026. Estado: Firebase configurado; implementação em validação, login real e consentimento pendentes.

## Intenção

Permitir conexão Pluggy real no Android sem distribuir a credencial do fornecedor, sem copiar códigos manualmente e sem alterar a contabilidade local existente. O usuário escolheu login por e-mail. A origem HTTPS e o webhook existentes podem ser reutilizados.

## Decisão

Manter Kotlin/Compose no Android e usar o Worker TypeScript existente como backend. Emitir Connect Tokens via REST oficial no servidor; um gateway HTTPS abre o widget oficial, fixado por versão e integridade. Não incorporar uma biblioteca React em telas nativas. Node.js/TypeScript segue adequado ao protótipo Next.js; o Worker usa Fetch nativo e contratos tipados sem depender do runtime Node para atender requisições.

Usar Firebase Authentication Spark para e-mail/senha com e-mail verificado. Não ativar faturamento. Cloudflare Access seria outra alternativa, mas não estava habilitado na conta e seu onboarding gratuito exige cadastro de pagamento. O backend concede acesso apenas ao hash do e-mail autorizado. A tela não oferece cadastro; a configuração administrativa e confirmação pertencem ao titular.

O navegador recebe código único com PKCE, e o bearer duradouro é emitido somente ao Android que comprova o verifier. O deep link pode ser interceptado por outro app; o verifier e o estado vinculam o código ao pedido original. Sessão, revogação, limite de tentativas e propriedade de Item são verificados no servidor; a interface não é uma fronteira de autorização. Credenciais locais usam Keystore e o D1 guarda apenas seus hashes.

Separar a projeção bancária dos lançamentos manuais. Somar saldo bancário atual a transações importadas duplicaria caixa; classificar automaticamente transferências e pagamento de fatura também duplicaria consumo. A versão atual exibe cache bancário separado, preservando moeda e sinal, e troca o snapshot apenas depois de completar as páginas e confirmar a versão do Item. Consolidação e conciliação são futuras decisões explícitas.

## Consequências e limites

Login depende de projeto Firebase habilitado e usuário confirmado; sem isso, responde 503. A senha é enviada diretamente ao Google, nunca ao Worker. A API pública Firebase não impede por si só outros cadastros; somente a allowlist autoriza o Katto. Planos gratuitos têm cotas e podem mudar; não há garantia de disponibilidade irrestrita.

Webhooks autenticados e filas existentes permanecem ativos. A autorização real do banco exige interação do titular. Testes locais usam provider simulado; não validam MFA, consentimento, disponibilidade de instituição ou retorno em aparelho físico. Essas evidências devem ser relatadas separadamente.
