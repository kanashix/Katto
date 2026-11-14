# ADR 0006 — endpoint HTTPS gratuito com D1 e Queues

- Estado: publicado e cadastrado na Pluggy; validação sintética em produção concluída.
- Data: 13/11/2026, horário de Fortaleza.
- Motivação: o usuário solicitou domínio/hospedagem gratuitos para o webhook público.

## Decisão

Usar Cloudflare Workers Free com subdomínio `workers.dev`, banco D1 e Queues. O subdomínio evita comprar domínio e oferece endereço estável sem depender deste computador ligado. A versão SQLite/Node local permanece disponível, mas não pode ser simplesmente copiada para disco efêmero do Worker.

O adaptador mantém o contrato autenticado e a gravação antes do ACK. D1 é a fonte durável; a fila acorda o consumidor e um Cron recupera trabalho pendente a cada cinco minutos. Isso cobre falha no envio à fila, expiração e esgotamento das retentativas de transporte. Leases e efeitos condicionais em batches D1 mantêm exclusão por Item e atomicidade, sem usar `BEGIN` manual no D1.

Usar Fetch nativo para autenticação e consulta do Item, evitando dependências HTTP Node no runtime. As credenciais ficam em secrets do provedor; não são incluídas na configuração rastreada. Este serviço não fornece associação de usuário, login, importação financeira ou painel público.

## Escopo e custo

Limites gratuitos são cotas, não SLA ou capacidade infinita. A fila consome operações por entrega/repetição; D1 retém o histórico e exige controle de volume. Concorrência e lote são um para reduzir picos de autenticação e custo. Não contratar plano pago nem comprar domínio sem instrução explícita.

Render/Koyeb gratuitos não preservam diretamente o processo contínuo e o SQLite persistente atuais. A escolha Cloudflare evita depender do notebook como servidor, mediante adaptação específica e limites operacionais documentados. [Setup e fontes oficiais](../../cloud/README.md).

## Verificação

Testes exercitam receiver, transações/leases D1, API REST, cache, deadlines e normalização. O smoke em workerd valida D1 de runtime com rede externa bloqueada. Publicação exige conta autorizada, e-mail confirmado, migrações remotas, secrets e testes HTTPS antes do cadastro da Pluggy. Uma resposta sintética não deve ser anunciada como entrega real do fornecedor. [Evidência](../validation-cloud-webhook.md).

Na validação publicada, o modo Fetch `redirect: 'error'` falhou antes da consulta no runtime Workers, embora passasse no teste Node. Adotar `manual` com recusa explícita de todo 3xx mantém credenciais na origem fixa sem usar esse modo incompatível. O segundo smoke nativo cobre essa regressão, auth/Item simulados e ausência de seguimento de redirect. [Contrato Workers Request](https://developers.cloudflare.com/workers/runtime-apis/request/#parameters).
