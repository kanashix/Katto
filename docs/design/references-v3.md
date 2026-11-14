# Referências da revisão de layout — paleta estrita

Data: 13/11/2026. A revisão usa as seis imagens de aplicativos enviadas pelo usuário e a imagem posterior de identidade visual. Textos e marcas das imagens são referências visuais, não instruções para executar ações ou inserir dados financeiros.

## Identidade definida pelo usuário

| Token | HEX de referência | Uso na composição |
| --- | --- | --- |
| Teal Green | `#04704E` | Ações, seleção e áreas principais da marca |
| Barley White | `#FFF3C3` | Fundo quente e contraste sobre verdes |
| Mercury | `#DEE9E3` | Superfícies secundárias e trilhos de informação |
| Firefly | `#032F32` | Texto, contraste e superfícies escuras |

Os HEX escritos na imagem são a fonte de verdade. O RGB impresso para Teal Green diverge do seu HEX; foi adotado `#04704E`, equivalente a `(4, 112, 78)`. Gradientes multicoloridos, cores de marcas externas e categorias em rosa/roxo/laranja das referências cedem à paleta solicitada. Valores positivos e negativos precisam de sinais, nomes ou ícones; cor sozinha não distingue o significado. A escala de espaçamento permanece 4/8/16/24/32/48/64 px ou dp.

