# Validação do widget Pluggy Connect

Data: 13/11/2026, horário de Fortaleza. Escopo: frontend Next.js `/open-finance` e seu cliente HTTP. O Android e o preview offline não foram alterados.

## Resultado local

- `pnpm test`: **27 testes aprovados**, sendo 18 da rota protegida e 9 da fronteira HTTP do frontend.
- `pnpm typecheck`: aprovado; `pnpm build`: aprovado, incluindo pré-renderização de `/open-finance` sem executar o import do SDK no servidor.
- `pnpm test:browser`: **12 verificações aprovadas**, zero erros JavaScript não tratados e zero requisições externas.
- Layout sem overflow horizontal em 320, 390, 768 e 1440 px; botão principal de 48 px; foco visível por teclado.
- A rota local real responde 401, a tela explica a dependência de login e permite nova tentativa sem carregar o widget.
- Respostas controladas verificam cancelamento com retorno tardio, erro de rede, 429, JSON inválido, token vazio, 502 e falha de import do pacote. Todas as requisições de token são POST com `{}`.
- Nenhum token do teste aparece no corpo visível, `localStorage` ou `sessionStorage`. O token usado no caso de import é fictício e os chunks foram bloqueados antes de executar o SDK.
- Os bundles estáticos não contêm `CLIENT_ID`, `CLIENT_SECRET` ou o `pluggy-sdk` de servidor. `react-pluggy-connect` é a dependência intencional do navegador.

Durante a primeira verificação, o retorno de foco ao botão falhou após o 401: a tentativa de foco podia ocorrer antes de o React habilitar o botão. A correção usa efeito após o commit. O teste de regressão permaneceu e passou, junto ao restante da matriz, no build final.

Capturas reproduzíveis: `open-finance-mobile.png`, `open-finance-desktop.png`, `open-finance-mobile-auth-required.png` e `open-finance-desktop-auth-required.png`. O comando gera essas imagens e `report.json` no diretório de saída, sem incluí-los no Git.

A revisão visual independente das quatro capturas deu **ship**, sem achados materiais na página e nos estados apresentados. A avaliação não abrange o widget real do fornecedor ou o Android. O detector da skill não executou porque o launcher local teve permissão negada; o contexto foi lido diretamente e a revisão usou as capturas e o código.

## Reproduzir

Com Node e pnpm conforme [README do serviço](../server/README.md):

```bash
cd server
pnpm install --frozen-lockfile --ignore-scripts
pnpm test
pnpm typecheck
pnpm build
pnpm exec playwright install --with-deps chromium
pnpm test:browser
```

O script sobe e encerra seu próprio servidor em porta local livre. A saída padrão é `.qa/`, ignorada pelo Git; `KATTO_QA_OUTPUT_DIR` muda o destino. A navegação aborta qualquer destino externo e não utiliza credenciais ou o Connect Token compartilhado anteriormente no chat.

## Limites

Login ainda não configurado por decisão explícita do usuário; a rota continua fechada com 401. Nenhum consentimento bancário real, callback real do fornecedor, persistência de Item ou sincronização financeira foi exercitado. A conclusão e o fechamento do widget tiveram revisão de código, não um teste com banco real. O timeout de preparação é de 20 segundos; o fluxo do fornecedor continua oferecendo cancelamento.

O preview local em `/open-finance` permite verificar a tela e o tratamento de 401. `includeSandbox` está ativado inicialmente; desativá-lo em produção e integrar login continuam passos explícitos. Não houve leitura ou alteração de credenciais reais, implantação ou incorporação de token no projeto.

## Integração contínua

O [workflow Connect Token server](https://github.com/kanashix/Katto/actions/runs/43531769348) passou para o commit [`b5344bb`](https://github.com/kanashix/Katto/commit/b5344bb7043669ac2321921bea87ba73711444a5), incluindo testes, tipagem, build e navegador. O upload do artefato `katto-openfinance-qa`, com relatório e capturas, também foi concluído.
