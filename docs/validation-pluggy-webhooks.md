# Validação dos webhooks Pluggy

Data: 13/11/2026, horário de Fortaleza. Escopo: receptor Next.js, inbox SQLite e worker separado. Sem mudança no Android ou na interface existente.

## Resultado local

- **74 testes aprovados**, zero falhas: 27 anteriores, 16 de configuração/receptor, 13 de worker, 15 de inbox e 3 de integração.
- Verificação TypeScript aprovada. Build Next.js de produção aprovado e rota `/api/webhooks/pluggy` registrada como dinâmica, com runtime Node.
- Configuração, secret header, rotação, aplicação, envelope e duplicatas conflitantes verificados com entradas sintéticas.
- Inbox preservada após fechar/reabrir, confirmação somente depois do commit, efeitos atômicos, rollback, isolamento entre aplicações e concorrência de conexões SQLite verificados.
- Leases expirados, escrita tardia bloqueada, retry/backoff, eventos mortos, recuperação administrativa e ordenação das observações verificados.
- Worker reconsulta o Item e retém apenas status/metadados permitidos; mensagens de erro, `clientUserId`, objetos financeiros e credenciais não entram na projeção.
- Timeout e resposta tardia do SDK, 404 terminal, erro de negócio e falha de armazenamento tratados separadamente.
- Bundles estáticos sem referências a `CLIENT_ID`, `CLIENT_SECRET`, `PLUGGY_WEBHOOK_SECRET`, `pluggy-sdk` de servidor ou `node:sqlite`.
- HTTP no servidor Next de produção local: POST não configurado retornou **503**, sem cache, com mensagem genérica; nenhum banco foi aberto por essa requisição.

## Tempos observados

| Cenário | Resposta | Tempo local |
| --- | --- | --- |
| Handler com SQLite temporário, gravação durável antes de qualquer worker | 202 | 18,13 ms |
| SQLite bloqueado por outra conexão | 503 | 251,79 ms |
| Corpo de requisição travado, usando deadline padrão de produção | 408 | 2.001,24 ms |
| HTTP Next real, configuração ausente | 503 | 33,17 ms |

São medições de uma execução local, sem representar percentis de produção. Os testes exigem menos de 5.000 ms nos cenários de integração. O ACK positivo foi medido no mesmo handler usado pela rota, com configuração e eventos fictícios; não houve entrega pública da Pluggy. O timeout de lock não limita uma parada do disco ou atraso da fila de execução do Node. A meta precisa de verificação de carga no host de implantação.

## Reprodução

```bash
cd server
pnpm install --frozen-lockfile --ignore-scripts
pnpm test
pnpm typecheck
pnpm build
```

Os testes usam bancos em diretórios temporários ou em memória, relógios e SDK injetados. Não leem arquivos de credenciais nem alteram variáveis reais de acesso. A integração fecha e reabre o banco, confirma duplicata sem repetir o worker e mede respostas. Nenhuma chamada autenticada, registro de webhook ou consentimento bancário real foi realizado.

## Revisão e limites

Revisão independente sem bloqueadores no código inspecionado. O servidor e o worker precisam do mesmo SQLite em volume local persistente, execução supervisionada e monitoramento de eventos mortos/espaço. Armazenamento efêmero ou múltiplas máquinas com arquivos separados não são suportados.

O timeout de processamento descarta resultados tardios e protege a projeção pelo lease; ele não cancela a operação interna do SDK. Configuração ausente mantém o receptor em 503. Login ainda fechado em 401 para Connect Tokens, vínculo de usuário e importação Android continuam pendentes. Webhook usa autenticação própria de máquina e não cria esse vínculo.

Consulte [configuração/registro/operação](../server/WEBHOOKS.md) e [ADR 0005](adr/0005-durable-pluggy-webhooks.md). A configuração deve ser feita pelo usuário, sem publicar segredos.

## GitHub Actions

O [workflow do servidor](https://github.com/kanashix/Katto/actions/runs/43534958412) passou para o commit [`848963e`](https://github.com/kanashix/Katto/commit/848963e24f0b8d833cdcba886ba9d338720dbc8a), incluindo os 74 testes, tipagem, build, verificações do frontend e upload do artefato de navegador.
