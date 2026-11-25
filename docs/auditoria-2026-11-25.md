# Auditoria do Katto · 25/11/2026

1. **Extrato** — o painel de sincronização competia com busca e dois níveis de filtro. Agrupei sincronização, origem e categoria em uma seção recolhível. A seção informa quando há filtros ativos.
2. **Resumo** — o saldo de caixa aparecia tanto no destaque quanto na lista abaixo. Retirei a linha duplicada no Android e no preview, além do selo “Dia 13” no preview.
3. **Assinaturas** — sugestões de serviços tinham o mesmo destaque que cobranças cadastradas. Recolhi o catálogo no preview. A busca continua no catálogo e as cobranças aparecem primeiro.
4. **Editar resumo** — cada bloco exibia visibilidade, duas setas e alça ao mesmo tempo. O preview recolhe os controles de ordem até “Reordenar blocos”. A ação pelo teclado preserva o foco.
5. **Cofrinhos** — os cartões repetiam o valor que faltava e a indicação de ausência de prazo. Cortei as repetições no Android e no preview.

## Correções comprovadas

| Componente | Correção |
| --- | --- |
| Android · inicialização | Uma falha ao gerar recorrências já não impede a leitura do SQLite. Se a leitura inicial falhar, a tela permite tentar novamente. |
| Android · cartões | Nomes longos já não tornam o título automático da quitação inválido. O detalhe da parcela leva em conta a quitação da fatura. |
| Android · resumo | O gráfico de fluxo permanece disponível quando há receitas e nenhuma despesa. |
| Android · dependências | Removi o pacote Material Icons Extended sem consumidores e os imports restantes. Os ícones Keyline continuam em uso. Retirei a referência a uma rota nativa de gráficos sem destino. |
| Preview · calendário e entrada | A seleção se ajusta ao último dia quando o mês fica mais curto. A inclusão de lançamentos rejeita datas fora dos meses de demonstração, inclusive datas de outros anos. |
| Preview · consistência | A tela tolera categorias persistidas inválidas, a legenda do gráfico usa o índice da própria iteração e o teste de ícones segue o manifesto em vez de um número fixo. Retirei as reticências sem ação do cartão. |
| Cloud · consentimento | Após confirmar no servidor, o portal mantém a mensagem de sucesso mesmo que o widget falhe ao fechar. A validação de datas de transações reutiliza o normalizador existente. |

## Para revisar

- **Prioridade alta · desconexão bancária.** A operação pode ficar incompleta no provedor se houver interrupção entre a mudança local e a remoção remota. A solução precisa definir estado em andamento, nova tentativa segura e reconciliação. Requer teste integrado com consentimento controlado.
- **Cartões, agenda e gráfico de evolução.** Existem varreduras repetidas de lançamentos em listas e gráficos nativos. Convém medir com volume representativo e calcular os agregados no nível da tela antes de introduzir caches.
- **Lembretes e ciclo do banco local.** Uma falha de recorrência no WorkManager impede conferir contas já existentes. Limpar o cache bancário emite duas revisões e a atividade não fecha explicitamente o FinanceStore. Esses fluxos pedem testes de falha e recriação antes de mudar a coordenação.
- **Arquivamento do Next legado.** É um protótipo fechado com autenticação por implementar. O Worker ainda importa tipos compartilhados dele. Antes de retirar o diretório, decidir onde manter o contrato e ajustar CI, referências e instruções operacionais.
- **Arquivamento dos previews v3/v6 e APKs anteriores.** Continuam referenciados por documentação e decisões históricas. Avaliar mover esses binários e capturas para um arquivo de releases. Os previews antigos também preservam a paleta anterior.
- **Consistência web/Android.** O portal Cloud segue a paleta histórica. O preview tem meses fixos e uma camada React/Motion de cerca de 320 KiB para navegação, filtro e tema, apesar do restante rodar sem framework. Escolher se vale manter paridade visual e trocar essa camada somente depois de comparar foco, teclado e transições.
- **Validação real.** Executar em Android com banco de testes e TalkBack, conferir fonte ampliada, calendário e notificações. Verificar consentimento e desconexão Pluggy em ambiente autorizado.

## Escopo e evidência

A revisão dividiu o código autoral Android e os dois backends entre o especialista avançado e o revisor de backend. A coordenação inspecionou o preview, documentação, estrutura de distribuição e resultados. Dependências vendorizadas, assets binários e saídas geradas foram inventariados, sem revisão manual linha a linha.

As 15 páginas do preview ativo abriram no Google Chrome 158 a 390 × 844 px. A galeria de auditoria guarda uma captura por página antes e depois. Os previews históricos também foram abertos e fotografados. O protótipo Next rodou localmente, e os estados Cloud foram renderizados com fixtures sintéticas e rede externa bloqueada. Os testes web cobriram 72 combinações de tela, largura e tema, mais catálogo, filtros, metas, exclusão, armazenamento e foco. O Impeccable sinalizou apenas as listras analíticas preexistentes no gráfico.

O emulador Android x86_64 recusou inicializar sem `/dev/kvm` mesmo com `-no-accel`. O ADB não encontrou aparelho. As capturas web não demonstram a execução visual do APK. Nenhuma implantação Cloud foi feita nesta auditoria.


No build final, 124 testes Android passaram em 12 suítes, com lint debug/release sem ocorrências. O APK passou na checagem de assinatura, alinhamento e manifesto. A suite Cloud passou 136 testes e a do protótipo Next, 74. Os dois typechecks passaram. A inspeção independente do preview a 320 px confirmou navegação por teclado, persistência da ordem e foco após mover blocos. A galeria reúne 65 PNGs, incluindo 30 do preview atual, 29 dos históricos e seis de páginas auxiliares.
