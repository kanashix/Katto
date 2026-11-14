# ADR 0004 — widget React no serviço web

- Estado: implementado; login e associação de Item pendentes.
- Data: 13/11/2026.
- Escopo: frontend web solicitado para o backend do [ADR 0003](0003-connect-token-backend.md).

## Decisão

Adicionar `react-pluggy-connect` 2.12.0 a `/open-finance` no serviço Next.js existente, sem alterar a aplicação Android nativa ou o preview offline. Usar a rota protegida `POST /api/connect-token`, em vez do GET implícito do exemplo fornecido. O widget recebe somente `accessToken`; credenciais e API Key continuam no servidor.

Iniciar a tentativa por botão e importar o pacote no navegador somente depois de um token autorizado. O pacote acessa `window` ao ser importado; carregamento no evento evita execução durante SSR e permite tratar falha de chunk. Falha de autenticação não deve sequer carregar o widget. Uma nova tentativa remonta o componente, porque seus callbacks são capturados na montagem.

Manter o token apenas no estado transitório da tentativa, cancelar fetch ao sair e ignorar resultados antigos. Callbacks de fechamento não substituem sucesso ou erro terminal. Tratar erros com mensagens locais, sem logar o objeto do fornecedor. Isto não promete apagar cópias que o SDK mantém na memória do navegador.

## Consequências e limites

O controle `includeSandbox` começa em `true`, conforme o pedido, e deve ser desativado antes de produção. Inclui conectores de teste junto à lista normal; não garante seleção exclusivamente fictícia.

O componente oferece `onConnected(itemId)` para futura associação. A página não fornece callback de persistência nem cria endpoint sem autenticação para receber IDs. Antes dessa etapa, verificar posse do Item no servidor e tornar a associação idempotente. Sucesso do widget não comprova importação ou sincronização concluída.

O adaptador de autenticação atual continua retornando `null`, por decisão anterior do usuário. O frontend trata o 401 e permanece incapaz de obter tokens reais até integrar login. Configurar credenciais sozinho não altera isso.

## Validação

Testes do cliente usam fetch injetado; navegador usa respostas sintéticas e bloqueia destinos externos. Build de produção valida SSR sem executar import do SDK no servidor. Consentimento bancário real e persistência continuam fora da validação desta entrega. [Evidência](../validation-connect-widget.md).

Fontes: [widget oficial](https://docs.pluggy.ai/en/docs/connect-widget/introduction), [ambientes](https://docs.pluggy.ai/en/docs/connect-widget/environments), [pacote publicado](https://registry.npmjs.org/react-pluggy-connect/2.12.0).
