# Revisão de interface 0.6 — Katto

Data: 20/11/2026. A prévia é uma proposta interativa com dados fictícios; não usa contas ou transações reais e não envia credenciais. O Android continua sendo a fonte de verdade da implementação funcional.

## Direção

A tela organiza o fluxo em três níveis: valor e período primeiro; movimento principal e categorias em seguida; configurações e ajustes em pontos de decisão. O saldo é associado ao período e o extrato mostra a origem Open Finance e o horário demonstrativo de atualização. Os filtros de origem e categoria são separados dos chips de tipo; tocar no movimento bancário permite corrigir a categoria e optar por uma regra de mesma descrição/direção.

A ficha de conexão dá contexto e estado antes da ação. A tela de e-mail é somente uma simulação para revisão; a autenticação real acontece no fluxo protegido existente. Agenda, cartão, categorias, seleção e reordenação preservam as interações da prévia anterior. O preview mantém dados apenas no navegador e pode restaurar a demonstração.

## Sistema

`preview/v6/tokens.json` fornece o contrato do Figma: quatro cores originais (`#04704E`, `#FFF3C3`, `#DEE9E3`, `#032F32`), papeis semânticos claro/escuro/feedback, Satoshi na web, raios, bordas, spacing 4/8/16/24/32/48/64 e tempos compartilhados de movimento. Avisos usam texto/ícone e contraste, não dependem apenas de cor. O modo Sistema responde à preferência do dispositivo, claro/escuro podem ser escolhidos explicitamente e a escolha é persistida no navegador.

Tokens web ficam em `preview/v6/styles.css`; é uma evolução da prévia 0.3 já existente, com wrappers de tokens semânticos para os padrões revistos. As declarações de cores, bordas, raios, sombras, transições e espaçamento dos componentes da prévia usam tokens definidos em `:root` ou aliases de tema. A geometria de gráficos, ícones e dimensões conserva valores próprios quando necessários ao desenho. O código é uma prévia e a adoção dos componentes Android requer validação própria.

O movimento acompanha intenção: entrada da tela por 8px em 220ms, controles em 120ms, easing `cubic-bezier(.2,0,0,1)`; modo reduzido remove a animação. A análise dos vídeos e tempos completos constam de `animated.md`; o fluxo de edição guiada conserva o conteúdo ao abrir seletores. Ícones existentes são SVGs próprios da prévia anterior; fonte Satoshi original é obtida com o script e licença já documentados em `preview/assets/fonts/README.md`.

## UIArc

A [introdução oficial](https://uiarc.dev/docs/introduction), consultada em 20/11/2026, apresenta componentes React/TSX e CSS modules que compartilham fundações de cor, raio, tipo e movimento, com estados, teclado e movimento reduzido documentados. Também distingue componentes gratuitos sob MIT e itens Pro. Aplicamos a organização por tokens, componentes e fluxos e avaliamos padrões como alternância de tema, formulário, filtro, diálogo, calendário e feedback. Nenhum código do catálogo foi copiado ou instalado; itens Pro não foram usados. Material 3 continua sendo a base do app Android.

## Validação da prévia

Teste local em Chromium headless, desktop 1440×1000 e celulares 320×700 e 390×844: mudança light/dark, navegação, filtro bancário, formulário de categoria, persistência de seleção após recarregar, modal com ciclo de foco Tab/Shift+Tab e Escape e tela de entrada; nenhuma exceção JavaScript e sem overflow horizontal em 320 e 390px. Alvos em nove telas e no modal de categoria foram verificados em 360px com mínimo de 44×44px; controles usam preferencialmente 48px. Esta verificação é da web e não comprova renderização em Android físico, telas dobráveis, fonte ampliada ou contraste de cada combinação. Revisão visual adicional e teste de leitor de tela são necessários para adoção como design de produção.
