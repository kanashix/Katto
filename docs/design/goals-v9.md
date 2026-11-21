# Metas e cofrinhos — UI Android

A tela apresenta duas abas: reservas sem prazo e metas com prazo. O usuário pode criar e editar nome, objetivo e prazo; o valor já guardado é preservado. Aportes e resgates continuam ações explícitas que movimentam o caixa conforme as regras existentes. Criar ou editar plano não movimenta dinheiro.

A barra horizontal deriva de saldo/meta, limitada visualmente de 0 a 100%, e é acompanhada por nome, valores em reais, percentual, saldo restante e estado textual. A barra só anima ao mudar o valor; usa 220 ms e respeita a escala de animação do Android. Os valores não são animados nem existem laços ou progresso de instalação fictício. As referências `project-card`, `goal-bar` e `install` foram lidas como inspiração, sem executar seus scripts.

O cálculo do aporte mensal usa o contrato `GoalFundingPlan`, com este mês e o mês final inclusos, sem rendimentos. Concluída, sem prazo e prazo encerrado têm estados textuais; uma meta vencida sem conclusão não sugere valor mensal. Prazo é editado em `AAAA-MM-DD`. Não se sugere criar uma meta em data já passada; uma data anterior existente pode ser preservada ao editar. Alterar o objetivo preserva o valor guardado, inclusive quando ele já ultrapassa a meta.

A interface utiliza a paleta Katto, Satoshi, espaçamentos 4/8/16/24/32/48/64 dp e alvos de 48 dp para ações. A semântica de progresso informa os valores reais. Testes manuais com TalkBack, fonte ampliada e aparelho físico permanecem necessários.
