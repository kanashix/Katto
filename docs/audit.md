# Auditoria inicial e alterações propostas

Data: 13/11/2026. Objeto: requisitos fornecidos para o Katto e referências de interface. O repositório de destino estava vazio na inspeção inicial; portanto, este documento audita a proposta e os riscos do produto, não atesta a qualidade de um aplicativo anterior. Evidência da implementação e dos testes pertence ao README/relatório de validação.

## Parecer

A lista cobre os módulos essenciais de finanças pessoais, mas precisa de um modelo único de dinheiro, compromissos e patrimônio para que os números permaneçam coerentes. A prioridade é tornar verificáveis saldo realizado, previsão e fatura antes de aumentar automação visual ou conectar bancos. As especificações documentam o comportamento desejado; recurso com critério ainda não atendido deve aparecer como limitação explícita na entrega.

## Achados e propostas

| Prioridade | Achado | Alteração proposta | Evidência para encerrar |
| --- | --- | --- | --- |
| P0 | Parcelas e pagamento de fatura podem duplicar despesas. | Separar consumo por categoria, compromisso de cartão e saída de caixa da liquidação. | Compra parcelada + pagamento alteram caixa e consumo uma única vez em cada perspectiva. |
| P0 | “Saldo restante” pode misturar realizado, esperado e reserva. | Exibir “Saldo realizado” e “Previsto até [data]”, com fórmula acessível e reservas separadas. | Cenários da spec reproduzem valores esperados; futuro não altera realizado. |
| P0 | Meu Pluggy não equivale a uma API pronta dentro do app. | Plugin com contrato e estado não configurado; backend seguro antes da conexão. | APK/backup sem segredo; isolamento entre usuários; sandbox completo. |
| P0 | Restaurar backup inválido pode destruir histórico. | Validar integralmente e restaurar atomicamente, com confirmação e rollback. | Arquivo corrompido/senha errada não modifica a base. |
| P1 | Recorrência, assinatura e parcelas podem gerar registros em duplicidade. | Identidade estável de ocorrência e uma fonte de cobrança por obrigação. | Reabrir, sincronizar e restaurar não multiplicam registros. |
| P1 | “Notificação no vencimento” parece garantia de entrega. | Permissão contextual, estado observável e horário aproximado quando flexível. | Testes com permissão negada, reinício e bateria restrita; status coerente. |
| P1 | Cofrinho e investimento podem inflar despesas ou rendimento. | Tratar transferências patrimoniais e aportes separadamente; valor manual datado. | Aporte não vira consumo nem rentabilidade; patrimônio não dobra. |
| P1 | Onze módulos competem pela tela principal. | Navegação curta; principal prioriza saldo, próximas contas e resumo de categorias. | Ações frequentes alcançáveis e sem excesso de destinos inferiores. |
| P1 | Reordenação por gesto pode excluir usuários. | Incluir ações “mover para cima/baixo” e persistir a ordem. | Operação completa sem arrastar e com leitor de tela. |
| P2 | Badges animados e vidro podem prejudicar leitura de valores. | Movimento breve ligado à ação; fundos sólidos nos números. | Sem pulsação contínua, contraste e redução de animações verificados. |
| P2 | Ícones e telas de bibliotecas web não são componentes Android. | Reinterpretar como padrões nativos e verificar licença de cada asset usado. | Componentes funcionam com toque, fonte ampliada e sem dependências promocionais. |

P0 indica risco de resultado financeiro incorreto, exposição de credenciais ou perda de dados. P1 indica integridade/uso essencial. P2 indica refinamento. Esta ordem não é declaração de que todos os itens já foram implementados.

## Alterações de experiência recomendadas

