# ADR 0009 — Extrato unificado e categorização bancária

Data: 20/11/2026. A pedido do usuário, movimentos Open Finance devem atualizar o extrato e suas categorias.

## Decisão

Projetar o snapshot bancário no extrato e nos gráficos, preservando os registros remotos no cache separado. Não copiar transações como lançamentos manuais: isso dificultaria refletir exclusões, perderia origem e somaria saldo bancário atual com seu histórico. O saldo informado pelo banco é exibido separadamente do caixa manual. Valores manuais não são reenviados ao provedor.

A identidade local do movimento usa conta + ID da transação. Só substituir snapshot após sincronização completa e estável; alterações de valor/data/status e remoções aparecem na projeção seguinte. Cancelar, revogar ou remover conexão não pode ser desfeito por uma resposta antiga. Um mutex serializa sincronização e desconexão, com o controle de geração de identidade existente.

O backend fornece somente categoryId/category/operationType opcionais e validados. O catálogo oficial foi consultado em GET /categories com sucesso: 130 categorias; IDs têm oito ou nove dígitos. Não enviar CPF, participantes ou dados de pagamento para inferir titularidade. Não contratar enriquecimento pago. Metadados indisponíveis deixam o movimento em categoria a revisar.

Categoria e direção são controles diferentes. Salário exige categoria/operação apropriada; PIX/TED comuns não provam receita salarial nem transferência própria. Transferência própria identificada, pagamento de fatura, principal de investimento/empréstimo e créditos/estornos são movimentações neutras no consumo. Rendimentos e juros identificados têm categoria própria. Os estornos permanecem separados: sem vínculo com a compra original não se reduz uma categoria arbitrária.

Correções locais por transação prevalecem sobre sugestão automática. Uma regra opcional usa descrição normalizada exata + direção + tipo de conta, permitindo classificar movimentos semelhantes futuros sem serviço adicional. Não aplicar categoria de receita a débito; manter a natureza neutra de operações inequívocas. Categorias são referenciadas por ID estável.

Uma conciliação manual explícita vincula 1:1 um movimento confirmado BRL a um registro manual realizado de mesmo valor/direção e data de liquidação próxima. Ambos continuam visíveis; a projeção bancária vinculada é excluída dos totais duplicados e segue a categoria manual. Se o manual muda e deixa de corresponder, o vínculo deixa de ocultar o valor nos totais. A interface permite desvincular.

Atualização automática usa primeiro plano e WorkManager horário sob rede e bateria; pode ser desligada. Não promete tempo real, não força refresh do fornecedor e respeita a versão do Item. O plano Meu Pluggy pode atualizar somente diariamente.

## Dados e limitações

Cache local migra de schema 1 para 2 sem apagar conexões. Categorias, regras e vínculos são privados, não são enviados ao servidor nem entram no backup manual; são apagados ao sair ou trocar identidade. Desconectar remove classificações da conta; regras compartilhadas são eliminadas quando a última conta sai. Excluir uma transação no próximo snapshot remove sua correção específica; uma regra ainda pode se aplicar se o fornecedor recriar o movimento com outro ID. Não mesclar IDs diferentes automaticamente por semelhança.

Gráficos de reais excluem moeda estrangeira e movimentos bancários pendentes. Saldos de caixa não somam transações bancárias já refletidas no saldo reportado. Validação real com consentimento e sincronização em aparelho permanece distinta dos testes sintéticos e do catálogo público do provedor.