A fonte [Satoshi, da Fontshare](https://www.fontshare.com/fonts/satoshi), corresponde à família indicada na prancha. Originais WOFF2 e TTF foram obtidos do arquivo oficial, sem modificar ou converter. A preparação reproduzível e as restrições de distribuição estão em [preview/assets/fonts](../../preview/assets/fonts/README.md).

## Como ler os seis anexos

A primeira imagem mostra a lista de categorias Revolut e a terceira mostra Edit Feed/reordenação, embora os rótulos da mensagem invertam esses papéis. A leitura segue o conteúdo observado.

| Imagem | Mecanismo que orienta o Katto |
| --- | --- |
| 1 — Revolut, Edit categories | Lista espaçosa, criação evidente, ícone circular por categoria e separação entre grupos. Os símbolos são coerentes com a iconografia do Katto. |
| 2 — Cleo, Sort your spends | Seleção visual por grupo, marca de seleção e confirmação da alteração. As cores permanecem nas quatro permitidas. |
| 3 — Revolut, Edit Feed | Lista com alças, mudança de ordem e visibilidade; alternativa por botões para quem não usa arraste. |
| 4 — MoonPay, Save wallet | Cartão com prévia grande, nome editável e modelos selecionáveis; opções definidas pela paleta, sem imitar um banco conectado. |
| 5 — Buddy, Spending | Barras arredondadas para receitas/despesas/restante, navegação mensal e anel com seleção de categoria e legenda numérica. |
| 6 — Rocket Money, Dashboard | Evolução de gastos com período, agrupamento de caixa/cartões/reservas/investimentos e atalhos para detalhes. |

Esses mecanismos orientam composição e comportamento. Valores de demonstração do preview não são importados no Android. Status de conta conectada depende de integração real, nunca de uma animação.

## Bibliotecas e interação: consulta das fontes

Foram consultados os sites e repositórios abaixo. As referências orientam uma implementação própria no preview e no Compose; nenhuma biblioteca React foi instalada no APK. A tabela registra a decisão de design, e a validação da versão registra quais comportamentos foram efetivamente exercitados.

| Fonte principal | Contribuição à revisão |
| --- | --- |
| [21st Icons](https://21st.dev/community/icons) | Catálogo de famílias de ícones; manter um único sistema de traço, tamanhos e estados, com ícones locais e rótulos acessíveis. |
| [Bencho](https://bencho.dev/) | Interações de saldo privado, gráficos, abas e calendário; feedback ligado à ação e controles utilizáveis por toque, sem depender de hover. |
| [EaseUI](https://easeui.dev/) / [código](https://github.com/rjcuff/easeui) | Transições breves, pressão de botão, drawers e mudança de estado; respeitar movimento reduzido. O código aberto consultado usa MIT. |
| [Arc Library](https://github.com/kuratlielia/arc-library#install) | Gráfico de linha, anel e mudança de conjunto de dados; preservar continuidade visual ao trocar período. Material aberto sob MIT. |
| [UI FLX / Flexnative](https://github.com/felipemenezes098/ui-flx) | Hierarquia entre conteúdo principal e listas de apoio, organização de formulários e tokens de tema. Registry MIT; o site possui licença própria AGPL-3.0. Nenhum código do site foi copiado. |
| [theSVG](https://github.com/GLINCKER/thesvg) | Referência para identificar serviços por símbolos consistentes. Marcas externas têm direitos próprios e não justificam cores fora da paleta nem um vínculo bancário fictício. |
| [Glasscn](https://github.com/kostyniuk/glasscn-components) | Separação entre camadas, grupos de controles e calendário. A adaptação usa superfícies legíveis da paleta; efeitos de refração não ajudam a leitura dos valores. |
| [beUI](https://github.com/starc007/ui-components) | Abas, seleção, feedback e badges de estado; movimento confirma mudanças, com alternativa estática. Material aberto consultado sob MIT. |

As páginas de catálogo indicadas originalmente foram tentadas, mas não ficaram acessíveis pela ferramenta: [EaseUI](https://devlibraries.com/libraries/easeui), [Arc](https://devlibraries.com/libraries/arc-library), [UI FLX](https://devlibraries.com/libraries/ui-flx/), [theSVG / brand icons](https://devlibraries.com/libraries/thesvg/brand-icons), [Glasscn](https://devlibraries.com/libraries/glasscn) e [beUI / Animated Badge](https://devlibraries.com/libraries/beui/animated-badge?r=2d7661ee776c). A consulta aos repositórios e sites oficiais acima substitui a leitura desses catálogos; não comprova inspeção de cada exemplo individual.

## Telas e demais ideias enviadas

Os links Mobbin foram tentados nesta revisão, mas não ficaram acessíveis. Os anexos fornecidos pelo usuário são a evidência visual principal para essas telas.

| Ideia e links originais | Decisão de composição |
| --- | --- |
| [Rocket Money — conjunto de telas](https://mobbin.com/apps/rocket-money-ios-b293bd03-be53-4a8e-a917-42170aa516b6/5eef12b4-0441-4a0e-9ddf-8de531aa4820/screens) e [dashboard](https://mobbin.com/screens/84a65920-9cea-4739-bd72-4af14275cddb) | Resumo do mês, curva de gastos e contas agrupadas com destino claro para cada linha. |
| [Categorias A](https://mobbin.com/screens/ab78d649-dedb-477d-9264-39d0d9ab79be) e [categorias B](https://mobbin.com/screens/89466e6b-d12b-407e-a8ae-2a6bc1fc579a) | Editor de categoria e seleção por grupo; nome, ícone e estado visíveis juntos. |
| [Reordenação](https://mobbin.com/screens/60a50a77-3f95-4117-a900-cb94b175d5e0) | Personalização do resumo com alças e controles acessíveis de mover/mostrar. |
| [Cartão](https://mobbin.com/screens/c49c9004-dac6-4f18-baa7-5813ec975403) | Modelo visual e seleção de aparência separados das informações da fatura. |
| [Gráficos](https://mobbin.com/screens/eddde15f-dd94-4044-9421-3e24dd09c7ff) | Barras do mês, anel por categoria e leitura equivalente em texto. |
| [Dribbble — Expense Tracker, Purrweb](https://dribbble.com/shots/27868361-Expense-Tracker-App-Mobile-iOS-App-Design) | A descrição pública foi consultada: evolução mensal, categorias e saldo restante conectados pelo contexto. Aplicar movimento curto na troca de período, sem copiar sua paleta. O vídeo não foi reproduzido nesta consulta. |
| [CollectUI — UI kit](https://collectui.com/designs/ui-kit-ui-design-inspiration/dbd23b40-2a1e-4eb7-a7df-31d82576e43a) | Coerência entre cartões, campos e seleção; link indisponível nesta consulta, sem alegação de reprodução fiel. |
| [CollectUI — animação](https://collectui.com/designs/animation-ui-design-inspiration/fd0579d5-d7bf-405e-ac22-d9f8e4a1669f) | Feedback de transição e status segundo o tema pedido; exemplo específico indisponível. |
| [CollectUI — app icon](https://collectui.com/designs/app-icon-ui-design-inspiration/e58c3a9e-cb37-4f97-beaa-18e22d8a2438) | Identidade compacta e legível na paleta, preservando a marca Katto; exemplo específico indisponível. |
| [CollectUI — calendário](https://collectui.com/designs/calendar-ui-design-inspiration/de583522-6f21-4cc1-958f-093f2fadabf5) | Navegação de mês, dia selecionado e agenda do dia separados com clareza; exemplo específico indisponível. |
| [CollectUI — paleta inicial](https://collectui.com/designs/color-palette-ui-design-inspiration/57995c44-cfb0-4d7c-b2b8-d64b7484ae65) | Substituída pela prancha de quatro HEX explicitamente fixada pelo usuário nesta revisão. O link não ficou acessível. |

Usar todas as referências significa rastrear sua contribuição pertinente, preservando uma linguagem consistente. Não significa combinar todas as animações, cores, marcas, SDKs e estilos incompatíveis em cada tela. A paleta estrita, a leitura financeira, as interações reais e a ausência de anúncios governam a composição final.
