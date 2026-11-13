# Sistema visual Katto — revisão 0.2

Aplicativo pessoal de operação financeira. A revisão usa os seis anexos do usuário e as bibliotecas registradas na [revisão das referências](docs/design/review-v2.md). O preview interativo substitui o fluxo Figma a pedido do usuário.

## Identidade e tokens

- Verde floresta `#235A43`, fundo claro `#F5F6F3`, texto `#1D2923`, superfícies claras e tema escuro próprio.
- Lavanda, menta, coral e pêssego identificam categorias e modelos de cartão; ícones e rótulos acompanham a cor.
- Tipografia nativa Material no Android; fonte de sistema no preview. Valores financeiros legíveis, sem fonte ornamental.
- Espaçamento: 4/8/16/24/32/48/64 dp ou px, pelos tokens `Space` e `--space-1` a `--space-7`. Raios e dimensões de gráficos são tokens de forma/tamanho.

## Superfícies

- Resumo: saldo realizado, previsão com horizonte explícito, evolução dos gastos, contas e patrimônio, próximos compromissos e categorias. Ordem e visibilidade dos blocos são personalizáveis; saldo e previsão permanecem disponíveis.
- Reordenação: alça de arrastar, feedback de gesto e botões de mover para cima/baixo. A ordem persiste e não depende somente de gesto.
- Categorias: ícone em círculo colorido, grupos e editor de nome, ícone, cor e grupo. A aparência não altera o ID nem o histórico.
- Cartões: cor escolhida, nome, fatura e vencimento; modelos por cor com seleção explícita. Sem números sensíveis ou marcas de bancos não conectados.
- Gráficos: evolução com eixo temporal, barras do mês e anel segmentado com legenda de valores e porcentagens; selecionar categoria altera o destaque. Sem dados, orientar o cadastro.
- Navegação: Resumo, Extrato, Agenda, Planejar. Formulários, teclado, Back, notificações e arquivos seguem Android/Material 3.

## Movimento, acessibilidade e evidência

Feedback breve de pressão, expansão e seleção inspirado em EaseUI/Arc/beUI; sem pulsação contínua. Honrar redução de movimento e escala do sistema. Usar ações nativas de 48 dp, rótulos em ícones e alternativa textual para gráficos. Preservar foco e Escape/Back em diálogos.

O preview usa dados fictícios identificados como demonstração, não acessa banco Android ou Pluggy e não é captura do APK. A [validação](docs/validation-v2.md) separa inspeção do preview de testes Android. O Figma anterior permanece somente como histórico.
