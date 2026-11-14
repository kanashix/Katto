# Validação do adaptador Cloudflare

Data: 13/11/2026, horário de Fortaleza. Escopo: hospedagem gratuita do webhook e posterior troca da aplicação Pluggy, sem alteração no Android ou no login pendente.

## Local

- 62 testes aprovados: 15 do D1, 27 de provider/processor e 20 do receiver.
- TypeScript aprovado. Bundle Workers preparado por `wrangler deploy --dry-run`; sem credenciais incorporadas, aproximadamente 25 KiB antes de gzip.
- Dois smokes reais no workerd/Miniflare: o receiver verifica 401/400/202/duplicata 200/ignorado 200/caminho 404; o provider verifica auth simulada, Item 404 e recusa de 302 sem seguir Location.
- Um único evento sintético durável, recuperável pelo Cron; zero campos financeiros persistidos e zero chamadas externas. Runtime temporário encerrado após o teste.
- Migração local aplicada com sucesso. Revisão independente sem bloqueadores de código; concorrência definida em um.

## Nuvem — implantação inicial, anterior à troca de aplicação

Conta Cloudflare autorizada e e-mail confirmado pelo usuário; banco D1, fila, migração remota, secrets e Worker publicados no plano gratuito, sem compra de domínio ou ativação de plano pago por esta configuração.

Receptor: `https://katto-pluggy-webhooks.katto-pluggy-cloud.workers.dev/api/webhooks/pluggy`. Confirmados HTTPS, 404 na raiz, 405 para GET do callback, 401 sem segredo, 400 para corpo inválido autenticado e 200 para evento autenticado não implementado. Não houve desafio da borda com o User-Agent usado.

O cadastro Pluggy `99e53ce9-c4fd-4ed3-bc20-8d17660db50a`, evento `all`, foi criado e reconsultado pela API. URL e segredo do header foram conferidos sem imprimir seu valor; registros de outros destinos foram preservados. Apenas os três eventos de Item implementados são processados.

Teste sintético de Item inexistente retornou 202 após persistir e 200 na duplicação. Após corrigir uma incompatibilidade do Fetch, o ACK final levou **451 ms**, e o consumidor autenticou no provider e marcou a ausência do Item como `provider_not_found`, em uma tentativa. Isso verifica transporte/armazenamento/consumo e não comprova conexão bancária real. Os dois registros sintéticos dessa validação foram removidos; nenhuma observação financeira foi produzida.

### Regressão encontrada

O Fetch nativo Workers não implementa `redirect: 'error'`. A primeira execução enfileirou corretamente, mas falhou antes de consultar a API. O teste específico no workerd reproduziu esse TypeError. A correção usa `manual` e rejeita 3xx, sem encaminhar credenciais a outro destino. O smoke nativo passou com duas chamadas simuladas e também comprovou que Location não é seguido. A verificação em produção confirmou o tratamento 404 esperado. [Documentação oficial](https://developers.cloudflare.com/workers/runtime-apis/request/#parameters).

### CI e metadados

O [CI Cloudflare inicial](https://github.com/kanashix/Katto/actions/runs/43541165148) e o [CI Android](https://github.com/kanashix/Katto/actions/runs/43541165119) passaram para `344c2d2`. O [CI da correção](https://github.com/kanashix/Katto/actions/runs/43542971773) e o [Android da correção](https://github.com/kanashix/Katto/actions/runs/43542971679) também passaram para `e4d7147`, incluindo os 62 testes cloud, tipagem, build e ambos os smokes nativos. Os [metadados da publicação](../cloud/deployment.json) registram o endereço e a versão em produção.

## Troca da aplicação Pluggy — 13/11/2026

As novas credenciais autenticaram com HTTP 200. O ambiente privado local foi atualizado com permissão `600`, preservando o segredo do webhook e o caminho do banco; os secrets Cloudflare foram sincronizados e o Next.js local foi reiniciado. O Worker passou a usar a versão `692be7a9-f518-48a8-af21-d07ae1e07cac`, ativa em 100% do tráfego. Nenhum valor de credencial foi incluído nos metadados públicos.

Os callbacks da aplicação nova foram reconsultados: ambos ativos, com a URL pública acima e o cabeçalho secreto conferidos sem expor seu valor. Os registros anteriores `99e53ce9-c4fd-4ed3-bc20-8d17660db50a` e `175c181d-684c-4294-907f-ec8edf387064` foram desativados por `PATCH enabled:false` e tiveram `disabledAt` confirmado por GET; nenhum callback foi excluído.

| Aplicação | Evento | ID do webhook | Estado confirmado |
| --- | --- | --- | --- |
| Nova | `all` | `8e5f8973-81f2-47af-bf9b-0ee5da9b6360` | Ativo |
| Nova | `item/created` | `6f2cc2cc-b67a-4059-8147-d126aed67502` | Ativo |

| Verificação após a troca | Resultado |
| --- | --- |
| Nuvem: evento sintético não implementado, autenticado para a aplicação nova | 200, ignorado, em 213 ms |
| Nuvem: evento autenticado da aplicação anterior | 403 |
| Nuvem: requisição sem segredo | 401 |
| Local: evento sintético não implementado, autenticado para a aplicação nova | 200, ignorado |
| Local: evento autenticado da aplicação anterior | 403 |
| Connect Token local sem login integrado | 401 |

Os bancos e seus registros foram preservados, com isolamento por aplicação. O teste de 213 ms confirma a resposta de um evento ignorado, sem enfileirar ou processar Item. O ACK de 451 ms e o consumo sintético descritos anteriormente pertencem à implantação anterior à troca. A migração não criou conexão bancária nem comprovou processamento de Item real ou entrega de notificação pela Pluggy.

## Limites

Não houve criação de conexão bancária nem importação financeira. O registro por API da Pluggy deve preservar outros webhooks e enviar o cabeçalho secreto. O teste sintético não substitui a confirmação de entrega do fornecedor. Limites de CPU, requisições, D1, fila e retenção são os descritos no [README cloud](../cloud/README.md).
