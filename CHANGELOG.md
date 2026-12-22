# Changelog

## 0.48.7 — Revisão do Resumo e da publicação

- O gráfico de gastos por categoria usa barras horizontais e abre o Extrato filtrado no mesmo mês.
- O editor do Resumo sinaliza a gravação e desabilita os controles até concluir. Em tela estreita ou com texto ampliado, Personalizar fica abaixo do título.
- O portal do Open Finance indica falha de cancelamento e permite repetir a tentativa. Uma autorização já concluída mantém a conexão.
- A prévia limita a verificação pública a 90 segundos e confere a versão ativa antes de restaurar. O teste padrão cobre a v7 em claro e escuro.
- O guia visual descreve os temas, a fonte Figtree e os componentes atuais. A arte do Google One usa o vetor, sem o PNG antigo.

- A navegação por teclado da prévia pode ir direto ao conteúdo.
- No Android, ocultar os saldos no Resumo coloca a máscara no primeiro quadro. No Android 13 ou posterior, Recentes usa uma miniatura sem o conteúdo financeiro.
- Os blocos personalizáveis do Resumo animam a entrada e a saída ao mostrar ou ocultar um bloco.
- No Android, o conteúdo se adapta à largura útil da janela, a navegação vai para a lateral em janelas largas e baixas e os valores ganham mais espaço em telas compactas ou com texto ampliado.

## 0.48.6 — Ajustes do Núcleo no Android

- A correção B1 faz cartões e categorias usarem os tons do tema Núcleo. As escolhas de cor existentes e os backups mantêm a mesma aparência.
- Os passos A a E alinham bordas, raios e estados aos tokens do Núcleo e preservam as cores de Original claro. Extrato identifica o mês filtrado, Cartões indica que a capa abre os detalhes e Agenda distingue os dias da semana e os compromissos pendentes.
- Os saldos e o progresso das metas usam as animações do Núcleo e respeitam a redução de movimento. A documentação registra o contraste, a tipografia e os estados atuais do Resumo.

## 0.48.5 — Visibilidade dos saldos no Android

- A correção A5 adiciona ao Resumo um botão para ocultar ou mostrar os saldos, inclusive no cálculo do saldo previsto e em Seu dinheiro. A escolha fica salva no aparelho.

## 0.48.4 — Indicador do saldo previsto no Android

- A correção A4 adiciona um chevron ao saldo previsto do Resumo. Ele aponta para baixo quando o cálculo está fechado e para cima quando está aberto.

## 0.48.3 — Foco por teclado e D-pad no Android

- A correção A3 destaca o controle com foco com um anel de 2 dp, sem alterar suas dimensões. Campos de texto mantêm o contorno nativo de foco para preservar a legibilidade do rótulo e da ajuda.

## 0.48.2 — Áreas de toque no Extrato Android

- A correção A2 garante áreas de toque de pelo menos 48 × 48 dp nos botões e chips do Extrato, mantendo o tamanho visual dos controles.

## 0.48.1 — Cor dos erros no Android

- A correção A1 usa `#F485A4` para distinguir os erros das ações principais no tema escuro. A Original preserva a cor de marca `#EE8A7D`. A diferença em Original escuro passou de 0,88 para 22,71 ΔE (CIE76).

## 0.48.0 — Núcleo no Android

- Android aplica as molas do Núcleo e respeita movimento reduzido nos saldos do Resumo, nas transições e nos controles. O contraste de ação foi conferido nas oito combinações de paleta e modo e corrigido no estado pressionado de Maré escuro.
- O Resumo mostra os saldos previsto e bancário lado a lado. A legenda do gráfico abre o Extrato filtrado no mesmo mês. Cartões mostram o ciclo e a parcela na mesma linha usada pelo Extrato.
- Agenda, avisos e configurações adotam os componentes do tema. Capas usam tons da aparência selecionada com as mesmas preferências salvas. Assinaturas mantêm os logos coloridos e informam a forma de pagamento e o custo anual.

## 0.47.0 — gastos por categoria no Android

- O Resumo mostra barras em ordem de gasto, com o ícone, o valor e a participação de cada categoria. O comprimento de cada barra representa sua parcela do total do mês.
- Tocar na linha abre o Extrato com a categoria selecionada, no mesmo mês. **Ver todas as despesas** abre o conjunto de lançamentos contabilizados no gráfico.

## 0.46.3 — sincronização no Extrato Android

