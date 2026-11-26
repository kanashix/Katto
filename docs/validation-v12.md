# Katto 0.12.0 · correções da auditoria

- **Desconexão bancária.** O Worker registra a intenção antes do pedido à Pluggy. A conexão pendente fica fora da sincronização, e webhooks tardios não podem reativá-la. O Android mostra o estado e permite repetir a ação. O cron existente tenta até cinco desconexões pendentes por execução. Quando o provedor confirma a remoção ou devolve ausência do item, o Worker limpa contas, cursores e sessões ativas na mesma transação que marca a conclusão. Uma nova solicitação para um vínculo já concluído devolve sucesso sem chamar o provedor.
- **Registros anteriores.** Antes desta versão, o banco não distinguia uma exclusão concluída de outra interrompida. Esses registros podem aparecer como pendentes quando o usuário consultar a lista. A reconciliação deles exige a ação explícita de desconectar novamente. Os registros novos são retomados pelo cron.
- **Lembretes.** Uma regra inválida ou uma lacuna excessiva na geração de recorrências não impede a verificação de despesas e faturas já registradas. Falhas de banco continuam sujeitas à nova tentativa do WorkManager. Na virada do mês, o cálculo verifica os dois meses abrangidos pelos próximos três dias.
- **Faturas.** O resumo, as listas e a confirmação reutilizam saldos agregados por cartão e mês. Cartões também calcula a quantidade de parcelas pendentes por compra em uma única passagem. Agenda agrupa lançamentos por dia antes de desenhar as células. Os testes preservam a diferença entre uma fatura parcial e uma totalmente quitada.

O teste de recuperação simula falha no provedor e, separadamente, perda da conclusão local depois da remoção remota. Verifica nova tentativa, confirmação de ausência do item e proteção contra reativação por webhook atrasado. Todos os dados de teste são sintéticos.

O schema permanece o mesmo. O APK é compatível com a instalação anterior. A recuperação bancária exige publicar o Worker atualizado na Cloudflare. A validação usa D1 local e Pluggy simulada. O novo Worker não foi implantado em produção nesta entrega. A entrega do APK não verifica a exibição de lembretes no aparelho.

Passaram 127 testes Android, lint debug e release sem ocorrências, build release e checagens de assinatura e alinhamento. No Worker passaram 138 testes, typecheck e quatro testes em Workerd/Miniflare com integrações simuladas.
