# Especificação do produto Katto

Status: contrato de produto inicial; implementação e limitações efetivas estão no README e no relatório de validação. Data: 13/11/2026.

## Intenção

Organizar as finanças pessoais em reais no Android, com dados locais, lançamento rápido e clareza sobre compromissos futuros. O aplicativo deve responder: quanto tenho, quanto ainda vence e quanto espero ter ao fim do período. Não oferece anúncios, recomendações de ativos, execução de investimentos ou pagamentos bancários.

## Escopo e vocabulário

| Conceito | Significado |
| --- | --- |
| Saldo realizado | Saldo inicial das contas mais entradas liquidadas menos saídas liquidadas até a data de referência. |
| Saldo previsto | Saldo realizado mais receitas pendentes menos despesas pendentes no horizonte escolhido. Exibir período e hipótese. |
| Despesa | Consumo atribuído a categoria. Pode ter compromisso futuro de caixa. |
| Transferência | Movimento entre contas próprias ou para reservas/investimentos; não é receita nem consumo. |
| Fatura | Conjunto de lançamentos de cartão em um ciclo; tem fechamento, vencimento e estado de pagamento. |
| Parcela | Parte de uma compra atribuída a um ciclo de fatura. Não é uma nova compra independente. |
| Recorrência | Regra que produz ocorrências; marcar uma ocorrência como paga não deve encerrar a regra. |
| Cofrinho | Meta de reserva. Valor reservado continua sendo patrimônio, mas não saldo livre. |
| Posição de investimento | Registro manual de custo aplicado e valor informado em uma data; não cotação ao vivo. |

Todos os valores persistidos usam centavos inteiros, moeda BRL explícita e limites de entrada. Datas de vencimento são datas civis; horários de lembrete dependem do fuso do dispositivo. Não misturar saldos de moedas diferentes.

## Navegação

Quatro destinos principais: Resumo, Extrato, Agenda e Planejar. Planejar reúne Cartões, Recorrências, Assinaturas, Cofrinhos, Investimentos, Categorias, Backup e Conexões. Uma ação de lançamento fica disponível nos destinos financeiros. Evitar colocar onze módulos na navegação inferior.

A primeira abertura começa com base vazia. O preview local usa demonstração identificada; seus dados não são patrimônio real. Exclusão de dados e restauração de backup exigem confirmação contextual com consequência concreta.

## Limite da primeira versão e evolução proposta

Os critérios abaixo são o contrato de produto completo. Não significam que todos já estejam implementados. O MVP prioriza lançamentos manuais em BRL, projeção, recorrência mensal, parcelas, acompanhamento local de assinaturas, metas, posições manuais de investimento, categorias, backup e lembretes Android. O README registra o resultado de validação e as limitações concretas.

São evoluções propostas, sujeitas a implementação e validação antes de ativação: backend e sincronização bancária real; múltiplas contas e transferências conciliadas; reserva ligada a uma conta e saldo livre; ciclos de assinatura anual; edição de somente esta ocorrência/próximas; estornos e pagamentos parciais de cartão; exclusão de categoria com reclassificação; backup criptografado com senha; atualização automática de investimentos e avaliação ampliada de acessibilidade. Onde a versão inicial oferecer apenas parte de um fluxo, a interface e o README devem declará-lo.

## Funcionalidades e critérios de aceite

### Calendário e lembretes

- Mostrar mês navegável, dia selecionado e lista dos vencimentos daquele dia; dias com eventos têm marcador acompanhado por indicação textual na lista.
- Diferenciar previsto, vencido e liquidado por texto e símbolo, além de cor.
- Permitir configurar antecedência e ativar/desativar lembretes. Pedir permissão de notificação no contexto desse recurso em Android 13+.
- Se a permissão for negada, continuar exibindo vencimentos e caminho para configurações. Não indicar que um lembrete está garantido.
- Cancelar lembretes obsoletos ao liquidar, alterar ou excluir um vencimento; reagendar após restauração e reinício.
- O horário é aproximado quando usado agendamento flexível do Android. Testar aparelho bloqueado, economia de bateria, mudança de fuso e reinício.

