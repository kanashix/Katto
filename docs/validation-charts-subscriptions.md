# Validação de gráficos, assinaturas e ícones

Revisão independente em 20/11/2026 no preview web v7. Usei Chromium headless, dados sintéticos e servidor local, com movimento reduzido na suíte focal. As recomendações de consistência, foco e imagens decorativas vieram de Make Interfaces Feel Better e Web Interface Guidelines.

| Área | Evidência inspecionada | Resultado |
| --- | --- | --- |
| Tipografia | Capturas claro e escuro a 360 px e cartão de gráfico a 1280 px. Caixa do valor central, diâmetro interno e largura das legendas medidos também a 320 px. | Valor padrão cabe no centro. Seis linhas exibem categoria, valor e percentual. |
| Superfícies | Seis categorias do gráfico em 320, 360 e 1280 px, nos dois temas. Contraste calculado a partir do traço e do fundo computados. | Seis cores distintas por tema, correspondência com a legenda, pelo menos 3:1 contra a superfície e alvos de legenda de pelo menos 44 px. |
| Movimento e teclado | Enter e Espaço na legenda. Tab, Shift+Tab e Escape no detalhe de serviço. | Seleção atualiza o gráfico. Foco permanece na legenda e retorna ao serviço ao fechar o modal. O teste de regressão passou na troca de tema com movimento reduzido. |
| Ícones | Todos os 41 nomes semânticos do manifesto. Estrutura SVG, traço, grade, desenho e reaproveitamento do sol no Theme Toggle. Imagem Netflix no extrato e na tela Assinaturas. | SVGs de interface com grade 24 × 24, traço de 2 px e `currentColor`. O símbolo da Netflix carregou de arquivo local. Mercado permaneceu com ícone de categoria. |
| Desempenho | Respostas HTTP, console e origem de todos os pedidos da suíte. Lista de 34 serviços, imagens dimensionadas e carregamento preguiçoso. | Sem erros, falhas HTTP ou pedidos externos. O teste não mede tempo de inicialização nem uso de memória. |

| Severidade | Local | Antes | Depois | Motivo |
| --- | --- | --- | --- | --- |
| Média | Valor central do gráfico | O texto encostava no anel na composição móvel. | Fonte de 22 px com largura limitada. | Separar o número do traço preserva a leitura. |
| Média | Alimentação no tema claro | O laranja inicial atingia cerca de 2,75:1 contra o cartão. | O laranja escureceu e o reteste verificou pelo menos 3:1 para os seis segmentos. | Melhorar a distinção entre o traço e o fundo. |
| Média | Comprimento dos segmentos | A lacuna fixa removia o comprimento de um gasto de R$ 0,01. | A lacuna respeita a proporção da fatia. O valor segue exposto na legenda. | Representar gastos muito pequenos sem aumentar sua participação. Fatias subpixel ainda podem ser invisíveis na tela. |
| Média | Seleção da legenda | Atualizar a tela substituía o botão ativo. | O botão da categoria recupera o foco depois da atualização. | Continuar a exploração com o teclado. |

O catálogo retornou 34 serviços, reduziu a lista a um resultado ao buscar Netflix e mostrou o estado vazio com uma consulta sem correspondência. O teste de dados cobriu identificação explícita, aliases, nomes genéricos como Amazon e Apple, descrição com duas marcas, estorno e transferência. O catálogo inclui 21 arquivos de marca distribuídos pelo Simple Icons com CC0 1.0. Outros 13 serviços usam símbolo genérico. Os desenhos de interface usam Keyline Icons MIT. Consulte o manifesto e os avisos em `preview/v7/assets/` e a [curadoria do catálogo](design/subscription-catalog.md).

Reprodução com Node, Playwright e Chromium disponíveis, após servir o diretório `preview/` pela porta 8916.

```bash
node preview/v7/subscriptions.test.cjs
node preview/v7/audit-tokens.cjs
node preview/v7/qa.cjs
KATTO_SCREENSHOTS_DIR=/tmp node preview/v7/brands-chart-qa.cjs
```

Os testes de catálogo e tokens passaram. A regressão geral passou em 72 combinações de tela, largura e tema. Depois dos ajustes de contraste, espaço interno e fatias pequenas, executei a suíte focal e conferi as capturas finais no claro e escuro. `KATTO_PLAYWRIGHT_MODULE`, `PLAYWRIGHT_BROWSERS_PATH` e `KATTO_PREVIEW_URL` podem apontar para a instalação ou URL local.

**Veredito: PASS no escopo verificado.** Ficam pendentes teste com leitores de tela, simulação de deficiências de visão de cores, fonte ampliada, toque físico, outros navegadores, avaliação de movimento a 10% e comportamento em transações bancárias reais.