- A faixa do Extrato bancário mostra **Atualizado**, **Atualizando…** e **Falha ao atualizar** com texto e ícones Keyline. A última cópia verificada continua visível durante a tentativa e após uma falha.
- Os horários por conexão e o aviso de sincronização parcial continuam disponíveis.

## 0.46.2 — Keyline em Categorias e Extrato

- O Android adota o Keyline Stroke Rounded em Categorias e Extrato. Os ícones de categoria usam fundos neutros e o destaque do tema identifica seleções e ações principais.
- As linhas do Extrato preservam o alinhamento e os logos de assinatura nas cores das marcas, incluindo o Google One com fundo transparente.

## 0.46.1 — regras e conexão bancária

- No editor de regras, o rótulo **Atual** indica a categoria salva e os ícones têm mais espaço ao lado do seletor.
- O catálogo Android passa de 34 para 46 marcas e exibe o símbolo multicolorido do Google One com fundo transparente.
- A edição de uma regra preserva a seleção se a gravação falhar. Exportar backup indica a operação em andamento, e Voltar em Open Finance retorna a Dados e privacidade.
- Movimentações de investimentos aceitam títulos longos já presentes nas posições.
- O portal do Open Finance limita o tempo de inicialização da Pluggy e mantém a mensagem de retorno visível. A desconexão continua pendente até o provedor confirmar a remoção.

## 0.46.0 — categorias e próximas cobranças

- No Resumo, permite selecionar fatias ou itens da legenda, alternar valores e percentuais e abrir os lançamentos no Extrato com o filtro aplicado.
- Em Categorias, permite consultar, editar e remover regras bancárias, preservando classificações individuais e conciliações.
- Em Assinaturas, mostra a próxima cobrança por serviço, com data, forma de pagamento e logotipo quando disponível.
- Registra a [auditoria de ícones, cor e navegação das referências de 6 de dezembro](docs/design/auditoria-categorias-2026-12-06.md).

## 0.45.2 — ícones do Extrato

- Centraliza verticalmente os ícones Solar Linear e os logos de marca em cada lançamento, inclusive quando a descrição ocupa várias linhas.

## 0.45.1 — áreas do sistema no cadastro de cartão

- Faz a janela inteira do cadastro receber a área ocupada pelo teclado e pelas barras do Android, para que o rodapé possa se posicionar acima delas.

## 0.45.0 — formulários, Extrato e temas

- Mantém Salvar e Cancelar no rodapé do cadastro de cartão, acima do teclado e da navegação. Os campos rolam dentro do painel.
- Usa uma única compensação para o teclado nos painéis de formulário e destaca as opções selecionadas com preenchimento e marca de seleção.
- Alinha as cores do cabeçalho, do fundo e da navegação ao tema escolhido.
- Mostra ícones Solar Linear por tipo de lançamento e usa os logos locais para serviços reconhecidos, como Google One e Spotify.

## 0.44.0 — correções da auditoria Smugan

- Permite excluir investimentos sem lançamentos e arquivar ou reativar posições com histórico. Arquivados ficam em uma seção própria e saem do patrimônio ativo.
- Mostra orientações em português quando a leitura, gravação ou restauração de um backup falha.
- No código do Worker, uma falha da fila de webhooks deixa de impedir a recuperação de desconexões e a limpeza de sessões.

## 0.43.1 — revisão de interface

- Anuncia falhas gerais de formulário pelo TalkBack e simplifica o estado vazio do Extrato com filtros.
- Mostra a versão instalada em Dados e privacidade e remove o atalho redundante da tela.
- Na prévia web, identifica a simulação do Open Finance antes de solicitar dados fictícios.

## 0.43.0 — transições no Android

- Adiciona gesto lateral entre Reservas e Metas e conserva a rolagem de cada aba.
- Sincroniza o escurecimento com o arrasto do cadastro de cartão.
- Expande e recolhe o cálculo do saldo previsto abaixo do valor, com o ícone fixo.

## Prévia web v7

- Move a escolha de tema para as configurações e abre o detalhamento do saldo previsto pelo ícone ao lado do valor.

## 0.42.0 — cabeçalho e saldo previsto

- Mantém a troca de tema em Configurações → Aparência e move o cálculo do saldo previsto para o ícone de informação ao lado do valor.

## 0.41.0 — acesso ao Open Finance com Google

- Adiciona Entrar com Google na página de autorização do aparelho, com e-mail e senha como alternativa. Conexões existentes continuam vinculadas ao mesmo e-mail autorizado.