### Extrato e categorias

- Cadastrar, editar, filtrar e excluir receitas/despesas com descrição, valor, data, categoria e estado de liquidação.
- Mostrar saldo realizado e previsto com a janela selecionada; itens futuros não alteram o saldo realizado.
- Criar e renomear categorias sem perder o vínculo histórico. Ao remover uma categoria usada, exigir reclassificação para uma categoria existente ou “Sem categoria”.
- Ordenação deve persistir; oferecer controles de mover para cima/baixo além do gesto de arrastar.
- Gráfico de despesas por categoria deve ter período visível, legenda com valor e porcentagem e lista equivalente. Sem despesas, mostrar estado vazio; nunca dividir por zero.

### Receitas e despesas fixas

- Regra contém início, frequência, vencimento, valor, categoria, tipo e opção de fim.
- A identidade da ocorrência é estável, por exemplo `(regra, data original)`, para não gerar duplicações ao reabrir ou sincronizar.
- Para regras mensais no dia 29, 30 ou 31, usar o último dia válido do mês e preservar o dia preferido nos meses seguintes.
- Edição oferece “esta ocorrência” ou “próximas”; histórico liquidado permanece preservado.
- Uma ocorrência vencida continua pendente até ação explícita. Não marcar paga somente porque a data passou.

### Cartões e parcelamentos

- Cartão tem nome, limite opcional, dia de fechamento e vencimento. Não coletar PAN completo, CVV, senha ou credenciais bancárias.
- Compra tem valor total, data, categoria e número de parcelas; parcelas somadas precisam ser exatamente iguais ao total em centavos. Distribuir o resto de forma determinística.
- Mostrar fatura atual, vencimento, total em aberto, compras e “parcela X de N”; parcelas restantes são derivadas, não um contador editável desconectado dos registros.
- Definir explicitamente a regra para compra no dia do fechamento. Ajuste de ciclo e estorno devem recalcular as faturas sem apagar histórico.
- Separar consumo por categoria e pagamento de fatura. O pagamento sai da conta, mas não entra novamente como consumo no gráfico. Saldo projetado usa saída de caixa da fatura, sem somar novamente as parcelas do mesmo ciclo.
- Não simular juros, rotativo ou quitação de dívida sem um modelo específico; pagamentos parciais e saldo remanescente precisam de suporte explícito ou bloqueio explicado.

### Assinaturas

- Registrar nome, valor, ciclo, próxima cobrança, categoria e estado ativo/cancelado.
- Assinatura deve compartilhar a infraestrutura de recorrência. Sua cobrança não pode aparecer duas vezes por existir também entre as despesas fixas.
- “Cancelar assinatura” no Katto significa parar previsão local. O aplicativo não cancela o serviço no fornecedor e deve deixar isso claro no fluxo.
- Ciclo anual e mensal são distinguíveis. Valor mensal equivalente é somente comparação, identificado como estimativa.

### Cofrinhos

- Criar meta com nome, alvo opcional, prazo e contribuições/retiradas.
- Mostrar acumulado, alvo e progresso; sem alvo, mostrar apenas acumulado.
- Depósito em cofrinho não é consumo. Se existir conta de origem, diminuir saldo livre e preservar patrimônio total.
- Não permitir retirada maior que o reservado sem uma decisão explícita de produto.

### Investimentos

- Registrar posição manual com nome, classe, valor aplicado, valor atual informado e data de atualização.
- Exibir variação nominal do valor informado; aportes e resgates não devem ser apresentados como rendimento.
- Não anunciar rentabilidade real, anualizada, líquida de impostos ou preço de mercado sem dados e cálculo adequados.
- App não compra ativos, não conecta corretora nem recomenda produtos nesta etapa.

### Persistência e backup

