# Validação independente do Katto 0.8.0

Revisão realizada em 20/11/2026. O escopo é o código Android, a compilação de teste e a integração cloud simulada. Foram usados dados sintéticos.

| Área | Evidência e resultado |
| --- | --- |
| Compilação Android | `testDebugUnitTest lintDebug assembleDebug` passou. XML do Gradle com 103 testes em nove suítes, zero falhas, zero erros e zero ignorados. O lint debug não contém ocorrências. A compilação final `assembleRelease lintRelease` passou em 20 s e o XML de lint release contém zero ocorrências. |
| APK | O APK release de distribuição pessoal tem manifesto sem `android:debuggable`. `aapt dump badging` confirmou `dev.katto.app`, versão 0.8.0, código 8, minSdk 26 e targetSdk 35. `apksigner verify --verbose` confirmou assinatura v2. O certificado de desenvolvimento é o mesmo do APK `Katto-0.5.0.apk` entregue antes e serve para a atualização dessa variante. A publicação em loja requer configuração própria de assinatura. O alinhamento passou em `zipalign -c -P 16 4`. Confirmei as três fontes Satoshi pelo conteúdo e os avisos MIT de Keyline e CC0 de Simple Icons. |
| Catálogo e ícones | Conferi os 34 IDs, nomes, categorias, aliases e presença de marca contra o JSON versionado. São 21 marcas coloridas e 47 vetores Keyline. Os testes recompõem os vetores e analisam os caminhos de marca. As chamadas literais resolvem para o acervo local. As combinações cor e fundo das marcas atingem pelo menos 3,98:1 por cálculo. |
| Tema e navegação | Inspeção da integração Compose. Quatro destinos selecionáveis têm rótulo acessível, estado de seleção e altura e largura mínimas de 48 dp. O tema usa preferência persistente e deriva a cor dos gráficos do esquema efetivo. Dois testes verificam resolução e persistência da preferência. |
| Gráfico | Seis categorias de exemplo têm cores distintas nos dois temas. Valores e percentuais acompanham as cores. A lacuna é proporcional para fatias pequenas. Sobre as superfícies de referência, as oito cores atingem pelo menos 3,13:1 no claro e 6,45:1 no escuro, por cálculo. IDs personalizados podem repetir uma cor. |
| Salvar e restaurar | Inspecionei o estado ocupado, indicador, confirmação, cancelamento e erro no formulário e nos diálogos de detalhes e restauração. A atualização da tela e a limpeza de vínculos bancários são tratadas depois da gravação, com mensagens próprias. Quatro testes cobrem a distinção entre gravação, leitura posterior e cancelamento. |
| UTF-8 e banco | Três testes de entrada cobrem UTF-8 válido no limite, sequência inválida e arquivo acima do limite. A verificação estrutural limita o JSON a 16 níveis antes de decodificar. O teste de concorrência com dois helpers SQLite confere 20 aportes, saldo do cofrinho e soma dos lançamentos. Os testes de restauração cobrem descarte de entradas inválidas, preservação dos dados anteriores e backups legados. |
| Worker | Logs da integração registraram 135 testes aprovados e quatro cenários workerd/Miniflare aprovados. A checagem TypeScript e as auditorias de dependências constam na revisão de segurança. Os cenários de runtime usaram respostas externas simuladas. |

SHA-256 do APK verificado

`c8309b4cc9f912fe8bea7d4f08235808b2dc8f9016444734d4ec3efac9689b30`

Uma varredura dos arquivos DEX, manifesto, recursos e assets do APK, além dos fontes Android, encontrou zero ocorrências dos marcadores `CLIENT_SECRET`, `PLUGGY_WEBHOOK_SECRET` e `DEVICE_SESSION_SECRET`. A checagem foi feita por marcadores e não leu valores de credenciais.

## Achados tratados

| Severidade | Local | Antes | Depois |
| --- | --- | --- | --- |
| Média | Detalhe, formulário e restauração | O detalhe de lançamento não mostrava o erro assíncrono. O fechamento podia interromper a ação visível durante a gravação. | Detalhe e restauração mostram progresso e erro. Ações de confirmação e fechamento ficam bloqueadas enquanto a gravação está em curso. A folha usa callback estável com o estado ocupado atual para bloquear o arraste até o estado oculto. |
| Média | Gravação e atualização | Uma falha após o commit podia ser apresentada como falha de gravação, permitindo duplicar a operação ao repetir. | A atualização parte de uma gravação confirmada. Erro de leitura ou de atualização de vínculo tem mensagem própria. O teste registra uma única chamada de escrita em caso de falha de leitura. |

## Limites

A tentativa em emulador Android 15 sem KVM foi inconclusiva. O ADB respondeu, mas o boot e o gerenciamento de pacotes não ficaram estáveis e não houve captura válida do app. A compilação e as verificações do APK têm status PASS. Renderização e uso em Android físico têm status NEEDS_VERIFICATION. A suíte de banco roda com Robolectric. A inspeção de navegação, contraste, atraso de gravação e gestos foi feita no código e nas cores declaradas. O resultado não estabelece comportamento em hardware Android, leitura com TalkBack, fonte ampliada ou entrega de lembretes. Consentimento bancário, conexão a uma instituição e sincronização com dados reais ficam fora dos cenários executados. Consulte [revisão de segurança](security-review-v8.md) para o escopo de segurança e [revisão Android](design/android-v8.md) para decisões de interface.
