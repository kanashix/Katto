# Validação independente do Katto 0.9.0

Revisão de 21/11/2026. Foram inspecionados o código Android, os relatórios gerados pelo Gradle e o APK de distribuição. Os testes usam dados sintéticos.

## Android

| Área | Resultado | Evidência |
| --- | --- | --- |
| Build e testes | PASS | A execução coordenada de `testDebugUnitTest lintDebug assembleRelease lintRelease` terminou com `BUILD SUCCESSFUL`. Os XMLs em `app/build/test-results/testDebugUnitTest/` somam 116 testes em 11 suítes, com zero falhas, erros ou ignorados. O log local é `/tmp/katto-v9-build.log`. |
| Lint | PASS | `app/build/reports/lint-results-debug.xml` e `lint-results-release.xml` têm zero elementos `issue`. |
| Cálculo da meta | PASS | Os sete testes de `GoalFundingPlanTest` cobrem o período inclusivo, vencimento ainda no mesmo mês, cálculo para o dia atual, meta cumprida ou superada, data inválida, ausência de prazo e os limites de valor e prazo. A sugestão mensal arredonda para cima em centavos. |
| Edição e backup | PASS | `FinanceStoreTest` confere a preservação de saldo e histórico ao editar uma meta, a leitura de backups v1 e v2, a ida e volta do backup v3 e a rejeição de data inválida antes de substituir dados. A data pertence ao JSON da entidade, de modo que o schema SQLite continua na versão 2. |
| APK | PASS | `aapt dump badging` confirmou `dev.katto.app`, versão 0.9.0, código 9, minSdk 26 e targetSdk 35. O manifesto não declara `android:debuggable`. `apksigner verify --verbose --print-certs` validou a assinatura v2 e confirmou o mesmo certificado da versão 0.8.0. `zipalign -c -P 16 4` passou e o APK em `downloads/` tem o mesmo SHA-256 do binário do Gradle. O checksum da distribuição consta em [SHA256SUMS](../downloads/SHA256SUMS). |
| Recursos | PASS | Os dois vetores acrescentados, `target` e `flag`, fazem parte da família local Keyline. Conferi o registro de origem e a licença MIT no repositório. A revisão amplia os vetores da família existente. [Registro dos ícones](design/icons-v9.md) · [Licença Keyline](../preview/v7/assets/keyline/LICENSE) |

## Correções conferidas no código

- O percentual textual usa divisão inteira. Em `GoalProgressComponentsTest`, falta de um centavo dá 99%, inclusive no maior valor aceito. Alcançar e ultrapassar o alvo dá 100%.
- A escolha entre Reservas e Metas é controlada em `MainActivity` e preservada por `rememberSaveable`. A aba acompanha o prazo depois da confirmação da gravação. Se a escrita falha, o formulário mantém o estado e mostra o erro. O novo parâmetro opcional de `saveForm` preserva as chamadas existentes com o bloco de gravação ao final.
- O percentual e o valor que falta aparecem em linhas distintas, sem disputar largura na mesma linha. No cartão, a explicação do cálculo mensal aparece somente quando existe uma sugestão ativa.

## Limites

- **Android físico — NEEDS_VERIFICATION.** Validação de layout com fonte ampliada, TalkBack, duração da animação com escala do sistema em zero e instalação sobre o APK anterior dependem de teste em aparelho. A comparação de certificados confirma a identidade do assinante. Os testes de banco usam Robolectric.
- **Precisão visual.** O preenchimento usa `Float` e pode arredondar a razão para 1,0 quando a meta fica muito próxima do alvo, por exemplo R$ 0,01 abaixo de uma meta de R$ 400.000,00. O percentual textual, o valor restante e a situação da meta seguem os centavos reais.
- **Preview web.** É uma demonstração independente com dados fictícios no navegador; capturas web não comprovam renderização nativa.

## Preview web e Impeccable

Validação web executada pelo responsável do preview em Chromium/Playwright e revisão das capturas claro/escuro pelo coordenador:

| Verificação | Resultado |
| --- | --- |
| `node preview/v7/goals.test.cjs` | PASS: centavos, datas, meses inclusivos, vencimento, conclusão e ausência de prazo. |
| `node preview/v7/goals-qa.cjs` | PASS: criar/editar, aporte/resgate, saldo preservado, aba destino, persistência e temas. |
| `node preview/v7/goals-layout-qa.cjs` | PASS: 320/360/432/1280 px em light/dark, sem overflow, alvos novos de 48 × 48 px; hover do menu com texto Platinum sobre Olive. |
| `node preview/v7/goals-robust-qa.cjs` | PASS: animação real de 220 ms, rollback em falha de Storage, conteúdo local inválido rejeitado e HTML exibido como texto. Transferências não alteram meses anteriores nem receitas/despesas. |
| `node preview/v7/qa.cjs` | PASS: 72 combinações existentes, contraste principal 4,88:1 nos dois temas, sem falhas HTTP ou chamadas externas. |
| `node preview/v7/audit-tokens.cjs` | PASS: escala de tokens e controles. |

Reprodução: sirva `preview/` na porta 8916. Os scripts Playwright aceitam `KATTO_PLAYWRIGHT_MODULE` para o módulo instalado e `PLAYWRIGHT_BROWSERS_PATH` para Chromium. Os comandos acima usam Node. Os testes de navegação e layout usam movimento reduzido; o teste robusto usa movimento normal e verifica a animação. As capturas locais desta revisão foram `/tmp/katto-metas-light.png` e `/tmp/katto-metas-dark.png`; são evidência web com dados fictícios.

O Impeccable orientou a revisão nativa e visual. Seu detector de fonte web identificou contraste baixo no hover de navegação; o texto passou para Platinum e foi verificado por estilo computado no desktop. A execução final de `impeccable detect preview/v7/goals.js preview/v7/index.html preview/v7/styles.css --json` ficou sem findings de qualidade. Restou um advisory `repeating-stripes-gradient`: as listras preexistentes distinguem a terceira série de um gráfico, por isso foram mantidas como codificação analítica e não suprimidas por configuração.

Hooks continuam habilitados e autorizados. A chamada direta registrou `skipped: native-platform` para Android: não existe varredura automática de Kotlin pelo detector. Build, lint, testes e revisão de código fornecem a evidência nativa disponível, com validação visual física explicitamente pendente. Nenhuma nova dependência de produção, implantação cloud ou acesso financeiro real foi necessário para Metas.

Na revisão independente final foi corrigido um arredondamento binário do percentual web (29 centavos de 100 apareciam como 28%). A divisão percentual agora multiplica os centavos inteiros antes de dividir; há regressões para 29, 57, 58, 99 e 100%. O extrato da demonstração tem meses fixos de outubro a dezembro de 2026; movimentos posteriores continuam no histórico do Cofrinho. Essa limitação não se aplica ao calendário mensal do Android.
