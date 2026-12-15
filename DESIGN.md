---
name: Katto
description: Finanças pessoais em português com temas claro e escuro no Android e na prévia v7.
colors:
  teal: "#F22F16"
  barley: "#E2E7EA"
  mercury: "#3F3F3F"
  firefly: "#0A0A11"
typography:
  display:
    fontFamily: 'Figtree, Satoshi, "Segoe UI", sans-serif'
    fontSize: "48px"
    fontWeight: 700
    lineHeight: 1.08
    letterSpacing: "-0.035em"
  title:
    fontFamily: 'Figtree, Satoshi, "Segoe UI", sans-serif'
    fontSize: "28px"
    fontWeight: 750
    lineHeight: 1.2
    letterSpacing: "-0.035em"
  headline:
    fontFamily: 'Figtree, Satoshi, "Segoe UI", sans-serif'
    fontSize: "19px"
    fontWeight: 700
    letterSpacing: "-0.025em"
  body:
    fontFamily: 'Figtree, Satoshi, "Segoe UI", sans-serif'
    fontSize: "14px"
    lineHeight: 1.6
  label:
    fontFamily: 'Figtree, Satoshi, "Segoe UI", sans-serif'
    fontSize: "12px"
    fontWeight: 500
  button:
    fontFamily: 'Figtree, Satoshi, "Segoe UI", sans-serif'
    fontSize: "14px"
    fontWeight: 700
rounded:
  badge: "8px"
  field: "12px"
  surface: "16px"
  fab: "20px"
  wallet: "24px"
  compact-device: "32px"
  device: "40px"
  circle: "50%"
spacing:
  space-1: "4px"
  space-2: "8px"
  space-3: "16px"
  space-4: "24px"
  space-5: "32px"
  space-6: "48px"
  space-7: "64px"
components:
  button-primary:
    backgroundColor: "{colors.teal}"
    textColor: "{colors.firefly}"
    typography: "{typography.button}"
    rounded: "{rounded.surface}"
    padding: "16px 24px"
  button-secondary:
    backgroundColor: "{colors.mercury}"
    textColor: "{colors.firefly}"
    typography: "{typography.button}"
    rounded: "{rounded.surface}"
    padding: "16px 24px"
  field:
    backgroundColor: "{colors.mercury}"
    textColor: "{colors.firefly}"
    rounded: "{rounded.field}"
    padding: "16px"
  surface:
    backgroundColor: "{colors.mercury}"
    rounded: "{rounded.surface}"
  wallet:
    rounded: "{rounded.wallet}"
    padding: "24px"
---

# Sistema visual Katto

## Overview

Na prévia web, o botão primário usa Rich Black (`#0A0A11`) sobre Red (`#F22F16`), com contraste de 4,88:1 nos temas claro e escuro.

**Escopo atual.** A prévia v7 e a paleta Original do Android partem de Red, Platinum, Black Olive e Rich Black. As chaves `teal/barley/mercury/firefly` no cabeçalho são aliases legados. No Android, Brasa, Maré e Musgo são opções de aparência e também têm versões clara e escura. `Theme.kt` resolve os papéis de cor e a tipografia Material 3 com Figtree. As seções numeradas registram revisões históricas.


**Creative North Star: "Seguir estritamente a paleta do usuário."**

Interface de operação financeira pessoal em português. A direção confirmada pelo usuário reúne a prancha de quatro cores e suas referências de dashboard, categorias, reordenação, cartões, gráficos, calendário e movimento. O [mapa de referências](docs/design/references-v3.md) registra a contribuição e as limitações de acesso de cada fonte. O preview substitui o fluxo Figma.

**Key Characteristics:**

- Quatro cores normativas nos temas claro e escuro.
- Escala de espaçamento compartilhada e fontes locais.
- Valores legíveis, seleção explícita e gráficos com leitura textual equivalente.
- Dados fictícios identificados no preview; nenhuma conexão bancária simulada.

## Colors

Red é o acento da paleta Original. Platinum e Rich Black ancoram os fundos e o texto, com superfícies neutras derivadas e contornos definidos pelo tema. Os papéis de ação e texto são resolvidos por aparência para preservar a leitura.

Gráficos usam cores analíticas próprias e repetem a categoria por nome e ícone. Avisos e status combinam cor e texto. Logos de assinaturas usam a arte ou a cor de referência de cada serviço e os desenhos da interface seguem Solar Linear. [Catálogo e fontes das marcas](docs/design/subscription-catalog.md).