- Entrada manual rápida antes da conexão bancária; começar vazio ou com demonstração identificada.
- Um calendário com lista de vencimentos por dia, sem depender somente de bolinhas coloridas.
- Cartão exibe fatura, vencimento e parcela X/N; detalhe mostra compromisso futuro.
- Assinaturas deixam claro que cancelamento no Katto não cancela o serviço contratado.
- Backup informa formato, destino e proteção do arquivo no momento da exportação.
- Gráfico sempre acompanhado por valores e lista de categorias; estado vazio sem gráfico decorativo.
- Tokens globais de espaçamento 4/8/16/24/32/48/64, controles com alvo de toque adequado, nenhuma publicidade ou promoção de bibliotecas.

## Referências fornecidas: o que foi possível consultar

Não se deve afirmar reprodução fiel de telas não observadas. As páginas abaixo foram abertas pela ferramenta de pesquisa; acesso textual não equivale a inspeção visual de frames, vídeos ou interações.

| Fonte | Resultado em 13/11/2026 | Uso seguro nesta etapa |
| --- | --- | --- |
| [21st: ícones](https://21st.dev/community/icons) | Página textual acessível; catálogo orientado a React/Next.js. | Referência de catálogo; selecionar asset com licença e equivalente Android, sem importar a plataforma web inteira. |
| [Bencho](https://bencho.dev/) | Página textual acessível; biblioteca de componentes e microinterações React. | Referência de intenção do movimento; interação nativa exige implementação própria. |
| [Dribbble: Expense Tracker](https://dribbble.com/shots/27868361-Expense-Tracker-App-Mobile-iOS-App-Design) | Página textual acessível; descreve evolução de gastos e categorias. Animação não foi validada quadro a quadro. | Hierarquia de gasto e feedback contextual como inspiração; sem copiar anúncios da página. |
| [Rocket Money / Mobbin](https://mobbin.com/apps/rocket-money-ios-b293bd03-be53-4a8e-a917-42170aa516b6/5eef12b4-0441-4a0e-9ddf-8de531aa4820/screens) | Inacessível pela ferramenta de pesquisa. | Objetivo indicado pelo usuário, sem alegação de fidelidade visual. |
| Mobbin: [categoria A](https://mobbin.com/screens/ab78d649-dedb-477d-9264-39d0d9ab79be), [categoria B](https://mobbin.com/screens/89466e6b-d12b-407e-a8ae-2a6bc1fc579a), [reordenação](https://mobbin.com/screens/60a50a77-3f95-4117-a900-cb94b175d5e0), [cartão](https://mobbin.com/screens/c49c9004-dac6-4f18-baa7-5813ec975403), [gráfico](https://mobbin.com/screens/eddde15f-dd94-4044-9421-3e24dd09c7ff), [dashboard](https://mobbin.com/screens/84a65920-9cea-4739-bd72-4af14275cddb) | Todas as URLs retornaram inacessíveis pela ferramenta. | Não extrair medidas, cor ou interação dessas telas sem evidência adicional. |
| Devlibraries: [EaseUI](https://devlibraries.com/libraries/easeui), [Arc](https://devlibraries.com/libraries/arc-library), [UI FLX](https://devlibraries.com/libraries/ui-flx/), [Brand Icons](https://devlibraries.com/libraries/thesvg/brand-icons), [Glasscn](https://devlibraries.com/libraries/glasscn), [Animated Badge](https://devlibraries.com/libraries/beui/animated-badge?r=2d7661ee776c) | Todas retornaram inacessíveis pela ferramenta. | Não presumir licença, suporte Android ou conteúdo visual. |
| CollectUI: [UI kit](https://collectui.com/designs/ui-kit-ui-design-inspiration/dbd23b40-2a1e-4eb7-a7df-31d82576e43a), [animação](https://collectui.com/designs/animation-ui-design-inspiration/fd0579d5-d7bf-405e-ac22-d9f8e4a1669f), [ícone](https://collectui.com/designs/app-icon-ui-design-inspiration/e58c3a9e-cb37-4f97-beaa-18e22d8a2438), [calendário](https://collectui.com/designs/calendar-ui-design-inspiration/de583522-6f21-4cc1-958f-093f2fadabf5), [paleta](https://collectui.com/designs/color-palette-ui-design-inspiration/57995c44-cfb0-4d7c-b2b8-d64b7484ae65) | Todas retornaram inacessíveis pela ferramenta. | A proposta deve declarar suas próprias decisões; referências permanecem para revisão posterior. |

## Fontes técnicas e implicações

- [Permissão de notificações do Android](https://developer.android.com/develop/ui/compose/notifications/notification-permission): Android 13+ exige consentimento em runtime para notificações comuns. Negação precisa ser um estado funcional do app.
- [Agendamento persistente](https://developer.android.com/develop/background-work/background-tasks/persistent): WorkManager oferece tarefas persistentes com agendamento flexível. Não tratar uma janela de execução como alarme exato.
- [Storage Access Framework](https://developer.android.com/training/data-storage/shared/documents-files): seletor de documentos permite exportar/importar arquivos escolhidos pelo usuário sem acesso amplo ao armazenamento.
- [Proteção de backups](https://developer.android.com/privacy-and-security/risks/backup-best-practices): configurar regras por versão Android e excluir material sensível; a política de backup precisa ser deliberada.
- [Autenticação Pluggy](https://docs.pluggy.ai/en/docs/authentication) e [guia Connect](https://v2.docs.pluggy.ai/en/docs/connect-widget/authentication): manter credenciais amplas no servidor e entregar ao cliente somente acesso limitado.

## Validação de entrega e pendências

O aceite exige separar: compilação, testes de domínio, inspeção visual, instalação Android, permissões e execução real em segundo plano. Uma captura do Figma não prova funcionamento do app; compilação não prova entrega de notificações; contrato Open Finance não prova integração. O README deve apontar a evidência produzida em cada nível e o que permanece pendente.

As regras detalhadas e os casos reproduzíveis estão na [spec do produto](specs/product.md). O contrato da conexão está em [Open Finance](specs/openfinance.md) e a justificativa no [ADR 0002](adr/0002-pluggy-backend.md).

## Resultado da implementação inicial

| Risco auditado | Tratamento nesta entrega | Limite remanescente |
| --- | --- | --- |
| Duplicação entre parcela e pagamento | Tipos separados; competência de fatura e data efetiva de caixa distintas; testes de invariantes. | Ajustes de emissor, juros e estornos completos ficam para evolução. |
| Saldo ambíguo | Realizado hoje e projeção até data explícita; aporte/resgate fora do consumo. | Caixa agregado único; sem múltiplas contas. |
| Restauração destrutiva | Validação integral e transação; exportação respeita os mesmos limites de importação. | Arquivo em texto claro, com aviso no fluxo. Backup cifrado é proposta futura. |
| Recorrências duplicadas ou ausentes | IDs estáveis, tombstones e recuperação de meses faltantes, com recusa explícita de lacunas maiores que 120 meses por regra. | Encerrar regra preserva ocorrências já materializadas. |
| Falsa conexão bancária | Plugin desativado, interface explícita e contrato seguro para backend. | Conexão real não foi implementada. |
| Reordenação inacessível por gesto | Botões de mover para cima/baixo e persistência da ordem. | Auditoria TalkBack completa ainda pendente. |
| Promessa de aviso exato | Verificação diária flexível; ativação, desativação e indicação de bloqueio pelo Android. | Entrega de notificações em segundo plano ainda requer aparelho e teste prolongado. |
| Referências e design | Componentes Android nativos; seis telas Figma em camadas editáveis. | A cota Figma Starter bloqueou correções após identificar recortes; Figma não aprovado visualmente. |

O relatório de [validação](validation.md) registra compilação, testes, capturas e restrições do emulador. Não foi atribuída nota global de acessibilidade ou desempenho sem inspeção suficiente desses comportamentos.
