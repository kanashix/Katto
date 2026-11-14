# Validação Android — paleta estrita

Data: 13/11/2026, horário de Fortaleza. Escopo: cores e tipografia da revisão visual, componentes de cartões/categorias e gráficos. As regras financeiras, a persistência e os endpoints não foram alterados nesta etapa.

## Implementação

- As únicas cores explícitas dos arquivos de UI e do ícone são `#04704E`, `#FFF3C3`, `#DEE9E3` e `#032F32`. Os papéis Material claros e escuros, inclusive erros, superfícies inversas e scrim, foram definidos com esses quatro valores. Elevação tonal foi desativada para não gerar tintas adicionais automaticamente.
- Satoshi Regular, Medium e Bold originais são embarcadas no aplicativo. Os binários ficam ignorados no Git por licença; execute `python3 preview/assets/fonts/fetch-fonts.py --android` antes do Gradle em um checkout novo.
- Cartões usam seleção em grade de quatro modelos; círculos de categoria, escolhas de cor, barras e anel usam a mesma paleta. Contornos e rótulos acompanham a cor nos gráficos.
- Cores antigas de categorias/cartões são traduzidas de modo determinístico apenas durante a renderização. IDs, nomes, lançamentos, arquivos de backup e o banco existente não são migrados por essa adaptação. Ao editar uma categoria, a escolha passa a usar um dos quatro valores aprovados.
- A escala de espaçamento 4/8/16/24/32/48/64 dp foi preservada. Seleção da navegação tem indicador e ícone com contraste explícito.

## Verificação reproduzível

Ambiente: Gradle 8.9, Zulu OpenJDK 21.0.6, Android SDK 35 e Build Tools 35.0.0. Após as últimas alterações de UI:

```bash
python3 preview/assets/fonts/fetch-fonts.py --android
./gradlew lintDebug assembleDebug --no-daemon --max-workers=2
```

Resultado: `BUILD SUCCESSFUL`, em 1 min 19 s; zero erros de lint. Os quatro avisos de lint apenas apontam versões mais recentes de dependências; a atualização dessas bibliotecas ficou fora da revisão visual. A checagem de whitespace passou e os três arquivos de fonte foram confirmados como ignorados pelo Git. Não foram criados testes que apenas repetem os valores dos tokens.

### APK 0.3.0

Depois do incremento para `versionName=0.3.0` e `versionCode=3`, `./gradlew assembleDebug --no-daemon --max-workers=2` passou em 18 segundos. O lint da UI acima não foi repetido, pois essa última alteração afetou somente os metadados de versão.

O APK debug foi copiado para `outputs/Katto-0.3.0.apk` no workspace, fora do repositório Git. O `aapt dump badging` confirmou pacote `dev.katto.app`, versão 0.3.0/código 3, Android mínimo 26 e target 35. Os três TTF originais Satoshi estão presentes nos recursos do APK. O arquivo tem 20.993.914 bytes e SHA-256:

```text
009e1549952b4d6dd682b7d95e93fd622eb3f120981a8cfbc649a2e8dc8d0cc9
```

## Limite da inspeção nativa

O emulador existente `Katto35` (Android 35, 480×960, densidade 240, TCG sem aceleração) chegou a informar boot concluído. Antes da instalação do Katto, o sistema sofreu reinícios: o log de crash registrou `DeadSystemException` em serviços do Android e `Lost network stack` no processo de sistema. A instalação via streaming falhou com `Broken pipe`; a tentativa sem streaming encontrou o serviço `package` indisponível.

Nenhuma captura nativa desta revisão foi validada. O emulador temporário foi encerrado, sem alterar os ajustes lidos de tema claro e escala de fonte 1,0. Tema escuro, fonte ampliada e navegação em dispositivo Android real continuam pendentes. O preview HTML é uma demonstração separada e não substitui essa verificação do APK.