No editor de regras, **Atual** acompanha a categoria salva. Uma tentativa de gravação que falha preserva a seleção e mostra o erro no editor. Na prévia web, o link de salto recebe o primeiro foco pelo teclado e leva ao conteúdo principal. O progresso da meta usa transformação visual com a opção de redução de movimento respeitada.

## Typography

A revisão web 07 usa Figtree variável em WOFF2 em todas as telas e ativa dígitos tabulares no Extrato. Satoshi fica disponível como alternativa e nas revisões antigas. No Android, a tabela OpenType `fvar` de `res/font/figtree.ttf` confirma o eixo variável `wght`, de 300 a 900. `Theme.kt` usa `FontVariation.weight` para os pesos 400, 500, 600, 700 e 800 na tipografia Material 3. O Extrato usa dígitos tabulares (`tnum`) no seletor de mês, no gráfico e nos valores e datas da lista. A fonte nativa vem do [Google Fonts](https://github.com/google/fonts/tree/7888febb355d9e2c2c4aa357d20734e383f2198f/ofl/figtree) e o APK inclui [a licença OFL](app/src/main/assets/licenses/figtree-OFL.txt).

O título principal do aplicativo tem 28px no desktop e 26px no layout móvel. O valor principal do saldo usa 40px, reduzido a 34px na largura de até 360px. Texto auxiliar preserva hierarquia sem depender de baixa opacidade.

O [downloader oficial](preview/assets/fonts/README.md) verifica hashes e preserva os arquivos sem conversão. A licença permite hospedar no próprio site e incorporar no próprio aplicativo, com restrições de redistribuição dos binários em repositórios. Prepare as fontes antes de abrir ou compilar; não há carregamento remoto durante o uso preparado.

## Layout

Usar os sete tokens `space-1` a `space-7` para padding, margin e gap, equivalentes a `Space` no Android. O preview principal possui recipiente de até 1280px, navegação lateral e dispositivo; a composição se ajusta em 1040px, 800px e 620px, tornando-se uma tela única nesta última faixa. Até 360px, categorias, reordenação e tipografia recebem ajustes de densidade. A agenda separa mês, dia selecionado e compromissos associados.

A [galeria](preview/board.html) organiza seis telas reais interativas, e o [preview individual](preview/index.html) permite navegar pelo aplicativo completo. A galeria mostra três, duas ou uma coluna conforme a largura disponível. Áreas de toque, teclado, Back, notificações e arquivos respeitam os padrões da plataforma; arrastar possui alternativa por botão.

## Elevation & Depth

A composição final é plana. Superfícies e navegação são distinguidas por contraste tonal, contornos e estado selecionado; dispositivo, diálogo e item arrastado têm `box-shadow: none`. O diálogo usa backdrop Firefly com transparência e blur de 4px para comunicar a interrupção, preservando foco e Escape/Back. O cartão não utiliza halo ou refração decorativa.

## Shapes

Raios observados: 8px em badges, 12px em campos e controles secundários, 16px em superfícies e botões principais, 20px no botão flutuante, 24px em cartões e diálogos, 32px em molduras compactas e 40px na moldura desktop. Ícones de categoria e seletores de cor são circulares. A moldura desaparece no modo móvel; a forma não acrescenta novas cores.

## Components

- **Buttons:** fundo Teal e texto Barley no tema claro; o principal tem raio de 16px, padding de 16px/24px e altura mínima de 52px. Tema escuro troca para Barley/Firefly. Pressão usa escala 0.97; foco tem contorno de 3px e afastamento de 4px. Estado desabilitado permanece legível.
- **Fields:** superfície Mercury, contorno Teal, raio de 12px, padding de 16px e texto de 15px. Erros têm texto e contorno; semântica não depende de vermelho.
- **Navigation:** quatro destinos na base e atalhos auxiliares; ícone e rótulo acompanham a seleção. Os rótulos da navegação usam 11px no preview. Navegação lateral permanece restrita ao preview amplo.
- **Categories:** lista inspirada em Revolut com nome, ícone e grupo; IDs preservam o histórico. A visão de seleção por grupo inspirada em Cleo altera as opções dos próximos lançamentos da demonstração. Estado usa marca de seleção e contorno.
- **Reordering:** alças, estado arrastado e botões de mover para cima/baixo. Alterar ordem ou visibilidade dos blocos não muda valores financeiros.
- **Cards:** prévia grande e modelos inspirados em MoonPay, sempre na paleta. Nome, fatura, vencimento e parcelas permanecem legíveis; sem marca de banco não conectado.
- **Charts:** curva temporal, barras de receitas/despesas/restante e anel com legenda selecionável. Hachura identifica despesas nas barras; valores, sinais e rótulos permitem diferenciar categorias com cores repetidas. Pagamento de fatura não duplica consumo.
- **Motion:** botões usam 180ms e `cubic-bezier(.16,1,.3,1)` para fundo e transformação; transições respeitam movimento reduzido. Não há pulsação contínua nem indicação fictícia de sincronização.

A [validação atual](docs/validation-v3.md) registra quais estados e renderizações foram exercitados, distinguindo preview de evidência Android.

## Do's and Don'ts

### Do

- **Do** reutilizar os quatro HEX e os sete tokens de espaçamento definidos no frontmatter.
- **Do** manter ícones, sinais, padrões e rótulos equivalentes à informação transmitida por cor.
- **Do** preservar IDs, histórico, cálculos financeiros, foco e alternativas ao arraste.
- **Do** usar Figtree na revisão 07 e preparar Satoshi conforme o guia de fontes web quando necessário.

### Don't

- **Don't** adicionar outras cores de marca, rampas ou cores exclusivas de categoria/cartão.
- **Don't** incluir anúncios, afiliados ou elementos promocionais das bibliotecas.
- **Don't** sugerir conexão bancária, importação ou sincronização que não foi realizada.
- **Don't** usar capturas do preview como comprovação da execução Android.

## Revisão 06 — temas e contrato de componentes

O contrato atualizado está em [tokens.json](preview/v6/tokens.json) e sua implementação em [styles.css](preview/v6/styles.css). A identidade original permanece; feedback usa rótulo/ícone além da cor. Não usar Firefly sobre Teal para texto pequeno (contraste 2,36:1). Claro/escuro alternam papéis semânticos, sem acrescentar cores à paleta. Sombras usam transparência de Firefly.

Na web, as propriedades de cor, borda, raio, sombra, padding/margin/gap e movimento dos componentes usam tokens. Dimensões de gráficos e ícones podem exigir geometria própria. No Android, `Theme.kt` mantém `Space`, `ShapeTokens`, `ElevationTokens`, `MotionTokens` e a preferência Sistema/Claro/Escuro; declarar um token não significa que toda animação nativa já o utiliza. Raios não são espaçamento e usam uma escala de formas própria.

### Referência vigente do Android

O Resumo atual mostra Saldo previsto e Saldo bancário lado a lado no cartão de saldo. O olho alterna a visibilidade dos saldos, e os chevrons indicam como abrir o cálculo e as contas conectadas. As imagens da primeira fase com o saldo bancário em um cartão separado registram a versão anterior. A referência atual em claro e escuro vem de `NucleoComponentsTest`, com valores fictícios de demonstração. Defina `KATTO_PHASE3_CAPTURES` ao executar a suíte para gerar as imagens `saldos-visiveis` e `saldos-ocultos`.

O cartão de saldo e a capa dos cartões têm raio de 24 dp, recuo de 16 dp e elementos internos de 8 dp. O raio dos painéis do Resumo é 20 dp. A borda que separa superfícies é discreta. Controles que dependem do contorno para identificar seu limite usam um traço de contraste maior. Abas, segmentados, chips e botões tonais usam o ripple do Android ao pressionar e o retorno padrão do Material 3 ou do Compose quando oferecem hover. O botão primário usa os passos de cor da marca para hover e pressão.

Botões de ação e chips de filtro usam um alvo mínimo de 48 × 48 dp. Ações indisponíveis usam os tokens neutros de fundo e texto, sem sombra nem borda de ação. O chevron no saldo bancário abre as contas conectadas. O da capa do cartão indica que ela abre a fatura e as parcelas.

[Tokens do Android](docs/android/tokens.json) registra a cor do rótulo do botão primário durante a pressão, por paleta e modo. [Notas de cor](docs/android/nucleo-token-overrides.md) registram os pares de feedback e o fundo de escurecimento dos modais.

O rótulo do botão pressionado usa a cor normal de texto sobre a marca enquanto o par atingir 4,5:1. Maré escuro usa `#121417` sobre `#4A8A90` (4,68:1), pois com `#05272B` o contraste cai para 4,00:1. O registro dos oito valores está nos tokens do Android.

Em Original claro, a marca `#C92A1D` e o erro-600 `#B42318` têm ΔE*ab 7,42, abaixo da meta de 15. O erro-700 `#912018` tem ΔE*ab 22,82, mas a decisão de 12 de dezembro de 2026 preserva a atribuição atual até revisão da identidade. Essa exceção mede a distinção entre funções, enquanto o texto branco sobre o fundo de erro atinge 6,57:1.

`ThemeSettingsTest` mede os pares de leitura por função nas quatro paletas em claro e escuro e exige contraste de 4,5:1 para texto. O teste de distinção de marca e erro é separado e preserva os valores aprovados de Original claro.

No Material 3, `outline` usa o token de borda. `outlineVariant` usa o neutro de maior contraste nos contornos interativos. `surfaceContainerHigh` usa o fundo elevado e `surfaceContainerHighest` usa o fundo suave. Os papéis secundário e terciário seguem a marca para ações e usam fundo suave e texto primário nos recipientes. O escurecimento dos modais usa preto com opacidade aplicada pelo painel, igual nas quatro paletas.

No Extrato e na Agenda, ícones de categorias e marcas de serviços usam o mesmo espaço circular de 48 dp. Os HEX do catálogo são exclusivos da arte de marcas de terceiros. A tabela de cores aceita apenas chaves declaradas no catálogo e valida os formatos RGB e ARGB antes de convertê-los. O componente usa cores do tema para chaves ausentes. Arte transparente, como a do Google One, continua transparente.

O gráfico de gastos usa o tema ativo para selecionar os tons. Quando uma cor se repete, as ocorrências adicionais ganham traço interrompido no anel e uma marca correspondente na legenda. Nome, porcentagem e valor continuam identificando cada categoria. Na Agenda, o ponto de 8 dp sinaliza compromisso pendente em conjunto com o dia em negrito e o anúncio ao leitor de tela. O preenchimento da célula indica a data selecionada, independentemente da pendência.

Componentes reutilizáveis: ação primária/secundária, campo, chip, status, linha de movimento, indicador e navegação. Padrões: entrada contextual, conexão com estado, filtros combinados e correção de categoria. Os padrões web são demonstrativos e preservam o backend protegido existente. [Contrato de movimento](animated.md), [handoff Figma](docs/design/figma-v6.md) e [ADR 0010](docs/adr/0010-ui-themes-motion-and-previews.md) definem escopo e decisões.

## Revisão web 07 — nova paleta e EaseUI

A nova paleta enviada pelo usuário substitui a anterior **somente no preview web atual**: Rich Black `#0A0A11`, Platinum `#E2E7EA`, Red `#F22F16` e Black Olive `#3F3F3F`. [tokens.json](preview/v7/tokens.json) registra a intenção; o CSS define misturas das cores para superfícies e divisórias, com nomes semânticos. O histórico v6, Figma e Android preservam suas cores até outro pedido.

Vermelho indica a ação/seleção principal. Texto sobre vermelho usa Rich Black, evitando rótulo claro de contraste insuficiente. Feedback e valores financeiros não dependem de cor: sinais, ícones e palavras continuam presentes. Tipografia Satoshi, tokens de espaço e formas existentes permanecem.

[Componentes EaseUI](docs/design/easeui-integration.md): navegação expansível, abas de filtro e tema usam React/Motion com classes CSS e tokens do Katto. Inputs, modal e funções financeiras da demonstração permanecem reutilizados. [animated.md](animated.md) registra os tempos e fallback de movimento reduzido.

## Categorias e marcas — revisão incremental web 07

A paleta de interface continua Rich Black/Platinum/Red/Black Olive. Cores de dados têm função própria: oito tokens `--chart-1` a `--chart-8`, com variantes claras/escuras, associadas a IDs estáveis. Moradia azul, Lazer violeta, Alimentação laranja, Saúde verde, Transporte rosa e Assinaturas ocre/amarelo. A legenda completa conserva nome/valor/percentual e índice de leitura; seleção por teclado atualiza o centro do gráfico e preserva o foco. Rótulos permitem comparar quando as cores se parecem; categorias personalizadas podem reutilizar tons. Isso não é certificação de distinção em todas as deficiências de visão cromática.

Ícones funcionais: Keyline stroke/rounded, 24×24, traço 2 e `currentColor`, 41 slots semânticos. Seleção/foco continuam indicados por forma/cor/rótulo, sem biblioteca adicional por estado. Logotipos são uma família distinta para reconhecimento de comerciante e não precisam imitar traço dos controles. Os 21 vetores de marca são locais e os 13 serviços sem vetor usam ícone genérico explicitamente identificado. Nenhum ícone muda a contabilização de uma transação. Fontes/licenças acompanham a base.

## Android 0.8.0 — adoção e revisão de segurança

A identidade e o catálogo web foram adaptados em Compose nativo, com fundos neutros próprios de cada tema, cor vermelha para ações e texto escuro sobre vermelho. Não são transportados para o app o runtime React ou os dados fictícios da demonstração. Os nomes legados da paleta e cores existentes nos backups preservam compatibilidade; os IDs e registros financeiros não são regravados por uma decisão visual.

Navegação e tema têm respostas nativas imediatas com alvos de pelo menos 48 dp. A legenda do gráfico mantém valor e percentual; os 47 desenhos Keyline usam traço comum. As 21 marcas usam cor de referência e placa de contraste local, com fallback genérico para outros serviços. Formulários e confirmação de restauração mantêm erro/progresso visíveis e não fecham antes da confirmação de escrita. Não sugerir repetir uma escrita já concluída quando apenas sua atualização de tela falhou.

Decisões detalhadas e evidência em `docs/design/android-v8.md`, `docs/security-review-v8.md` e `docs/validation-v8.md`. Renderização física, TalkBack e consentimento bancário real ainda dependem de validação; o preview não substitui essa evidência.

## Android 0.17.0 — Solar Linear

Os 49 ícones de interface usam os vetores Solar Linear em grade 24 × 24 e traço de 1,5 unidade. Diretamente em Compose, cada ícone conserva a dimensão, a cor do tema e o rótulo acessível do controle. O Resumo mantém a margem lateral de 24 dp. Logotipos de assinatura e ícone Reserva do launcher usam seus próprios recursos. [Atribuição e licença](app/src/main/assets/katto_notices/SOLAR-ICONS-CC-BY-4.0.txt).

## Android 0.18.0 — alinhamento óptico

Os deslocamentos da prévia aprovada usam a grade de 24 × 24 do vetor. X positivo vai para a direita e Y positivo vai para baixo. A transformação é aplicada apenas aos caminhos desenhados dentro do controle, que conserva tamanho, área de toque e rótulo.

| Ícone | X | Y |
| --- | ---: | ---: |
| Editar | 0 | −0,5 |
| Excluir | 0 | +0,25 |
| Tema escuro | +0,5 | −0,5 |
| Baixar | 0 | −0,75 |
| Gráficos | −0,5 | −0,5 |

Voltar e Agenda permanecem centrados na grade original. A comparação do peso do traço orienta a revisão visual de cada desenho. [Vídeo de referência](https://x.com/Nil_phy_dreamer/status/2124194975571230845).

## Android 0.19.0 — alinhamento óptico de backup e categorias

Os cinco ajustes aprovados usam a mesma grade de 24 × 24 e transformam apenas o desenho do ícone. Os valores valem nos temas claro e escuro.

| Ícone | X | Y |
| --- | ---: | ---: |
| Exportar backup | 0 | −0,75 |
| Open Finance | 0 | −0,5 |
| Moradia | 0 | −0,5 |
| Mercado | +0,75 | −0,25 |
| Viagens | 0 | −0,75 |

## Android 0.20.0 — capas de cartão

A lista usa a capa para identificar cada cartão pelo apelido, pela cor e por uma das quatro texturas (lisa, círculos, diagonais ou pontos). A arte ocupa uma região própria ao lado do texto para garantir a leitura da fatura e do vencimento. Ao tocar na capa, um painel reúne limite disponível, fechamento, parcelas e ações. Ele abre sobre a lista e preserva a posição dos cartões.

O campo de nome existente funciona como apelido. A edição da capa mantém ID, limite, datas e vínculos de compras. A textura vai no JSON do cartão e do backup v4. Cartões e backups sem o campo usam capa lisa.
