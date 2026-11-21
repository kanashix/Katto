# Validação do extrato Open Finance 0.5.0

Data: 20/11/2026. Código e testes aprovados; sincronização real em aparelho ainda pendente.

## Evidências

- Android: `gradle --offline --console=plain -Pkotlin.incremental=false testDebugUnitTest lintDebug assembleDebug` aprovado com JDK 21, Gradle 8.9 e SDK 35 do ambiente. **86 testes, zero falhas/erros; lint sem ocorrências**.
- Nove testes de projeção cobrem categorias, direção, dados ausentes, PIX ambíguo, transferências próprias, fatura, cartão, estorno, moeda estrangeira, IDs do catálogo, aplicações/resgates, empréstimos e juros/rendimentos.
- Cinco testes Robolectric com SQLite real cobrem persistência de correções/regras, troca de snapshot, limpeza, vínculo 1:1 visível e reversível, liberação após alteração manual, exclusão de pendentes/FX dos totais e migração v1→v2 preservando registros.
- Cloud: **135 testes aprovados**, TypeScript aprovado e quatro cenários Workerd/Miniflare aprovados (webhook, provider, Open Finance e verificador Firebase). Testes financeiros usam dados sintéticos, sem conexão bancária criada.
- Consulta real somente ao catálogo `/categories`: 200 e 130 categorias; sem dados de contas ou transações pessoais. Confirmou códigos de oito/nove dígitos e distinção entre terceiro, mesma titularidade e fatura. Nenhum segredo foi mostrado ou gravado em Git.
- Revisão independente apontou e foram corrigidos: sync/desconexão concorrentes, vínculo muitos-para-um, falta de desfazer, categorias incompatíveis, reserva de vínculo inválido e retenção de classificações após desconectar. Snapshot/classificações/vínculos têm leitura transacional; operações do cache são projetadas em IO.
- Worker com metadados de categorias publicado na infraestrutura existente, versão `ffeaefe2-8374-4782-a8eb-ca2b6f084650`; sem novas migrações remotas, sem trocar segredos ou cadastrar novos callbacks.

## Artefato

APK debug `Katto-0.5.0.apk`, versionCode 5, pacote `dev.katto.app`, minSdk 26 e target 35. Tamanho: 21757577 bytes. SHA-256: `07ba9575cbcffb0878de9c9637659d8ed476907aeec54b3d4a20f1a81bf654f3`.

A assinatura debug mantém a identidade do ambiente anterior; uma distribuição ampla exige assinatura de release. Nenhuma dependência adicional ou serviço pago foi introduzido.

## Limites

Não foi possível validar visualmente a nova tela em aparelho ou emulador funcional; a indisponibilidade do emulador já está registrada na validação Android anterior. Os testes não comprovam OAuth, consentimento bancário ou tempo de atualização de uma instituição real. Não se declara atualização em tempo real: Android pode adiar a tarefa horária e o plano/instituição pode atualizar dados diariamente. Categorias Pluggy são enriquecimento opcional; sem metadado confiável é necessária revisão local. Regras exatas evitam adivinhar todas as transferências. Estorno não é associado automaticamente à compra original e fica separado do consumo. Moedas estrangeiras não são convertidas; saldos bancários são exibidos separados do caixa manual.

O extrato é uma projeção do cache e das entradas manuais. Falha/etapa parcial não publica snapshot; remoções do provedor aparecem no próximo snapshot bem-sucedido. Regras/correções/vínculos bancários são locais, não entram no backup JSON manual e são apagados ao sair/trocar identidade. Corrigir categoria não altera dados na instituição.
