# Prévia interativa do Katto

[Abra a prévia pública atual do Katto](https://katto-preview.pages.dev/). Ela usa dados fictícios e oferece os temas claro e escuro.

## Categorias e próximas cobranças

Os três fluxos fazem parte da prévia principal. As edições usam o armazenamento local da prévia e os lançamentos são fictícios.

- Em **Resumo → Ver meus gastos**, as barras horizontais mostram as categorias da maior despesa à menor. Cada linha reúne ícone Keyline, valor e participação no total de despesas do mês. Selecione a linha para abrir o Extrato já filtrado pela categoria, no mesmo mês.
- Em **Planejar → Categorias → Regras de categorização**, abra a regra de Mercado da semana. Confira as correspondências e altere ou remova a regra. No Extrato, a correção individual tem prioridade sobre a regra geral.
- Em **Planejar → Assinaturas**, compare as datas de Pix e cartão. O Spotify abre a fatura correspondente. O Google One aparece apenas no mês do vencimento anual, com o custo contado na média mensal ao longo do ano.

O teste de navegador `preview/v7/category-study-qa.cjs` parte da prévia principal e cobre os três fluxos nos dois temas e a leitura de classificações salvas em versões anteriores.

O gráfico v7 adota a ordenação por gasto usada no [Copilot Money](https://help.copilot.money/en/articles/9504513-categories-tab-overview), o acesso aos lançamentos a partir das barras do [Monarch](https://help.monarch.com/hc/en-us/articles/21846787088916-Using-Reports) e a indicação explícita do período dos [relatórios do Actual Budget](https://actualbudget.com/docs/reports/custom-reports/). Cada barra representa uma fração do total, inclusive para categorias com menos de 1%.

## Executar localmente

Prepare a fonte original uma vez na raiz do repositório:

```bash
python3 preview/assets/fonts/fetch-fonts.py
```

Para abrir a revisão atual, execute `python3 -m http.server 8916 --bind 127.0.0.1 --directory preview` na raiz do repositório e acesse a [prévia local](http://127.0.0.1:8916/v7/).

Para consultar a revisão 0.3.0, abra a [galeria de seis telas](board.html) ou o [aplicativo navegável](index.html) diretamente em um navegador moderno, mantendo `styles.css` e `assets/` ao lado. As telas da galeria são interativas e cada uma oferece um link para exploração individual. O preview 0.3.0 não exige servidor, dependências JavaScript, Figma, conta ou conexão bancária. Funciona sem rede após preparar a fonte. Os binários Satoshi são locais e ignorados pelo Git; [origem e licença](assets/fonts/README.md) explicam o download oficial sem modificação.

Na galeria, o atalho flutuante de adicionar fica oculto para manter os links das telas livres; ele continua disponível no aplicativo individual.

A prévia apresenta a proposta visual com **dados fictícios identificados como demonstração**. Não é uma execução do APK e não substitui a validação em Android.

## Interações

- Navegar entre Resumo, Extrato, Agenda e Planejar, além de Cartões, Categorias, Gráficos, Editar resumo e demais exemplos auxiliares.
- Alternar tema claro/escuro, ocultar valores e selecionar outubro, novembro ou dezembro de 2026. Cada mês usa uma fixture própria derivada do mesmo conjunto; os cálculos e as legendas mudam juntos. São cenários mensais independentes, sem carregar saldo anterior. A compra parcelada mantém R$ 845,60 por parcela: outubro mostra 1/6, novembro 2/6 e dezembro 3/6, com 6/5/4 parcelas pendentes incluindo a atual.
- Consultar receitas, despesas e pendentes no extrato, buscar descrição e abrir os detalhes de um lançamento.
- Adicionar receita/despesa fictícia com data, categoria, valor e liquidação; o lançamento altera os totais e gráficos da demonstração.
- Selecionar uma categoria no gráfico circular para atualizar o valor central e a participação.
- Criar/editar categorias: nome, grupo, ícone e cor da paleta. Selecionar categorias por grupo na visão inspirada em Cleo altera as opções dos próximos lançamentos sem apagar o histórico. Os lançamentos preservam o ID da categoria.
- Reordenar categorias ou blocos do resumo pelas alças de arrastar (mouse ou toque) e por botões de mover para cima/baixo. Ocultar/mostrar blocos do resumo sem alterar valores financeiros.
- Personalizar nome e aparência do cartão por modelos de cor.
- Exportar as escolhas da demonstração em JSON. Esse formato é identificado como `katto-design-demo` e não é um backup do aplicativo Android.
- Restaurar o estado inicial por confirmação contextual.

As escolhas de aparência, categorias, organização e lançamentos adicionados ficam no `localStorage` do navegador, na chave `katto-preview-v3`. Navegadores privados podem impedir a persistência; a interação continua funcionando na sessão.

## Dados e limites

Todos os valores são representados em centavos inteiros. Receitas, despesas, compromissos e gráficos são derivados do mesmo conjunto de exemplos; o pagamento de fatura não é adicionado como nova despesa. As colunas de saldo negativo são desenhadas abaixo de uma linha de zero explícita. A fixture contém caixa agregado único, uma compra de cartão, duas reservas e uma posição manual de investimento. As reservas e o investimento representam patrimônio anterior informado; não são somados às receitas do mês.

O calendário mostra compromissos e o dia selecionado. Lembretes de vencimento, operações reais de fatura, backup do SQLite, cofrinhos e investimentos pertencem ao aplicativo Android; esta prévia ilustra esses módulos sem executar transações reais. Open Finance aparece explicitamente indisponível.

O layout responde a larguras de 320 a 1440 px. Controles usam HTML semântico, rótulos acessíveis, foco visível, `dialog` nativo com Escape e retorno de foco, alternativas por botão para arrastar e respeito a `prefers-reduced-motion`. A comprovação da renderização e das interações deve ser registrada no relatório de validação do projeto.

## Decisões visuais

- Somente Teal Green `#04704E`, Barley White `#FFF3C3`, Mercury `#DEE9E3` e Firefly `#032F32`, em ambos os temas. Os HEX da prancha prevalecem sobre o RGB divergente de Teal Green.
- Satoshi local original, com pesos e hierarquia coerentes com a prancha.
- A referência de dashboard orienta o gráfico de evolução e a seção agrupada de dinheiro. Não há indicação fictícia de sincronização.
- Categorias usam emblemas vetoriais da paleta; padrões, ícones e rótulos permitem distinguir mais categorias sem novas cores. Reordenação tem alças e botões; cartão tem modelos de aparência; gráfico circular segmentado possui legenda selecionável e valores equivalentes.
- Espaçamentos de layout reutilizam 4, 8, 16, 24, 32, 48 e 64 px.
- Sem anúncios, afiliados, marcas copiadas ou dependências promocionais.

## Reproduzir a verificação do preview

Para testar a v7, mantenha o servidor local acima aberto. Em outro terminal, a partir da raiz do projeto, execute:

```bash
python3 preview/assets/fonts/fetch-fonts.py
cd preview
pnpm install --frozen-lockfile --ignore-scripts
pnpm exec playwright install chromium --only-shell
pnpm test
```

O comando roda as mesmas suítes v7 do GitHub Actions para tipografia e fluxos em claro e escuro. O QA histórico continua disponível com `node qa.cjs` após preparar a fonte Satoshi.

Da raiz do projeto, `python3 -B -m unittest discover -s preview -p 'test_pages_*.py'` simula o rollback sem Cloudflare, GitHub ou credenciais. No Actions, a verificação pública tem prazo de 90 segundos. Se ela falhar ou a publicação retornar um erro, a recuperação confere a versão ativa antes de restaurar a anterior. Se o estado da publicação continuar indefinido, a execução sinaliza o erro para conferência no Pages.

Para conferir a ancoragem dos controles, sirva esta pasta com `python3 -m http.server 8916` e execute `node v7/layout-anchors-qa.cjs` em outro terminal. O teste usa Playwright e as dependências de `cloud/`, mede deslocamentos com e sem movimento reduzido e usa respostas sintéticas para login e conexão bancária. O limite é 1 px por eixo.