## 0.40.0 — conciliação, sincronização e aparência

- Distingue cobranças de assinaturas por Pix e por cartão ao conciliar o Extrato.
- Preserva vencimentos ao restaurar backups atuais e aplica o reparo dos parcelamentos apenas aos formatos antigos.
- Considera pagamentos bancários conciliados na Agenda e nos lembretes.
- Atualiza instituições separadamente e indica quando a sincronização foi parcial.
- Preserva categorias e decisões de duplicatas durante ausências temporárias de transações. Desconectar remove os metadados da instituição.
- Adiciona Brasa, Maré e Musgo às Configurações e melhora o contraste da paleta Original. A paleta e o modo claro ou escuro podem ser escolhidos separadamente.

## 0.39.0 — compras feitas no dia do fechamento

- Compras feitas no dia do fechamento entram no próximo ciclo. O cadastro mostra o primeiro vencimento antes de salvar.
- Corrige parcelamentos anteriores quando as datas correspondem à regra antiga e nenhuma fatura afetada tem pagamento registrado.

## 0.38.0 — Gastos pessoais e formas de pagamento de assinaturas

- Adiciona Gastos pessoais à lista existente e desenhos próprios para Estudos, Café, Pets, Lazer e Outros.
- Separa assinaturas por Cartão e Pix. Assinaturas antigas aguardam classificação e podem ser atualizadas sem recriar lançamentos.

## 0.37.0 — gerenciamento de parcelas e cartões

- Remove o limite do cadastro e dos detalhes do cartão e prioriza a lista de parcelas da fatura.
- Permite editar e excluir parcelas manuais de faturas sem pagamento registrado.
- Exclui cartões vazios e arquiva cartões com histórico, preservando faturas e pagamentos.

## 0.36.0 — área segura da navegação e sincronização bancária

- Respeita a área reservada à navegação do Android por gestos ou botões.
- Distingue a sincronização da cópia no aparelho da data dos dados recebidos do banco.

## 0.35.0 — importação OFX em Dados e privacidade

- Move a ação de importar OFX do Extrato para Dados e privacidade. Ao concluir a revisão, o app abre o Extrato no mês do lançamento importado mais recente.

## 0.34.0 — Extrato mais direto e saldo bancário no Resumo

- Remove o gráfico diário do Extrato. Os lançamentos continuam agrupados por data, com a escolha do dia em Filtros.
- Compacta o status bancário e coloca a ação de atualização na mesma linha. Horário, falhas e detalhes por conexão continuam disponíveis.
- Mostra o saldo bancário no início do Resumo, em um cartão próprio logo abaixo do caixa manual.

## Serviço Open Finance

- Permite vincular administrativamente uma conexão pessoal existente do MeuPluggy à conta Katto autorizada. O desligamento remove o vínculo no Katto e preserva a conexão original na Pluggy.

## 0.33.0 — extrato local e previsões

- Importa OFX em reais no aparelho com revisão de linhas e categorias antes de salvar. A reimportação preserva lançamentos distintos de mesmo valor.
- Mostra a conta do saldo projetado e abre os lançamentos previstos. A fatura paga deixa a previsão. Se o pagamento já veio do OFX, é possível usar o débito existente.
- Mostra custo anual e média mensal de assinaturas. Cobranças anuais entram no mês do vencimento.
- Exibe filtros no Extrato, com remoção individual, e a última atualização bancária confirmada, com estados textuais de sincronização.

## 0.32.0 — cabeçalho de Planejar

- Aproxima o primeiro grupo do cabeçalho de Planejar no Android e na prévia web, preservando as linhas e os separadores.

## 0.31.0 — grupos de Planejar

- Reduz o espaço entre os grupos de Planejar no Android e na prévia web, mantendo a altura das linhas e a separação visual.

## 0.30.0 — linhas compactas em Planejar

- As linhas de Planejar ocupam menos espaço no Android e na prévia web, com os mesmos títulos, ícones e grupos.

## 0.29.0 — menu Planejar

- Os atalhos de Planejar exibem apenas os títulos no Android e na prévia web.

## 0.28.0 — revisão de duplicatas e SVGs

- Valores de duplicatas se alinham à direita e usam dígitos tabulares. Em telas estreitas ou com texto ampliado, ficam abaixo dos detalhes.
- A confirmação explica o efeito no Extrato. Desfazer restaura a decisão anterior e preserva alterações bancárias posteriores.
- Os SVGs de sino e Reserva foram compactados com a mesma versão do SVGO usada pelo SVGOMG, preservando a renderização. O logo da Netflix já estava compacto.

