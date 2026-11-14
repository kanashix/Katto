# Validação do adaptador Cloudflare

Data: 13/11/2026, horário de Fortaleza. Escopo: hospedagem gratuita do webhook, sem alteração no Android ou no login pendente.

## Local

- 62 testes aprovados: 15 do D1, 27 de provider/processor e 20 do receiver.
- TypeScript aprovado. Bundle Workers preparado por `wrangler deploy --dry-run`; sem credenciais incorporadas, aproximadamente 25 KiB antes de gzip.
- Smoke real no workerd/Miniflare: 401 sem segredo, 400 para corpo inválido autenticado, 202 após gravar D1, 200 para duplicata, 200 para evento ignorado e 404 para caminho desconhecido.
- Um único evento sintético durável, recuperável pelo Cron; zero campos financeiros persistidos e zero chamadas externas. Runtime temporário encerrado após o teste.
- Migração local aplicada com sucesso. Revisão independente sem bloqueadores de código; concorrência definida em um.

## Nuvem

Conta Cloudflare autorizada pelo usuário; banco D1 e fila criados no plano gratuito. Migração remota aplicada. A primeira publicação foi recusada pelo provedor porque o e-mail da conta ainda não foi confirmado (`10034`). Nenhum endpoint público foi anunciado como funcional e nenhum webhook Pluggy foi cadastrado nesta etapa.

A próxima etapa é confirmar o e-mail, concluir o deploy, configurar os secrets e testar HTTPS/autenticação/persistência antes de registrar a URL. Recursos, endereço e conclusão de CI serão registrados aqui após a verificação.

## Limites

Não houve criação de conexão bancária nem importação financeira. O registro por API da Pluggy deve preservar outros webhooks e enviar o cabeçalho secreto. O teste sintético não substitui a confirmação de entrega do fornecedor. Limites de CPU, requisições, D1, fila e retenção são os descritos no [README cloud](../cloud/README.md).