- Operação manual funciona sem internet. Escritas financeiras relacionadas são atômicas.
- Backup deve ser versionado e incluir as entidades e relações necessárias para restauração completa. Não incluir tokens ou segredos.
- Validar estrutura, tipos, valores, IDs e referências antes de modificar a base. Arquivo inválido, senha incorreta ou versão futura não apagam dados atuais.
- Restauração de substituição pede confirmação, apresenta quantidade de registros e mantém rollback até conclusão.
- Exportação via seletor de documentos do Android, sem permissão ampla de armazenamento. Recomenda-se arquivo criptografado com senha; se a versão inicial exportar texto claro, avisar no próprio fluxo e documentar a limitação.
- Testar ida e volta em base vazia e populada, arquivo truncado, duplicações, caracteres portugueses, valores grandes e mudança de versão.

### Open Finance

Preparação inicial por interface e contrato; conexão real depende de backend autenticado e ambiente Pluggy. Ver [especificação da integração](openfinance.md). Nenhuma tela deve afirmar sincronização bancária ativa quando somente a preparação estiver disponível.

## Requisitos de experiência

- Espaçamentos de layout: 4, 8, 16, 24, 32, 48 e 64 unidades lógicas.
- Alvos de toque preferencialmente de 48 dp; rótulos compreensíveis por leitor de tela e ordem de foco coerente.
- Fonte ampliada não pode esconder ação principal nem cortar valor financeiro. Valores usam alinhamento consistente.
- Ocultar valores é uma preferência explícita e não deve mudar o conteúdo anunciado indevidamente pelo leitor de tela.
- Movimento comunica mudança de estado; respeitar redução de animações. Nenhum badge deve piscar ou pulsar continuamente para chamar atenção.
- Controles de filtro, edição, reordenação e exclusão possuem estados vazio, erro e sucesso observáveis.

## Casos de referência para validação

1. Saldo inicial de R$ 1.000; receita liquidada de R$ 500; despesa liquidada de R$ 200; despesa pendente de R$ 300: realizado R$ 1.300 e previsto R$ 1.000.
2. Compra de R$ 100 em três parcelas: R$ 33,34 + R$ 33,33 + R$ 33,33, ou distribuição equivalente documentada; soma exata R$ 100.
3. Pagamento de fatura de R$ 300: caixa diminui R$ 300; consumo por categoria não aumenta R$ 300 novamente.
4. Regra mensal no dia 31: fevereiro no último dia válido; março volta ao dia 31. Reabrir app não cria segunda ocorrência.
5. Transferir R$ 100 para cofrinho: consumo e patrimônio total não mudam; saldo livre diminui R$ 100.
6. Restaurar arquivo inválido: base original, preferências e lembretes continuam coerentes.
7. Negar notificações: calendário continua utilizável, status da permissão é verdadeiro.
8. Sincronizar duas vezes a mesma transação externa: apenas um registro local, mantendo correção manual de categoria conforme política definida.

## Revisão implementada na versão 0.2

O resumo permite reordenar e ocultar blocos, mantendo saldo e previsão disponíveis. Categorias ganharam ícones e grupos; cartões têm escolha de cor; os gráficos incluem evolução acumulada, barras do período e anel com legenda selecionável. A personalização está no SQLite e no backup 2, com migração do banco 1 e importação de backups anteriores.

O preview substitui o fluxo Figma nesta revisão e usa cenários fictícios independentes de outubro a dezembro de 2026. Não cria tokens nem altera o banco Android. A decisão para o futuro servidor de Connect Tokens é Node.js com TypeScript, documentada no ADR 0003; o plugin bancário segue inativo.


## Extensão 0.4.0 — Open Finance

Implementado em código: login por e-mail com PKCE, gateway Connect HTTPS e cache de contas/transações separado do livro manual. O provedor de login deve ser configurado e o titular precisa confirmar e-mail e consentimento. A versão não consolida automaticamente saldo bancário no caixa manual. Aceite e rotas estão em [openfinance.md](openfinance.md); não interpretar propostas históricas como funcionalidades já validadas em produção.