## 0.27.0 — notificações de duplicatas

- O sino abre a comparação entre movimentos do Open Finance e lançamentos manuais que podem representar a mesma operação.
- Confirmar faz o Extrato mostrar uma linha e preserva os dois registros de origem. Manter os dois guarda a decisão para as próximas sincronizações.
- As conciliações automáticas também aparecem nessa tela e podem ser confirmadas ou separadas.

## 0.26.0 — parcelas e conciliação no Open Finance

- Cartões e Extrato mostram a parcela atual, as restantes e o mês estimado da última cobrança quando o banco fornece os dados.
- Recebimentos identificados como salário aparecem no Extrato e em Recorrências. O app só mostra pagamentos confirmados nessa seção.
- A conciliação automática reúne movimentos do banco e registros manuais com uma correspondência única. Etiquetas como aluguel, internet e plano de celular ajudam a reconhecer recorrências. Possíveis duplicatas sem identificação segura continuam disponíveis para revisão.

## 0.25.0 — centavos na digitação

- Os campos monetários do Android colocam a vírgula automaticamente. Digitar 1234 preenche 12,34. Valores existentes abrem com os centavos já preenchidos.
- É possível substituir o campo inteiro colando um valor formatado, como R$ 1.234,56.

## 0.24.0 — Figtree no Android

- A interface Android agora usa Figtree, com a escala tipográfica e o layout atuais.
- O Extrato usa dígitos de largura uniforme nos lançamentos, no calendário do mês e no gráfico de gastos por dia.

## 0.23.0 — calendário, formulários e feedback

- O seletor explica as regras de lançamentos, compras e metas. Cancelar preserva a data salva, e a edição de uma meta aceita o prazo antigo.
- Campos mostram o erro junto à entrada. O preenchimento é preservado e a tela rola até o campo que precisa de correção.
- Open Finance distingue a consulta às instituições, a busca de lançamentos e a gravação da cópia local. Uma falha na busca preserva a cópia anterior.
- Cofrinhos confirmam aportes e resgates após gravar a operação. A barra e o valor mensal acompanham o saldo atualizado.
- No Extrato, selecione uma barra de gastos para abrir os lançamentos daquele dia. Filtros e pesquisa também se aplicam ao gráfico.

## 0.22.0 — Cartões e faturas

- As capas personalizadas e os detalhes exibem **Em aberto** em âmbar e **Paga** em verde, em selos com fundo suave, ícone e texto.
- Após pagar, a mesma fatura mantém o total, o vencimento e as parcelas. Os detalhes mostram a data do pagamento, o limite atualizado e as datas originais que foram registradas nas compras.
- Um pagamento parcial mantém a fatura em aberto e exibe quanto falta pagar. Um mês sem compras não recebe selo de fatura paga.

## 0.21.1 — data original da compra no cartão

- Salva a data escolhida no calendário e a exibe nos detalhes da compra e nos cartões. Cada parcela mantém o vencimento calculado pela fatura.
- Backups guardam a data original quando disponível. Compras antigas continuam com o vencimento registrado.

## 0.21.0 — seleção de datas pelo calendário

- Use o calendário para escolher datas em lançamentos, compras no cartão e prazos de metas. Os formulários mostram as datas no formato brasileiro.
- Datas de lançamentos e compras podem ser anteriores ao dia atual. A edição de uma meta preserva o prazo antigo que já estava salvo.

## 0.20.0 — capas personalizadas em Cartões

- Cada cartão tem apelido, cor e textura. A lista mostra fatura e vencimento, e o painel de detalhes reúne limite, parcelas e ações.
- Cartões existentes abrem com a capa lisa e podem ser personalizados. Os backups guardam a textura escolhida.

## 0.19.0 — alinhamento óptico de backup e categorias

- Aplica os ajustes aprovados em Exportar backup, Open Finance, Moradia, Mercado e Viagens no Android.

## 0.18.0 — alinhamento óptico

- Ajusta os vetores Solar Linear de Editar, Excluir, Tema escuro, Baixar e Gráficos dentro das áreas atuais dos controles.

## 0.17.0 — ícones Solar Linear

- Atualiza 49 ícones de interface do Android para Solar Linear, preservando dimensões, cores, rótulos acessíveis e layout.
- Mantém os logotipos coloridos das assinaturas e o ícone Reserva do launcher.

