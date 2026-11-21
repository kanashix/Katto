# Skills e revisão de ícones/gráficos — 20/11/2026

## Instalação

Foram instaladas em `~/.codex/skills` pelo instalador nativo Codex (equivalente à instalação das skills solicitadas, sem executar `npx skills`):

- `benjitaylor/skills`, commit `299140fafd08df55a9c234e610c3f64af3f45531`: stageshow.
- `jakubkrehel/make-interfaces-feel-better`, commit `6d9f2f1df10e8ce2ae1708598a73b0506fb98794`: make-interfaces-feel-better.
- `vercel-labs/agent-skills`, commit `5a37a6329fbad3666c3207392a6a7c0110e92efb`: composition-patterns, deploy-to-vercel, react-best-practices, react-native-skills, react-view-transitions, vercel-cli-with-tokens, vercel-optimize, web-design-guidelines e writing-guidelines.

A descoberta automática das novas skills fica disponível no próximo turno; nesta rodada foram lidas diretamente. Instalar skills não executa deploy, ativa contas ou serviços pagos. Os módulos de implantação e React Native não foram executados: o escopo continua preview web local.

## Aplicação

| Referência | Decisão aplicada |
| --- | --- |
| Impeccable (plugin e contexto local) / colorize | Separar cores de dados da ação vermelha, legenda completa, temas claros/escuros e seleção por teclado. Refinamento da interface existente, sem redesenhar o produto. |
| Make Interfaces Feel Better / Icons | Uma família funcional, traço 2, grade 24, estados por currentColor, alvos de toque preservados, marcas tratadas separadamente. |
| Vercel React Best Practices / bundle-barrel-imports | Incluir somente 41 SVGs selecionados, sem importar o catálogo inteiro em React ou depender de CDN em runtime. |
| Vercel Composition Patterns | Manter fontes de estado no host e componentes React controlados, sem criar opções booleanas adicionais para o catálogo. |
| Vercel Web Design Guidelines | Conferir rótulos, foco, dimensões explícitas das imagens e navegação por teclado; corrigir perda do foco na legenda. |
| Stageshow / framing e craft | Planejar a evidência como still: gráfico com toda a legenda como foco; cobrança com marca como segundo resultado. Usar a interface real e compacta, sem marcas inventadas ou animação decorativa. Não foi criado mock/loop Stageshow, nem executado seu gate de animação; esta entrega é o produto interativo existente. |

## Revisão de escopo

Modo full, limitado aos gráficos, ícones funcionais, catálogo e linhas de assinatura no HTML/CSS e ilhas React/Motion. A tipografia/Satoshi e o restante do produto foram preservados. A inspeção de fonte e estados se combina com [validação executada](../validation-charts-subscriptions.md); não é auditoria integral de Android ou conta bancária real.

| Severidade | Local | Antes | Depois | Motivo |
| --- | --- | --- | --- | --- |
| Alta | Gráfico por categoria | Categorias repetiam branco/preto/vermelho e a legenda compacta omitia linhas. | Tokens analíticos por ID e legenda com todas as categorias. | Categorias precisam ser comparáveis sem adivinhar a cor. |
| Média | Ícones funcionais e ThemeToggle | Desenhos próprios com pesos/formas diferentes. | Keyline local com traço/grade comuns. | Consistência e reconhecimento em tamanhos pequenos. |
| Média | Cobranças de assinatura | Todas usavam o ícone genérico de recorrência. | Marca curada ou fallback genérico explícito. | Reconhecimento sem fabricar certeza de identificação. |
| Média | Seleção da legenda | Render substituía o botão focado. | Foco restaurado no ID após render e ativação nativa do botão. | Continuidade da navegação por teclado. |

Candidatos rejeitados: importar todo o pacote Keyline (peso desnecessário); consultar logos remotamente a partir de descritores do extrato (privacidade/rede); inferir assinatura apenas por comerciante genérico (falso positivo). Não foram criadas animações novas; revisão em 10% de velocidade não se aplica a movimento novo nesta alteração. Leitor de tela, texto ampliado e visão cromática simulada continuam sem certificação.

## Recursos

Keyline: [catálogo](https://keylineicons.com/icons), [MIT](https://github.com/keyline-icons/keyline-icons/blob/3d665bd23c2f5c36a456ab0013a9f412c1ff9e47/LICENSE), commit `3d665bd23c2f5c36a456ab0013a9f412c1ff9e47`. FREE, custo externo R$ 0, subconjunto SVG local. Os nomes e arquivos estão no manifesto. Simple Icons: veja a curadoria, licença CC0 e limites de marca no documento do catálogo. Nenhum recurso Pro, anúncio ou API paga foi usado.
