# Validação UI/UX 06 — 20/11/2026

## Android

Com JDK local e Android SDK configurados, Gradle 8.9 executou `--offline --console=plain -Pkotlin.incremental=false testDebugUnitTest lintDebug assembleDebug`: BUILD SUCCESSFUL, 88 testes, zero falhas/erros/skips e zero issues no XML do lint. Dois novos testes cobrem persistência/fallback da aparência e resolução da preferência do sistema. Compilar não valida renderização em dispositivo. A mudança nativa cobre temas e formas; não comprova adoção integral de todas as composições de preview.

## Web

[Revisão independente e retestes](validation-ui-v6-web.md). Para repetir o smoke: `PLAYWRIGHT_BROWSERS_PATH=/caminho/dos/browsers node preview/v6/qa.cjs`; usa o módulo Playwright instalado localmente em preview/node_modules (ou KATTO_PLAYWRIGHT_MODULE). `node preview/v6/audit-tokens.cjs` verifica declarações de componentes que escapam dos tokens cobertos. Esse lint textual não substitui inspeção de CSS calculado em todos os estados. A prévia também foi aberta e inspecionada no navegador visível.

## Figma e movimento

[Arquivo e escopo](design/figma-v6.md). Auditoria final das oito raízes: 432×960, 152 textos e 78 instâncias, zero fills de imagem; pares claro/escuro com modo explícito. Screenshot final foi inspecionado e corrigiu altura inconsistente dos dispositivos e de um botão. Chips têm mínimo de 48 px. [FFmpeg e amostragem](design/motion-v6.md) registram os dois vídeos, intervalos e hipóteses.

## Pendente

Fonte ampliada/zoom, teclado e leitor de tela manuais, TalkBack, toque real e Android físico. As transições Figma foram configuradas, mas não testadas manualmente no player nesta rodada. Sem login/consentimento bancário real nos previews. Sem nova implantação do serviço cloud, APK distribuído ou verificação de sincronização real nesta revisão.
