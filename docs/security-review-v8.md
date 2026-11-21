# Revisão de segurança e integridade do Katto

Revisão realizada em 20/11/2026. O escopo foi o aplicativo Android, o cache Open Finance e o Worker em `cloud/`. Os testes usaram registros sintéticos e dependências já instaladas.

| Enfoque | Arquivos inspecionados | Resultado |
|---|---|---|
| Backup e banco manual | `FinanceStore.kt`, `Finance.kt`, importação em `MainActivity.kt` | Limite estrutural antes da decodificação de backup e transações cobrindo as condições verificadas antes da escrita. |
| Caixa, faturas e lembretes | `Finance.kt`, `FinanceStore.kt`, `Reminders.kt` | Faturas agrupadas uma vez por cartão e competência. Lembretes verificam cancelamento e se continuam habilitados antes de notificar. |
| Sessão Android e retorno de login | `OpenFinance.kt`, `DeviceSessions.kt`, `MainActivity.kt`, `AndroidManifest.xml`, `data_extraction_rules.xml` | A URL de conexão exige origem HTTPS fixa, caminho literal e um único ticket. Login vincula retorno à tentativa e ao verificador PKCE. Android Keystore protege a chave AES-GCM usada para as autorizações. |
| Cache, sincronização e conciliação | `OpenFinanceStore.kt`, `BankSync.kt`, `BankLedger.kt`, `BankLedgerIntegration.kt` | Atualização de cache em transação, limites de páginas/registros, associação à conta e versão, consultas parametrizadas e vínculo manual único. |
| API, login e webhook | `cloud/src/{index,device-auth,email-auth,login-identity,openfinance,provider,bank-normalizers,portal,receiver,processor,inbox}.ts` | Testes verificaram autoria, expiração e revogação, PKCE, persistência do webhook antes do ACK, limitação de payload, repetição segura e rejeição de redirecionamentos. |

## Correções e casos de regressão

- **Média · restauração de backup.** O decoder recursivo era chamado antes da validação dos campos. `FinanceStore` verifica o JSON com um leitor incremental antes da decodificação, limita a profundidade a 16 e rejeita conteúdo extra após o objeto principal. Um backup inválido conserva o estado anterior. Os testes incluem excesso de profundidade, dados extras e títulos com aspas, colchetes e barras. O teto de 10 MiB e a validação de referências permanecem. A RFC 8259 §9 permite que parsers estabeleçam limites de profundidade. [RFC 8259](https://www.rfc-editor.org/rfc/rfc8259#section-9)
- **Média · consistência concorrente.** A sincronização por objeto não coordena os helpers SQLite distintos usados pela UI e pelo WorkManager. Leituras da posição passam a integrar a mesma transação das gravações de aportes, resgates e quitações. A geração também lê tombstones e grava ocorrências na mesma transação. Backup exporta uma visão consistente. O teste usa dois helpers e compara a reserva com a soma dos lançamentos. A criação de recorrência com geração imediata reverte tudo quando a geração falha. [Transações no Android](https://developer.android.com/reference/android/database/sqlite/SQLiteDatabase#beginTransaction())
- **Média · custo de cálculo.** Projeção e lembretes repetiam a varredura de pagamentos para cada fatura. O valor pendente agora é acumulado por cartão e competência em uma passagem. As regras de pagamento parcial e datas de liquidação são cobertas nos testes de `FinanceTest`.
- **Baixa · formato da URL de conexão.** O app validava a origem e o caminho e aceitava fragmentos de formatos não emitidos pelo serviço. O app exige a forma `ticket=…` e valida o caminho sem decodificar escapes. Os testes cobrem origem e caminho incompatíveis, parâmetro duplicado e nome de fragmento incorreto.

## Verificação

| Comando | Resultado |
|---|---|
| `cd cloud && node --import tsx --test test/*.test.ts` | 135 aprovados, zero falhas, zero ignorados. |
| `cd cloud && ./node_modules/.bin/tsc --noEmit` | Aprovado. |
| `cd cloud && pnpm build && pnpm test:runtime` | Build local em modo dry run e quatro cenários workerd/Miniflare aprovados com dependências externas simuladas. |
| `cd cloud && pnpm audit --json` e `pnpm audit --prod --json` | Registro retornou zero avisos em todas as severidades para 126 dependências no total e uma produtiva. O resultado reflete a resposta do registro nessa consulta. |
| `git diff --check` | Aprovado. |
| Android | A suíte unificada do APK verifica as regressões Android e os resultados ficam registrados com o artefato distribuído. |

## Limites da evidência

O teste de integração usa Worker, D1, chaves de teste e respostas bancárias simuladas. Login e consentimento com instituição real, inspeção em aparelho físico e integridade em dispositivo comprometido ficam fora desta verificação. O aplicativo ainda usa banco SQLite privado no sandbox do Android e exportação manual em JSON legível. A cifra do Keystore protege as autorizações e depende da segurança do dispositivo, não cifra toda a base financeira. A distribuição é uma compilação para testes. [Android Keystore](https://developer.android.com/privacy-and-security/keystore)

## Integração final e dependências Android

A importação de arquivo agora rejeita UTF-8 malformado antes de interpretar JSON. Formulários mantêm os valores e exibem falhas assíncronas; gravações repetidas ficam desabilitadas durante a operação. Confirmação de restauração só fecha após sucesso. Uma falha de leitura ou manutenção do cache após o commit é apresentada como falha de atualização, sem convidar a repetir uma gravação que já ocorreu. Quatro testes de `CommittedMutationTest` distinguem esses resultados e preservam cancelamento; três de `BackupInputTest` cobrem bytes inválidos, limite e Unicode válido.

A API OSV consultou as 69 coordenadas Maven resolvidas de `releaseRuntimeClasspath` e não retornou registros de vulnerabilidade nessa consulta. [Recibo e versões](validation-v8-dependencies.json). Isso não cobre o sistema operacional, bibliotecas fora desse grafo ou vulnerabilidades não cadastradas. Não foram atualizadas dependências indiscriminadamente.

O APK distribuído usa variante release com depuração desativada, cleartext/backup automático desativados e o mesmo certificado local de desenvolvimento da instalação anterior. Essa escolha preserva atualização de sideload; não constitui uma política de assinatura para loja. A chave privada permanece fora do repositório. A auditoria não garante ausência de vulnerabilidades.