## 0.16.0 — margens alinhadas no Resumo

- O seletor de mês do Resumo passa a usar a mesma margem lateral de 24 dp dos cartões de saldo e gastos.

## 0.15.0 — Extrato por dia, Cofrinhos e revisão bancária

- Agrupa o Extrato por data, com separadores recuados, abas em linha e filtros avançados.
- Unifica Reservas e Metas em um controle segmentado em pílulas.
- No Open Finance, apresenta feedback de sucesso, atenção e erro e permite consultar Todos, Pendentes ou Revisar, com acesso à classificação existente.

## 0.14.0 — ícone Reserva

- Aplica o ícone Reserva ao launcher Android, com fundo Platinum, cofrinho Rich Black e moeda vermelha.
- Usa um ícone adaptativo com suporte ao tema do launcher.

## 0.13.0 — ícones de assinaturas

- Preenche 13 marcas que usavam ícone genérico no Android e no preview web, preservando as regras de identificação.
- Adiciona três estudos para o ícone do Katto com comparação de máscaras e tamanhos.

## Ajustes web

- Mantém diálogos, ações de formulário, abas e filtros do preview web ancorados quando o conteúdo muda.
- Estabiliza os controles de entrada por e-mail e conexão bancária durante carregamento, validação e falhas.

## 0.12.0 — desconexão, lembretes e faturas

- Registra e retoma desconexões pendentes no Worker, com nova tentativa no Android.
- Mantém lembretes de compromissos existentes quando uma recorrência tem lacuna excessiva.
- Reutiliza saldos de faturas e contagens de parcelas nas telas. [Validação](docs/validation-v12.md).

## 0.11.0 — auditoria e simplificações — 2026-11-25

- Corrige carregamento inicial, quitação de cartão com nome longo, detalhe das parcelas quitadas e gráfico mensal sem despesas.
- Retira ícones sem uso e reduz o APK em 36,7%.
- Simplifica Resumo, Extrato, Assinaturas, Editar resumo e Cofrinhos no preview, com teste de teclado e foco.
- Mantém confirmação do portal quando o fechamento do widget falha após o sucesso no servidor. Consolida validação de datas no processador.
- 124 testes Android, 136 Cloud, 74 Next e regressões web aprovadas. [Auditoria](docs/auditoria-2026-11-25.md).

## 0.10.0 — calendário e exclusão de objetivos — 2026-11-21

- Prazo de metas escolhido em calendário Material3, exibido como dia/mês/ano, com cancelamento e conversão UTC sem deslocamento de dia.
- Edição de meta/cofrinho inclui exclusão com confirmação. O saldo retorna integralmente ao caixa via transferência, sem receita/despesa; o objetivo é arquivado internamente e o extrato preservado. Repetir a operação não duplica o resgate.
- Backup v4 inclui o estado arquivado e continua aceitando v1–v3. Objetivos excluídos não aceitam novos aportes ou edição.
- Preview acompanha exclusão, rollback de falha e foco por teclado. Revisão Impeccable e QA independente; 123 testes Android, lint e build release aprovados, além de testes web e regressão de 72 combinações. Validação visual do calendário em Android físico pendente.

## 0.9.0 — metas em Cofrinhos — 2026-11-21

- Separa Reservas e Metas com prazo, com criação/edição e sugestão mensal em centavos; planejamento preserva saldo e histórico e não movimenta caixa.
- Barra de progresso animada e acessível, redução de movimento e percentual que só chega a 100% ao atingir o alvo. Trata conclusão, prazo vencido e ausência de data.
- Backup v3 com prazo opcional e restauração compatível com v1/v2; edição transacional preserva o saldo atual.
- Preview web interativo acompanha a funcionalidade com dados demonstrativos locais. Ícones auditados com referências Phosphor/Feather, mantendo família Keyline consistente e adicionando alvo/bandeira.
- 116 testes Android, lint debug/release, build release, testes web de metas e regressão de 72 combinações aprovados. APK compatível com a assinatura anterior; validação física/TalkBack pendente.


## 0.8.0 — revisão Android e segurança — 2026-11-20

