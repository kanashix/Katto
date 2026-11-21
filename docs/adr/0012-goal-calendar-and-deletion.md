# ADR 0012 — Calendário e exclusão de objetivos

Adotada em 21/11/2026, versão 0.10.0.

O prazo abre um DatePickerDialog Material3 com calendário, sem teclado de texto. A tela exibe dd/MM/yyyy e persiste ISO. Conversão de milissegundos usa UTC, evitando mudança de dia pelo fuso. Cancelar não altera o formulário. Datas anteriores são desabilitadas, exceto o prazo antigo exato durante edição; novos prazos vão até 2100, ampliando a faixa quando necessário para datas já armazenadas.

Excluir é uma operação confirmada na edição. Qualquer saldo é devolvido ao caixa como resgate, sem receita/despesa. O registro Goal permanece internamente arquivado, zerado e referenciado pelo histórico, mas some das listas. Edição e novos movimentos no registro arquivado são rejeitados. Resgate e arquivamento pertencem à mesma transação, com idempotência para não devolver dinheiro duas vezes. Não apagamos lançamentos antigos nem deixamos referências órfãs.

Backup passa a v4 com archived opcional (default false nos anteriores), aceita v1–v4 e rejeita flag inválida ou registro arquivado com saldo. O schema SQLite não muda: a entidade já é JSON. O preview é independente e fictício: remove o objetivo local, conserva o histórico e reverte em caso de falha no armazenamento. A confirmação mantém foco e permite voltar à edição sem excluir.
