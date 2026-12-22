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

- A mola de resposta (520/30) dá retorno à pressão. Botões, chips e abas usam escala visual de 0,96. Em Cofrinhos, a pílula acompanha a página.
- A mola de pouso (90/15) controla o preenchimento da meta. O odômetro usa a mola criticamente amortecida de centavos e desloca os dígitos que mudam pela altura da linha. Se houver outra atualização antes do fim, a rolagem parte do quadro corrente, incluindo o deslocamento parcial. A semântica informa o valor final desde a atualização.
- A mola de painel (120/24) controla a faixa do mês, o cálculo explicável, os avisos e o cadastro de cartão. O cálculo continua abrindo abaixo do controle. O painel acompanha o dedo e o fundo escurece com a folha.
- Ao ocultar saldos no Resumo, a máscara substitui o valor no primeiro quadro. A mola de resposta anima só a revelação explícita. A semântica reflete a escolha imediatamente e, com movimento reduzido, a revelação também é instantânea.
- No Android 13 ou posterior, o Katto desativa a captura da miniatura em Recentes. Os prints com a tela aberta continuam disponíveis.
- Os blocos personalizáveis do Resumo entram juntos com um deslocamento de 8 dp e uma transição curta de opacidade. Ao sair de Personalizar, blocos ativados expandem e aparecem, enquanto blocos ocultados recolhem e desaparecem. A mola de resposta acompanha trocas rápidas e a escala zero aplica a mudança imediatamente.
- Com a escala de animações do Android em zero, os controles chegam ao estado final imediatamente. Os indicadores indeterminados viram uma faixa estática ou texto. Arrastar e deslizar manualmente continuam disponíveis.

## Auditoria de movimento D1–D8 — decisões e cobertura

- **D1 — folhas, diálogos e avisos Material 3:** a versão 1.3.1 não expõe `AnimationSpec` em `ModalBottomSheet`, `rememberModalBottomSheetState`, `AlertDialog` ou `SnackbarHost`. Mantemos as transições Compose da biblioteca, incluindo gestos, áreas seguras e duração acessível do aviso. O `WindowRecomposer` encerra animações Compose quando `ANIMATOR_DURATION_SCALE` é zero. `KattoDialogMotionOwner` desativa a animação da janela durante a abertura e o descarte. Se o usuário voltar a habilitar animações enquanto a janela estiver aberta, o componente restaura a configuração original.
- **D2/D3 — saldo animado:** uma mola criticamente amortecida de rigidez 360 interpola a posição em centavos e assenta antes de 400 ms na escala padrão. Cada quadro deriva da mesma função do tempo. Os dígitos que mudam entre dois centavos adjacentes entram e saem por uma linha tipográfica, recortados dentro da própria coluna. Os dois valores ficam no intervalo da transição, inclusive na passagem por zero. A largura tabular reserva o maior extremo e o leitor de tela recebe o valor final. Com animações desativadas, o odômetro apresenta o destino no primeiro quadro.
- **D4 — escalas intermediárias:** a escala zero é a garantia de redução de movimento do Katto. Valores positivos personalizados têm efeitos que variam por componente. O relógio do odômetro reage a 0,5×, 2× e 10× da escala do animador. As demais animações Compose usam o `MotionDurationScale` do `WindowRecomposer` do Android. Aplicar esse mesmo fator nos `MotionTokens` duplicaria o efeito.
- **D5 — escala do sistema:** `rememberAndroidMotionScale` observa `ANIMATOR_DURATION_SCALE`, `WINDOW_ANIMATION_SCALE` e `TRANSITION_ANIMATION_SCALE`. Se qualquer uma estiver em zero, os movimentos próprios do Katto ficam desativados. As duas escalas de janela e transição controlam janelas e atividades do Android. Por si só, elas não controlam o relógio interno do Compose nem o movimento da folha do Material 3, cuja API segue a escala do animador.
- **D6 — carregamento sem movimento:** com escala efetiva zero, a barra estática continua indeterminada por semântica e recebe o rótulo visível “Carregando…”, igual ao indicador circular.
- **D7 — pílula e pager:** `KattoTabs` recebe a posição fracionária do pager, mantendo o indicador alinhado durante o arrasto e a troca por toque. Enquanto a página se desloca, a pílula usa a superfície tingida com rótulos em contraste; ao assentar, recupera a cor de marca. A troca por toque ou por atualização externa usa a mola de resposta (520/30) no pager. Com movimento reduzido, essas trocas vão direto ao destino, e o arrasto manual ainda move a pílula junto da página.
- **D8 — regressão automatizada:** `OdometerMotionTest` cobre interpolação determinística, monotonicidade e limite entre valores de subida/descida, cruzamento de zero, transição de magnitude, retarget no valor amostrado, escalas 0,5×/2×/10×/0, três settings, redução de movimento, renderização do composable em claro/escuro e nas quatro paletas e presença visual do rótulo de carregamento sem movimento nos dois temas. A escala de janela/transição isolada é validada no cálculo do estado efetivo; o movimento interno do painel Material 3 ainda requer confirmação visual em aparelho/emulador para esses dois controles isolados.

As capturas de regressão em Brasa incluem a mudança de agrupamento de R$ 999,99 para R$ 1.000,00 e a passagem de um saldo positivo para um negativo. Em cada tema, o teste compara o quadro de 120 ms ao revisitá-lo depois de 400 ms, verifica que o destino já é anunciado ao leitor de tela e confere a equivalência entre o quadro final e o primeiro quadro com movimento reduzido. Os valores são fictícios.

Referência do comportamento de escala usado pelo Compose Android: [`WindowRecomposer.android.kt`](https://android.googlesource.com/platform/frameworks/support/+/43b330d837844ba17561114047cf6e39a5f6071b/compose/ui/ui/src/androidMain/kotlin/androidx/compose/ui/platform/WindowRecomposer.android.kt). O teste Robolectric cobre composição e renderização; não equivale a confirmação de movimento em aparelho físico.