- Migra para Compose a paleta claro/escuro, navegação expansível, gráfico com cores por categoria, 47 ícones Keyline e catálogo local de 34 assinaturas com 21 marcas coloridas.
- Formulários aguardam a gravação, mantêm erros visíveis e bloqueiam duplicação; falha de recarga após commit não solicita repetir a escrita.
- Backup valida UTF-8, profundidade JSON e EOF antes de modificar dados; transações passam a incluir leituras usadas por aportes, resgates, faturas e recorrências.
- Reforça URL de Connect, cancelamento de lembretes e cálculo agrupado de faturas. Sem mudança ou implantação do backend.
- 103 testes Android, lint debug/release e build aprovados; 135 testes cloud e smokes locais passaram. Consulta OSV de 69 coordenadas Maven e audit npm sem avisos registrados.
- APK não depurável, assinado para atualizar a instalação anterior; distribuído com SHA-256. Validação visual em Android físico e consentimento bancário real pendentes. Emulador sem KVM ficou instável e não produziu captura válida.

## Distribuição de APK para testes — 2026-11-20

- APK debug Android 0.5.0, originado de `3d9fbf7`, adicionado ao repositório e ao Drive, com SHA-256 e limites documentados.
- 88 testes, lint e build passaram; assinatura verificada. Não inclui migração das revisões exclusivas do preview web.

## Não lançado — cores de marca e hooks — 2026-11-20

- Os 21 logotipos disponíveis usam a cor de referência da fonte Simple Icons; placa neutra escolhida para contraste mínimo de 3:1. Marcas monocromáticas e fallbacks genéricos preservados.
- Hooks Impeccable habilitados na configuração compartilhada e manifesto Codex instalado localmente; primeira execução depende de aprovação do usuário em `/hooks`.
- Catálogo, tokens e testes focais de gráficos/assinaturas passaram; detector no novo CSS sem ocorrências.

## Não lançado — cores de categorias e assinaturas — 2026-11-20

- Paleta analítica própria por ID, nos temas claro/escuro; todos os rótulos/valores/percentuais permanecem visíveis na legenda. Foco preservado ao selecionar uma categoria.
- 41 ícones funcionais substituídos por desenhos Keyline stroke/rounded locais, incluindo os controles React de tema.
- Base local de 34 assinaturas, 21 logotipos Simple Icons e 13 fallbacks genéricos; busca no organizador e identificação conservadora nas linhas de assinatura.
- Netflix aplicada à cobrança fictícia; descrições ambíguas, transferências e estornos mantêm fallback. Sem mudança no Android ou processamento bancário real.
- Skills solicitadas instaladas para o usuário com revisões fixadas; aplicação e limites documentados.

## Não lançado — preview web 07 / EaseUI — 2026-11-20

- Nova paleta Rich Black, Platinum, Red e Black Olive somente na revisão web 07, com temas claro/escuro/Sistema persistentes.
- Adaptação dos componentes EaseUI Expandable Tabs, Tabs e Theme Toggle em ilhas React/Motion, sem converter o aplicativo Android.
- Navegação por setas/Home/End, foco preservado nos filtros, labels acessíveis e alvos mínimos de 48 px nos componentes novos.
- Troca de tema com revelação circular quando suportada, resposta imediata em movimento reduzido e fallback sem View Transitions.
- Licença MIT, lockfile local e build do bundle documentados; prévia 06 preservada.

## Não lançado — revisão UI/UX 06 — 2026-11-20

- Seleção persistente Sistema/Claro/Escuro no Android, com testes de preferência e fallback; formas Material 3 centralizadas em tokens.
- Preview web v6 com temas, componentes e padrões de login, filtros, edição bancária e reordenação; foco de modais e alvos de toque corrigidos após revisão independente.
- Figma editável com oito telas e variáveis de tema, componentes e conexões de protótipo; Manrope somente no Figma, substituição aprovada pelo usuário.
- UIArc analisada como referência de fundações e padrões; nenhum item Pro instalado. Análise FFmpeg das duas referências, `animated.md` e referência obrigatória no `AGENTS.md`.
- 88 testes Android, lint e build passaram; preview validado em Chromium. Sem nova publicação do backend, alteração de segredos ou release de APK nesta revisão. Validação física e adoção integral da proposta no Android pendentes.

## 0.5.0 — extrato bancário categorizado — 2026-11-20

