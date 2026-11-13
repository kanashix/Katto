# Validação — 0.2.0

Execução em 13/11/2026. A inspeção do preview e a validação do Android são evidências distintas. Nenhum Figma foi usado nesta revisão.

## Android

Comando: `./gradlew testDebugUnitTest lintDebug assembleDebug --no-daemon --max-workers=2`, com Gradle 8.9, JDK 21, SDK 35 e Build Tools 35.0.0. A execução integrada final concluiu em 43 segundos.

| Verificação | Resultado |
| --- | --- |
| Domínio financeiro | 19 testes, sem falhas |
| SQLite, backup, migração e preferências | 21 testes, sem falhas |
| Total | **40 testes aprovados**, zero erros ou skips |
| Android Lint | Zero erros; quatro avisos de atualização de dependências |
| APK 0.2.0 debug | Compilado e assinado para desenvolvimento |

As cinco verificações novas cobrem migração real de banco 1 para 2 preservando registros, importação do backup 1, ida e volta do backup 2 com aparência/personalização, recusa atômica de layout inválido/duplicado e rejeição de tipos/enums visuais inválidos.

O [relatório estruturado](validation/v2-test-results.json) lista os casos e avisos. Logs de trabalho: `work/build-v2.log` e `work/build-v2-final.log` no workspace externo ao projeto.

SHA-256 do APK local final:

```text
476a485157dc27cb23dfcfec5e24f6193f489a2709d86b24a9cd2366f15b5749
```

O novo APK não foi instalado em aparelho nesta revisão. O emulador anterior apresentou ANRs do próprio Android sem KVM, conforme [relatório 0.1](validation.md); ele não foi reaberto. TalkBack, fonte ampliada, teclado, rotação/dobrável e notificações reais permanecem pendentes em ambiente Android confiável. Capturas do preview não comprovam a renderização nativa.

## Preview

Arquivo inspecionado diretamente por `file://`, em Chromium Headless Shell 151 / Playwright 1.62.1, com redução de movimento ativada. A aplicação abriu sem chamadas HTTP ou dependências de rede. Dados e lançamentos são fictícios, com indicação de demonstração.

**14 verificações de interação passaram**, registradas no [relatório do preview](validation/v2-preview-qa.json): abertura local; edição e persistência de categoria; Escape e retorno de foco; ordem/visibilidade persistentes; arraste; cor/nome de cartão; seleção do gráfico por legenda e teclado; mudança de cenário mensal; busca; previsão negativa abaixo de zero; tema escuro; ocultação de valores também no nome acessível; responsividade; ausência de erros JavaScript e rede.

Foram verificados Resumo, Extrato, Agenda, Planejar, Cartões, Categorias e Editar resumo em larguras **320, 390, 768 e 1440 px**, sem overflow horizontal externo ou no conteúdo da aplicação. A inspeção visual incluiu resumo, editor de categoria, modelos de cartão, editor de resumo e tema escuro. Corrigidos a herança de texto/fundo no tema escuro e o respeito ao atributo `hidden` nos controles.

| Captura | Conteúdo |
| --- | --- |
| [Desktop](validation/v2-preview-desktop.png) | Resumo claro e navegação de prévia |
| [Telefone](validation/v2-preview-mobile.png) | Resumo em 390 × 844 px |
| [Escuro](validation/v2-preview-dark.png) | Texto, fundos e controles no tema escuro |
| [Categorias](validation/v2-preview-categories.png) | Lista agrupada com ícones |
| [Editar categoria](validation/v2-preview-category-editor.png) | Nome, grupo, ícone e cores |
| [Cartões](validation/v2-preview-cards.png) | Fatura e cartão personalizado |
| [Modelos](validation/v2-preview-card-editor.png) | Seleção entre seis cores |
| [Reordenação](validation/v2-preview-reorder.png) | Ordem e visibilidade dos blocos |

Para repetir, veja [instruções do preview](../preview/README.md) e o script `preview/qa.cjs`. Os resultados de uma execução comum vão para `build/preview-qa`, ignorado no Git. As capturas acima são evidências desta sessão, não imagens achatadas usadas na interface.

## Pluggy

A recomendação de Node.js/TypeScript foi baseada nas fontes oficiais registradas no [ADR 0003](adr/0003-connect-token-backend.md). Não foi criado serviço de produção, solicitado segredo nem feita chamada de autenticação/token. O exemplo documental não equivale a backend implantado.

## GitHub Actions

A execução [43525953947](https://github.com/kanashix/Katto/actions/runs/43525953947), no commit de código `21cd76ad24f34c964f1ad9d653896fd6dc605793`, terminou com **success**. Os passos de testes, lint, build e upload passaram no runner com Java 17; o log registra `BUILD SUCCESSFUL in 2m 20s`, com 53 tarefas executadas.

O [artefato katto-debug](https://github.com/kanashix/Katto/actions/runs/43525953947/artifacts/14085291360) contém APK e relatórios. A autenticação no repositório privado e a retenção do GitHub se aplicam. O checksum deste documento corresponde ao APK local; a assinatura debug do CI pode ser diferente. As alterações posteriores de README/spec/relatório não modificam o código validado.
