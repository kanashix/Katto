# Movimento do Katto

Referência de implementação para Android, web e previews. Esta é uma proposta para o Katto, informada pelas duas análises de vídeo em [docs/design/motion-v6.md](docs/design/motion-v6.md). Valores abaixo são **decisões de projeto**, não medições precisas dos vídeos.

## Princípios

1. A animação deve explicar origem, destino ou estado da ação: abrir um detalhe a partir da linha, confirmar uma seleção ou mostrar que um item mudou de posição.
2. Dinheiro, datas e status permanecem legíveis. Não usar blur, contagem animada ou efeitos que escondam valores financeiros durante a leitura. O resultado não depende da animação terminar.
3. Nas listas, preservar posição e identidade da transação. Nunca animar dados fictícios como se fossem saldo real. Carregamento, falha e cópia desatualizada têm texto explícito; não usar movimento infinito como único indicador.
4. Manter a paleta aprovada, os temas claro/escuro e os espaçamentos `4/8/16/24/32/48/64` px ou dp. Movimento não substitui rótulos, foco, forma ou contraste.

## Tokens propostos

| Token | Valor | Uso |
| --- | --- | --- |
| `motion.duration.instant` | 0 ms | Movimento reduzido e mudanças que não devem atrasar informação |
| `motion.duration.fast` | 120 ms | Pressão, foco e seleção simples |
| `motion.duration.standard` | 180 ms | Abas, filtros e alternância de tema |
| `motion.duration.enter` | 220 ms | Entrada de diálogo ou painel |
| `motion.duration.exit` | 160 ms | Fechamento de diálogo ou painel |
| `motion.easing.standard` | cubic-bezier(0.2, 0, 0, 1) | Mudanças de estado comuns |
| `motion.distance.enter` | 8 px / 8 dp | Deslocamento máximo de entrada de painel |
| `motion.distance.reorder` | distância real entre posições | O item acompanha o dedo; os demais cedem lugar |

Os valores são um ponto de partida, sujeitos a teste em aparelho. Evite atrasos encadeados e overshoot. Não reproduza trajetórias ou imagens das fontes como ativos do produto.

## Padrões reutilizáveis

- **Abrir/fechar categoria ou detalhe:** estado inicial estável → fundo de foco e painel aparecem em conjunto → foco vai ao título/primeiro controle. Na saída, voltar o foco à ação de origem. Se uma solicitação falhar, conservar dados e mostrar mensagem com nova tentativa.
- **Selecionar categoria ou filtro:** a escolha e o resultado mudam juntos; indicador visual, texto e semântica acompanham o novo estado. Não depender somente de cor.
- **Reordenar blocos:** item elevado sob controle do usuário; irmãos se deslocam para abrir espaço. Fornecer botões de mover para cima/baixo e anunciar a nova posição. Cancelar restaura a ordem anterior; salvar só confirma após persistência.
- **Atualizar extrato:** indicador discreto enquanto há pedido real, última atualização visível e cópia anterior mantida em falha. Novos itens não devem mudar o scroll inesperadamente. Mudanças de dados aparecem sem falsear a origem.
- **Tema claro/escuro:** preferir troca imediata ou transição curta entre tokens; o texto deve manter contraste durante todo o processo. Persistir escolha explícita e respeitar padrão do sistema quando selecionado.
- **Cartões e formulários:** título fica junto da descrição e demais informações relacionadas. Usar proximidade e grupos consistentes antes de adicionar movimento; separar controles de ação do conteúdo.

## Acessibilidade e teste

- Android: a máscara de privacidade do Resumo substitui o saldo no mesmo quadro em que é ativada. O valor anterior sai da renderização e da árvore de acessibilidade sem transição de saída.
- Android: o foco de teclado e D-pad recebe um anel de 2 dp com contorno contrastante, desenhado sem animação nem alteração de tamanho. Entradas de texto mantêm a indicação de edição do Material.
- Web: usar `prefers-reduced-motion: reduce` para reduzir transições e animações ao estado final sem deslocamento; não usar rolagem suave obrigatória.
- Android: respeitar escala de animação e configurações do sistema; a ação funciona com animações desativadas. Confirmar TalkBack, foco ao fechar modais e alvos de toque adequados.
- Testar 320/360/390 dp, texto ampliado, tema escuro, teclado, troca rápida de telas e resposta lenta. Layout não deve saltar quando o conteúdo cresce. Pausar/remover movimento repetitivo e não animar seleção se o usuário não a acionou.
- Para análise visual, extrair quadros com FFmpeg e marcar tempos. Conferir que o arquivo baixado é a fonte correta; registrar comandos, FPS e limites de amostragem. Nunca estimar curvas ou duração exatas por duas imagens isoladas.

## Revisão web 07 — EaseUI

