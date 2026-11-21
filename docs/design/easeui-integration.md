# Componentes EaseUI no preview web

Os componentes Theme Toggle, Tabs e Expandable Tabs adaptam as fontes MIT de [EaseUI, commit 8292b45](https://github.com/rjcuff/easeui/tree/8292b45cc31d17b824d1caed6867b8f60428822a/components/motion), informadas pelo usuário. O arquivo [LICENSE-EASEUI](../../preview/easeui/LICENSE-EASEUI) preserva o copyright e a licença. Os avisos das dependências incluídas no bundle estão em [licenses](../../preview/easeui/licenses/).

O preview é um documento HTML/JS estático e não tinha projeto React, Next.js, Tailwind nem configuração shadcn. Por isso o comando `pnpm dlx shadcn@latest add @easeui/...` não foi executado: a implementação adapta as fontes revisadas a um pacote React local, sem instalar Next/Tailwind no projeto nem depender do registry variável em execução. O [registry oficial de Expandable Tabs](https://easeui.dev/r/expandable-tabs.json) foi consultado; React e Motion são usados realmente, não apenas imitados em CSS. Não há requisições de rede do bundle em tempo de execução.

O código está em `preview/easeui/src`, com licença EaseUI e lockfile. Reproduzir com pnpm e Node compatíveis:

```sh
cd preview/easeui
pnpm install --frozen-lockfile --ignore-scripts
pnpm run typecheck
pnpm run build
```

O resultado é `preview/v7/easeui.js`; `src/components.css` usa tokens semânticos de cor, forma, espaço, foco e borda definidos pelo preview. O bundle é distribuído para execução local sem instalação pelo usuário. As dependências diretas estão fixadas e o lockfile fixa as transitivas; o build não executa scripts de instalação.

A adaptação mantém estado controlado, indicador deslizante e teclas de seta, Home e End, com rótulos acessíveis, alvos mínimos de 48 px e indicador distinto para cada instância. `prefers-reduced-motion` desativa os deslocamentos. O controle de tema recebe o estado e notifica o host, responsável pela persistência e transição. Cada montagem retorna `update` e `unmount` para preservar o foco e gerir o ciclo de vida. O conteúdo da aba e os dados financeiros pertencem ao host, não aos componentes.

Validação localizada: TypeScript e build passaram. Um smoke em Chromium com movimento reduzido testou seleção por setas/End, foco preservado após atualização e dimensões mínimas de 48 × 48 px nas abas expansíveis; verificar os fluxos completos, tema, telas menores, contraste e tecnologias assistivas no relatório geral do preview.