- Entradas e saídas Open Finance aparecem automaticamente no extrato após sincronização, com origem, moeda, pendência e indicação de categoria a revisar.
- Usa categoria/ID de categoria e tipo de operação fornecidos pela Pluggy; catálogo de 130 categorias verificado sem contratar enriquecimento pago. Ausência de metadados não bloqueia leitura.
- Correção local de categoria persiste após nova sincronização; regra opcional por mesma descrição, direção e tipo de conta. Categorias incompatíveis com a direção são rejeitadas.
- Vínculo explícito e reversível 1:1 com registro manual equivalente evita somar o mesmo gasto duas vezes nos gráficos. Sem conciliação silenciosa.
- Atualização em primeiro plano e tentativa horária em segundo plano, com opção de desativar. Não há promessa de tempo real; cadência depende de Android, instituição e plano Pluggy.
- Snapshot atualizado substitui valores/status/remoções com identificadores estáveis. Moedas estrangeiras e pendentes não entram nos totais BRL; caixa manual não soma histórico bancário novamente.
- Migração local do cache preserva os dados existentes; credenciais, cache e regras continuam fora do backup manual.


## Correção do login web — 2026-11-20

- Preserva a URL da tentativa PKCE para permitir atualizar a página de login enquanto a tentativa estiver válida.
- Acesso sem os parâmetros apresenta instrução para reiniciar pelo aplicativo, mantendo a autenticação obrigatória.


## 0.4.0 — integração Open Finance em validação — 2026-11-20

- Login por e-mail preparado com Firebase, e-mail verificado, lista de acesso no servidor e troca de código único com PKCE; sem cadastro público na interface Katto.
- Android abre Pluggy Connect em HTTPS, acompanha conexão/reautorização, consulta contas e transações paginadas e permite remover a conexão.
- Cache bancário separado e atualização atômica; moedas e valores em centavos preservados, sem misturar saldos bancários com lançamentos manuais.
- Sessões de aparelho protegidas por Keystore; tokens e credenciais do provedor ausentes de backup, logs e Git.
- Serviço cloud verifica propriedade do Item, limita requisições, usa cursores vinculados ao usuário e recupera callbacks por webhook durável. Migrações 0002/0003 adicionadas sem alterar o histórico aplicado.
- Migrações aplicadas e Worker publicado; autenticação e emissão de Connect Token verificadas na Pluggy. Firebase Spark e e-mail/senha configurados; criação de sessão PKCE real retorna 201. Cadastro/confirmação do titular, consentimento e sincronização reais ainda pendentes.


## Não lançado — revisão visual 0.3 — 2026-11-13

- Paleta estrita Teal Green `#04704E`, Barley White `#FFF3C3`, Mercury `#DEE9E3` e Firefly `#032F32`; temas, categorias, cartões, gráficos e controles usam os mesmos tokens.
- Satoshi original para preview e Android, com downloader oficial, hashes e licença; arquivos de fonte ignorados pelo Git conforme restrição de redistribuição.
- Layout revisto a partir de todos os links e anexos, com mapa de referências e limitações de acesso documentados; sem Figma ou anúncios.
- Preview 0.3.0 com CSS separado e seleção visual de categorias por grupo; seleção altera novas opções e preserva o histórico da demonstração.
- CI Android prepara as fontes antes de compilar. Resultados da revisão ficam no relatório de validação próprio, sem reutilizar os testes históricos como evidência desta versão.

## Não lançado — migração da aplicação Pluggy — 2026-11-13

- Credenciais substituídas no ambiente privado local e nos secrets Cloudflare; Next.js reiniciado, com segredo do webhook e bancos preservados.
- Novos callbacks `all` e `item/created` ativos, com URL e cabeçalho secreto conferidos; dois callbacks gerenciados anteriores desativados sem exclusão.
- Autenticação nova confirmada com 200; evento sintético ignorado na nuvem em 213 ms, aplicação anterior rejeitada com 403 e requisição sem segredo com 401. Local confirmou 200 para evento ignorado e 403 para a aplicação anterior; Connect Token mantém 401 sem login.
- ACK de 451 ms mantido como evidência histórica anterior à troca. Sem conexão bancária ou processamento de Item real nesta migração.

## Não lançado — hospedagem gratuita do webhook

- Adaptador Cloudflare Workers com D1, Queues e recuperação por Cron, preservando a versão local Node/SQLite.
- Receiver restrito ao callback autenticado; persistência antes do ACK e consumidor independente com leases.
- API REST nativa com origem fixa, respostas limitadas, timeout e cache privado; secrets enviados por stdin ao provedor.
- Subdomínio `workers.dev` previsto dentro das cotas gratuitas, sem compra de domínio ou ativação de plano pago.
- 62 testes e smoke real em workerd/Miniflare; publicação exige confirmação do e-mail Cloudflare e verificação HTTPS.
- Publicado em subdomínio gratuito `workers.dev` e cadastrado na Pluggy com header secreto; ACK sintético histórico de 451 ms na implantação anterior à migração de aplicação.
- Corrigido Fetch do provider para `redirect: manual` com recusa de 3xx; novo smoke nativo cobre a incompatibilidade com `redirect: error`.

