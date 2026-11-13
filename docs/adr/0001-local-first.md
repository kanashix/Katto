# ADR 0001 — Android nativo, caixa explícito e persistência local

Status: aceita na implementação inicial — 13/11/2026.

## Intenção

Permitir registrar e consultar a vida financeira sem conta, rede ou serviço de anúncios. Distinguir dinheiro disponível de compromissos para evitar um saldo aparentemente maior ou um gasto contado duas vezes.

## Decisão

Aplicativo Android nativo em Kotlin. Banco SQLite no diretório privado do aplicativo, aberto por `SQLiteOpenHelper`; cada coleção tem chave primária e corpo JSON explícito. A versão inicial dispensa KSP/Room para reduzir a infraestrutura do primeiro build, preservando transações atômicas. Mudanças de esquema exigirão uma migração explícita; não existe migração destrutiva automática.

Os valores são inteiros `Long` em centavos BRL, sem `Double`. Entradas positivas têm tipo `income`, `expense` ou `transfer`. Datas usam ISO `LocalDate`; competências usam `YearMonth`. Texto monetário deve ser convertido com decimal exato pela interface. O banco não recebe credenciais bancárias.

`Finance.balance` soma receitas recebidas e despesas de caixa pagas até a data. Uma ocorrência pendente liquidada registra `settledOn` sem reescrever `date`, preservando vencimento/competência e a data real do movimento de caixa. Compras de cartão registram parcelas na competência do vencimento e não reduzem caixa diretamente. Pagamento de fatura é transferência paga que reduz caixa na data efetiva; `invoiceMonth` identifica a competência quitada. Projeção soma pendências de caixa e faturas restantes, incluindo atrasados e evitando duplicar o pagamento.

No dia de fechamento, a compra entra na fatura atual. Dias 29–31 são limitados ao último dia real de cada mês. O resto da divisão de centavos vai para as primeiras parcelas, mantendo exatamente o valor total. Categorias guardam identificadores estáveis; renomear não altera o histórico.

Recorrências geram ocorrências com identificador determinístico por regra e competência, dentro de transação com `CONFLICT_IGNORE`. Ao abrir um mês, os meses intermediários faltantes desde `startMonth` também são gerados, para que períodos sem abrir o aplicativo não apaguem contas atrasadas da projeção. Uma lacuna de mais de 120 competências por regra é recusada com mensagem antes de qualquer escrita; o limite não trunca registros nem impede regras antigas cujos meses já estejam gerados. Atualizar a regra afeta futuras gerações; ocorrências existentes continuam independentes. Excluir uma ocorrência recorrente registra um marcador para impedir que reapareça na próxima geração. Excluir a regra preserva lançamentos já gerados. A primeira competência é registrada em `startMonth`.

Cofrinhos e investimentos são controles manuais de patrimônio. Cadastro/edição de saldo já existente (`saveGoal`, `saveInvestment`) representa posição inicial ou correção e não movimenta caixa. `addGoalFunds`, `withdrawGoalFunds` e `contributeInvestment` atualizam a entidade e criam transferência de caixa na mesma transação. Aportes não são gastos por categoria; resgates de cofrinho não são receitas. Transferências patrimoniais são preservadas no extrato; ajustes usam essas operações em vez de excluir um lado do movimento. Não existem cotação automática, ordens, custódia ou recomendação financeira.

Backup JSON v1 inclui todas as coleções e os marcadores de exclusão. A restauração exige formato/moeda/versão reconhecidos, inteiros exatos, datas válidas, identificadores únicos e referências válidas de cartão, categoria, cofrinho e investimento. Categorias virtuais são permitidas somente em transferências. As mesmas referências são verificadas nas escritas locais; cofrinhos e investimentos com transferências históricas não podem ser excluídos isoladamente. Todo o arquivo é validado antes de substituir o banco em uma transação. Máximo: 10 MB e 100 mil registros totais. A exportação usa a mesma função de validação da importação; uma base acima desses limites é recusada com mensagem explícita em vez de gerar arquivo que o aplicativo não aceitaria restaurar. O backup é portátil e legível, sem criptografia própria: o usuário escolhe um destino confiável pelo seletor do Android. Não se usa permissão ampla de armazenamento nem backup de nuvem implícito.

Lembretes usam WorkManager diário com janela flexível de seis horas, canal de notificações e autorização do Android 13+. Contas atrasadas e vencimentos nos próximos três dias aparecem em aviso genérico, sem valores e sem nomes de credores na tela bloqueada. O sistema pode adiar execução por energia/Doze; não se promete horário exato.

## Consequências e limites

- O SQLite protege pelo isolamento do aplicativo e pela proteção do dispositivo; não foi implementado SQLCipher ou senha própria de banco.
- As coleções são lidas como snapshot; com grande volume, adotar consultas paginadas e índices por competência antes de alegar escala.
- Posições de cofrinho e investimento são manuais; transferências entre múltiplas contas e custo fiscal de resgates não fazem parte da primeira versão.
- Limite do cartão é informativo. O aplicativo não bloqueia compra real e não conhece transações ainda não registradas.
- Datas de vencimento podem variar por emissor/feriado; a regra manual deve ser conferida na fatura do banco.
- Backup não substitui uma política de testes de restauração nem garante recuperação se o arquivo também for perdido.

## Evidência de validação

`FinanceTest` cobre soma exata de centavos, meses curtos/bissextos, fechamento, parcelas, saldo realizado/projetado, faturas parcialmente pagas e pagas antes/depois do vencimento, aportes/resgates e identidade de recorrências. O resultado de execução e os limites da validação Android ficam no README e no relatório de validação do projeto.
