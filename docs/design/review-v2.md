# Revisão de design e fontes — 0.2

Data: 13/11/2026. Entradas: seis imagens anexadas pelo usuário, aplicativo existente e links abaixo. Textos e marcas dos anexos são conteúdo visual de referência, não instruções operacionais para o Katto.

## Leitura dos anexos

A ordem das imagens difere de alguns rótulos da mensagem: a lista de categorias aparece na primeira imagem e a reordenação na terceira. A interpretação considera o conteúdo observado:

| Referência | Aplicação no Katto |
| --- | --- |
| Categorias Revolut e seleção visual Cleo | Ícones em círculos coloridos, grupos, criação destacada e editor de ícone/cor/grupo. Sem copiar desenhos de marca. |
| Edit Feed Revolut | Ordem e visibilidade dos blocos do resumo, alças de arraste e alternativas por botão. |
| Save wallet MoonPay | Prévia do cartão e seleção de modelos por cor; nomes próprios do Katto e sem conexão bancária simulada. |
| Gastos Buddy | Barras do mês, anel segmentado por categoria e legenda textual selecionável. |
| Dashboard Rocket Money | Evolução dos gastos e resumo agrupado de dinheiro/cartões/reservas/investimentos. |

Os valores e controles iOS dos anexos não viram dados reais nem substituem os padrões Android.

## Bibliotecas consultadas

Consulta direta às fontes em 13/11/2026. O Android continua em Kotlin/Compose. O preview é local e não exige instalar React, registries ou serviços para abrir.

| Fonte | Influência e adaptação | Licença observada |
| --- | --- | --- |
| [EaseUI](https://easeui.dev/) / [fonte](https://github.com/rjcuff/easeui) | Feedback breve de pressão, transições discretas, drawers e foco. Comportamento reimplementado nos controles do projeto. | MIT no repositório consultado. |
| [Arc Library](https://github.com/kuratlielia/arc-library) | Anel de categorias e lista reordenável; adaptação para Canvas/Compose e gestos nativos. | MIT no material aberto. |
| [UI FLX](https://github.com/felipemenezes098/ui-flx) | Hierarquia de listas, grupos, formulários e seleção. Nenhum código do site foi incorporado. | Registry MIT; restante do site AGPL-3.0. |
| [theSVG](https://github.com/GLINCKER/thesvg) | Avaliação de catálogo de símbolos e marcas futuras. Nenhum logo bancário adicionado para sugerir conexão inexistente. | Código/ícones de UI MIT; marcas têm direitos próprios. |
| [Glasscn](https://github.com/kostyniuk/glasscn-components) | Separação de navegação e conteúdo. Valores financeiros usam superfícies sólidas para manter leitura nos dois temas. | MIT. |
| [beUI](https://github.com/starc007/ui-components) | Seletores de cor, estados e feedback ligado à ação. Nenhum MCP ou serviço foi instalado. | MIT. |

Essas referências são majoritariamente React/shadcn/Motion. Não são dependências do APK. Ícones distribuídos junto ao preview têm a licença preservada na entrega.

## Critérios da revisão

- Conservar a identidade verde e a navegação conhecida, aplicando as referências na composição e nas interações.
- Cada grupo do dashboard leva ao módulo correspondente. Evitar indicadores sem contexto ou ação.
- Preservar as fórmulas: gasto por categoria inclui parcelas por competência; pagamento da fatura não repete consumo.
- Persistir aparência de categoria, cor de cartão e personalização do resumo, mantendo leitura dos backups anteriores.
- Identificar a demonstração no preview; sem credenciais, criação de tokens ou sincronização fictícia.
- Verificar responsividade, navegação, edição, reordenação, tema e erros de JavaScript no preview; registrar separadamente os limites de validação do APK.