Aplicação somente em `preview/v7/`, sem alterar o contrato nativo ou o Figma histórico. Fonte: [EaseUI](https://github.com/rjcuff/easeui/tree/8292b45cc31d17b824d1caed6867b8f60428822a), componentes e licença em `preview/easeui/`.

- Expandable Tabs: rótulo selecionado expande com largura/opacity e indicador compartilhado, spring de layout 220 ms, bounce zero; IDs de layout exclusivos por instância. Estado controlado pela navegação da demonstração.
- Tabs: indicador do filtro desliza em 200 ms com `cubic-bezier(.23,1,.32,1)`. Setas/Home/End movem foco e selecionam; manter o host React e restaurar foco ao atualizar o extrato.
- Aparência nas configurações: revelação circular de 400 ms a partir do seletor usa View Transitions quando disponível. Impedir transições concorrentes e limpar o estado ao concluir ou falhar. Sem API ou com movimento reduzido, atualizar o tema diretamente.
- Em `prefers-reduced-motion: reduce`, os componentes usam duração zero, a revelação não roda e a informação permanece imediata. O estado final não depende da animação.
- Alvos novos têm no mínimo 48 px. Espaçamento dos componentes segue tokens globais; valores de tempo acima são as exceções específicas dos componentes EaseUI, centralizadas no módulo React/CSS e verificadas no build.

## Metas — versão 0.9.0

As barras anexadas (`project-card`, `goal-bar`, `install`) orientam a apresentação horizontal e o agrupamento de objetivo, prazo e progresso. Seus scripts não são executados nem distribuídos. O Katto usa a identidade existente, sem brilhos, laços de instalação ou incrementos fictícios.

A barra mostra saldo/alvo com limite visual de 100%; texto percentual e valores mudam imediatamente. No Android o preenchimento usa `animateFloatAsState` com duração de 220 ms ao mudar o saldo e acompanha a escala do sistema, inclusive zero. Na web, a transição termina diretamente com `prefers-reduced-motion: reduce`. Estados vencido, concluído e sem prazo continuam legíveis sem movimento. A semântica informa o progresso real e o nome da meta.

## Calendário e exclusão — 0.10.0

O calendário e a confirmação usam diálogos Material3, respeitando o movimento do sistema. Cancelar conserva o estado e o foco retorna ao contexto anterior. A exclusão não usa saída animada que esconda valores: só retira o objetivo depois de confirmar a gravação. O preview restaura foco ao abrir a confirmação e ao encerrar a operação.

## Extrato, Cofrinhos e Open Finance — 0.15.0

As abas têm larguras fixas e alvo mínimo de 48 dp. O indicador do Extrato e da revisão bancária desliza com o token padrão (180 ms) e respeita a escala de duração do Android. A pílula de Reservas e Metas troca de posição junto com o texto para preservar o contraste durante a seleção. A lista e os textos de status mudam imediatamente.

## Calendário, formulários e feedback — 0.23.0

O calendário mantém a confirmação explícita e devolve o foco ao controle de data ao fechar. A validação local mostra a mensagem junto ao campo e solicita que ele fique visível. Open Finance anuncia as etapas reais de sincronização com o indicador indeterminado do sistema. A seleção de dia altera a leitura abaixo do gráfico sem animar valores. Cofrinhos mantém o movimento da barra existente e confirma o aporte após a gravação.


## Notificações de duplicatas — Android 0.28.0

A confirmação aparece abaixo do título ao salvar a decisão. A entrada usa opacidade e deslocamento vertical de 8 dp em 220 ms, com a curva padrão do Katto no deslocamento. O Compose respeita a escala de duração de animações do Android. O título e os dados do Extrato não são animados. Desfazer restaura a decisão mais recente, enquanto o aviso estiver disponível. Se os lançamentos ou a categoria já mudaram, o app informa a situação e mantém os dados atuais. Referência de decisão reversível: [Slack no acervo 60fps](https://60fps.design/shots/slack-swipe-cards-to-read-unread-interaction).


## Extrato e status bancário — 0.34.0

O Extrato apresenta os lançamentos agrupados por data. O status bancário e o botão Atualizar dividem uma faixa compacta. O texto de status é anunciado na mudança de estado e o horário permanece disponível durante a consulta ou após uma falha. A atualização visual é imediata, como nas abas existentes.

## Transições no Android 0.43.0

Cofrinhos usa um paginador horizontal em Reservas e Metas. As abas continuam acionáveis por toque e cada página conserva a posição da lista. A folha de cadastro de cartão desliza em 250 ms. Ao arrastar pelo cabeçalho, o fundo clareia na proporção da altura deslocada e recupera o escurecimento junto da folha no retorno. O cálculo do saldo previsto expande em 180 ms e recolhe em 120 ms abaixo do saldo, com o ícone fixo. A escala de animação zero do Android leva as transições ao estado final sem deslocamento automático.

## Painéis e tema no Android 0.45.1

No cadastro de cartão, a área segura limita o painel e fixa as ações acima do teclado ou da barra do Android. Só o corpo do formulário rola. Nos outros formulários, o painel Material 3 compensa o teclado e o conteúdo rolável usa até 80% da altura disponível. Opções de formulário reservam o espaço da marca de seleção para manter os controles no lugar. A troca de tema é imediata e usa o mesmo fundo no cabeçalho, na página e ao redor da navegação.

## Android — Núcleo, Fase 2

Agenda e Notificações usam crossfade quando se alterna entre essas duas páginas, com a mola de painel do Núcleo (rigidez 120, amortecimento 24). Em Cofrinhos, a barra da meta preserva a largura e anima só a escala horizontal do preenchimento. O texto e o valor acessível acompanham o progresso real. Ambas as transições respeitam a escala de animação do Android.

## Android — Núcleo, Fase 3

- A mola de resposta (520/30) dá retorno à pressão. Botões, chips e abas usam escala visual de 0,96. A pílula selecionada muda junto com o texto para manter o contraste.
- A mola de pouso (90/15) move os dígitos tabulares dos saldos do Resumo e o preenchimento da meta. Cada coluna do odômetro recebe sua posição de renderAt(t) e parte do quadro corrente se o valor mudar durante a animação. Mudanças de sinal ou de quantidade de dígitos usam crossfade. A semântica informa o valor final desde a atualização.
- A mola de painel (120/24) controla a faixa do mês, o cálculo explicável, os avisos e o cadastro de cartão. O cálculo continua abrindo abaixo do controle. O painel acompanha o dedo e o fundo escurece com a folha.
- Com a escala de animações do Android em zero, os controles chegam ao estado final imediatamente. Os indicadores indeterminados viram uma faixa estática ou texto. Arrastar e deslizar manualmente continuam disponíveis.
