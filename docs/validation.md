# Validação — 0.1.0

Execução em 13/11/2026. Os resultados abaixo distinguem testes reproduzíveis da evidência visual parcial.

## Build final

**Aprovado:** `testDebugUnitTest lintDebug assembleDebug`, Gradle 8.9, AGP 8.7.3, Kotlin 2.0.21, JDK Zulu 21.0.6, Android SDK 35 e Build Tools 35.0.0. Gradle usou `--no-daemon --max-workers=2`. A execução final concluiu em 37 segundos.

| Verificação | Resultado |
| --- | --- |
| FinanceTest | 19 testes; 0 falhas; 0 erros |
| FinanceStoreTest (Robolectric/SQLite) | 16 testes; 0 falhas; 0 erros |
| Total | **35 testes aprovados** |
| Android Lint | **0 erros**, 4 avisos de atualização de dependências |
| APK debug | Gerado; uma build anterior foi instalada no emulador API 35 |

Os quatro avisos `GradleDependency` dizem respeito às versões fixadas de Compose BOM, Activity Compose, Lifecycle e WorkManager. Não houve alerta final de API mínima, regras de extração de dados ou acessibilidade detectado pelo Lint. Ausência de aviso estático não equivale a auditoria manual completa.

Com um JDK compatível e Android SDK instalados, reproduza na raiz do projeto:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug --no-daemon --max-workers=2
```

Relatórios regenerados: `app/build/reports/tests/testDebugUnitTest/index.html`, `app/build/reports/lint-results-debug.html` e XMLs em `app/build/test-results/testDebugUnitTest/`. Os logs desta sessão ficam no diretório de trabalho externo `work/build-validation.log`, `work/build-final.log` e `work/build-backup-refs.log`; não são necessários para executar o projeto.

SHA-256 do APK final validado:

```text
50ff8629694263a29dcd0d8403463f7b6593db5e14116cb382770868bd2c9fa6
```

## Evidência no Android

Foi criado um AVD oficial Android 15/API 35, x86_64, 480 × 960 px, densidade 240 dpi (**320 dp de largura**). Nenhum aparelho pessoal foi utilizado. O computador possui instruções de virtualização, mas `/dev/kvm` não estava disponível e carregar o módulo exigia senha de administrador. O AVD executou com emulação de CPU TCG e renderização SwiftShader, sem aceleração KVM.

O primeiro boot completou. A primeira build instalou e mostrou o resumo vazio e o formulário de lançamento. A captura [primeira-build-resumo-vazio-claro.png](validation/primeira-build-resumo-vazio-claro.png) documenta **essa primeira build**, anterior aos ajustes finais de texto e tema. Ela não representa validação visual da build final.

O próprio Android apresentou ANRs repetidos de inicialização em `com.android.systemui`, `com.android.phone`, launcher e provedor de mídia. O início de atividade com espera atingiu timeout. Posteriormente o compositor ficou preto e o gerenciador de janelas informou `mCurrentFocus=null`, embora a atividade Katto constasse como focada. Uma build anterior instalou com sucesso, mas isso impediu uma avaliação interativa confiável. A build final, após reforçar a validação de referências de backup, foi recompilada e testada automaticamente; não foi reinstalada após o encerramento do AVD. Não foram observados registros `AndroidRuntime` de crash do Katto nem eventos de ANR atribuídos ao pacote `dev.katto.app` nas consultas realizadas. Essa evidência é limitada e não comprova estabilidade geral.

Para tentar recuperar apenas o AVD, foram desativadas animações e diálogos de erro, ampliado o tempo de tela, interrompidos os pacotes problemáticos de telefonia/SystemUI e reiniciada a atividade. Também foi tentada a recriação da superfície com `wm size`/`wm density reset`. Esses ajustes pertencem somente ao AVD descartável, não ao aplicativo ou ao telefone do usuário. O AVD é material temporário em `work/emulator-avd`; uma nova validação deve usar um emulador acelerado com configuração padrão ou um aparelho de teste.

## O que continua pendente

- Capturas finais confiáveis de Resumo, Extrato, Agenda e Planejar, nos temas claro e escuro.
- Criar receitas/despesas pela interface, encerrar/reabrir o aplicativo e confirmar persistência manualmente. A persistência e regras financeiras passaram nos testes SQLite/domínio; o fluxo de UI não foi concluído.
- Exportar/importar backup pelo seletor de arquivos do Android e conferir seu destino real. Integridade, validação e restauração foram verificadas nos testes automatizados, sem concluir o seletor de documentos no AVD.
- Entrega real de notificações e comportamento com permissão negada, Doze, reinício e restrições do fabricante.
- TalkBack, fonte ampliada, rotação, teclado, telefone dobrável e tablet. Conferir particularmente calendário de sete colunas em larguras pequenas.
- Conexão Pluggy real, backend autenticado e importação bancária, ainda fora da entrega funcional desta versão.

O desempenho percebido no AVD TCG não deve ser usado como benchmark do Katto.

## GitHub Actions

A execução [43517785294](https://github.com/kanashix/Katto/actions/runs/43517785294), no commit de código `0d029947f949f3aeb9382d62266f986997993b55`, terminou com **success**. Executou testes, lint e `assembleDebug` em runner Ubuntu com JDK 17; o log de build registra `BUILD SUCCESSFUL in 6m 47s`.

O [artefato katto-debug](https://github.com/kanashix/Katto/actions/runs/43517785294/artifacts/14080529823) contém APK debug e relatórios de testes/lint. Seu acesso depende da autenticação no repositório privado e da retenção de artefatos do GitHub. O checksum acima identifica o APK compilado localmente; builds debug do CI podem usar outra chave de assinatura.

A primeira execução falhou antes de compilar por ausência de `sdkmanager` no runner. O commit `43b0bb5` passou a preparar o SDK explicitamente, conforme o [setup-android](https://github.com/android-actions/setup-android). A nova execução confirmou a correção. Alterações apenas em documentação não disparam novamente o build.
