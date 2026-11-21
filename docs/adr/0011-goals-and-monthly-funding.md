# ADR 0011 — Metas com prazo e reserva mensal sugerida

Estado: adotada em 0.9.0, 20/11/2026.

## Intenção

Planejar objetivos dentro de Cofrinhos com uma data e uma sugestão de quanto reservar mensalmente. Reutilizamos a entidade Goal e os movimentos de reserva existentes; não criamos um segundo saldo nem débito automático.

## Decisão

`targetDate` é opcional, ISO AAAA-MM-DD. Objetivos sem data aparecem em Reservas; com data, em Metas. Editar nome, alvo ou data preserva ID, dinheiro guardado e movimentos. A aba acompanha a classificação após uma gravação confirmada.

O restante é `max(alvo − guardado, 0)` em centavos. O número de contribuições inclui o mês atual e o mês do prazo. A sugestão é a divisão inteira arredondada para cima, sem juros ou renda presumida. A tela explica “Inclui este mês. Sem rendimentos.” Um prazo já encerrado não produz sugestão mensal; meta concluída mostra restante zero. A sugestão recalcula após cada aporte/resgate e não representa um cronograma de cobranças.

O percentual textual usa divisão inteira para só exibir 100% quando o alvo foi atingido. O preenchimento é limitado a 100%; valores reais continuam visíveis mesmo acima do alvo. Movimento de 220 ms só acompanha mudanças de valor, respeitando redução de movimento, sem contagem ou progresso fictício.

## Dados e compatibilidade

Backup JSON passa a versão 3 e aceita importação das versões 1, 2 e 3. Ausência da data significa reserva sem prazo. O schema SQLite continua na versão 2, pois cada entidade já é armazenada em JSON validado. Criação não sobrescreve um ID existente; edição consulta o saldo dentro da mesma transação.

## Limites

Não há previsão de rendimento, alertas específicos por meta, aportes recorrentes nem promessa de capacidade de poupança. Backup permanece sem criptografia. Validação de dispositivo e TalkBack é separada dos testes de cálculo e armazenamento.