## Não lançado — webhooks Pluggy

- Adicionada rota `POST /api/webhooks/pluggy` para `item/created`, `item/updated` e `item/error`.
- Autenticação por segredo em cabeçalho com rotação, validação de aplicação/envelope, limite de corpo e deadline de leitura.
- Inbox SQLite persistente antes do ACK, deduplicação por aplicação/evento e rejeição de duplicatas conflitantes.
- Worker independente com consulta do Item atual, projeção interna mínima, leases, retry, recuperação e repetição administrativa de eventos mortos.
- Nenhum log de payload, segredo ou objeto financeiro; login, vínculo de usuário e importação Android permanecem pendentes.
- Suíte ampliada para 74 testes, incluindo persistência, concorrência, falhas e medição local do requisito de cinco segundos; sem chamadas reais à Pluggy.

## Não lançado — widget Pluggy Connect

- Adicionada tela web `/open-finance` com `react-pluggy-connect` 2.12.0 e identidade visual Katto.
- Ação explícita de conectar solicita `accessToken` por POST, sem carregar o widget quando a sessão não é autorizada.
- Estados de carregamento, cancelamento, tempo limite, erro, nova tentativa e autorização; opção de incluir instituições de teste.
- Import do SDK restrito à ação no navegador, callbacks protegidos contra respostas antigas e fechamento após sucesso, sem logs de tokens ou objetos financeiros.
- Nove testes adicionais do cliente HTTP; verificações de navegador isoladas do provedor e CI ampliado.
- Login e associação persistente de Item continuam pendentes; nenhum token real foi incorporado e não há importação bancária para o Android.

## Não lançado — servidor Connect Token

- Adicionado `server/app/api/connect-token/route.ts`, com SDK Pluggy fixado e credenciais lidas somente em módulos server-side.
- Corrigida a chamada para `createConnectToken(undefined, options)` e identidade derivada de sessão verificada.
- Adaptador de autenticação fechado por padrão (401), a configurar posteriormente conforme escolha do usuário.
- Validação de entrada/tamanho, rate limit por processo, respostas sem cache e erros sanitizados.
- Dezoito testes sem credenciais reais, type-check e build Next.js; API não implantada.

## 0.2.0 — 2026-11-13

### Alterado
- Revisão do resumo, cartões, gráficos e categorias com base nos seis anexos e bibliotecas fornecidos.
- Personalização da ordem e visibilidade dos blocos do resumo; alças de arraste e botões acessíveis.
- Ícones e grupos de categoria, escolha de cores de cartão e gráficos com legenda selecionável.
- Preview interativo local com dados fictícios, substituindo o fluxo de Figma.
- SQLite e backup na versão 2, com migração preservando dados e leitura de backups anteriores.
- ADR que recomenda Node.js com TypeScript para o futuro endpoint de Connect Tokens, sem ativar conexão bancária.

## 0.1.0 — 2026-11-13

### Adicionado
- Aplicativo Android nativo Kotlin/Compose com tema claro/escuro e navegação em quatro destinos.
- Extrato categorizado, projeção de saldo, calendário, gráfico e recorrências mensais.
- Controle manual de cartões, parcelas centavo-exatas, faturas e limite disponível.
- Assinaturas mensais, cofrinhos com aporte/resgate e posições manuais de investimento.
- SQLite local, exportação/restauração validada, avisos flexíveis de vencimento.
- Contrato de extensão Pluggy sem credenciais no aplicativo e estado de conexão indisponível explícito.
- Auditoria, especificações, ADRs, padrões, proposta editável no Figma e testes reproduzíveis.

### Decisões de consistência
- Separação entre competência, liquidação de caixa e pagamento de fatura.
- Transferências patrimoniais excluídas do gráfico de consumo.
- Geração idempotente de recorrências e restauração transacional.

### Ainda indisponível
- Conexão bancária, sincronização, assinatura anual, cotações e assinatura de release.

### Corrigido
- Rejeição de referências órfãs de categorias, cartões, cofrinhos e investimentos antes de salvar ou restaurar um backup.
- Preparação explícita do Android SDK no GitHub Actions, sem depender de `sdkmanager` pré-instalado no runner.
