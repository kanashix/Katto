# Validação Katto 0.10.0 — 21/11/2026

## Android

- Build final: `testDebugUnitTest lintDebug lintRelease assembleRelease --offline --console=plain -Pkotlin.incremental=false`. PASS em 38 s; log local `/tmp/katto-v10-final-build.log`.
- 123 testes em 12 suítes, zero falhas/erros/ignorados, pelos XMLs em `app/build/test-results/testDebugUnitTest/`. Lint debug/release sem ocorrências.
- Novas regressões: ida e volta UTC em datas normais/bissextas e anteriores a 1970; restrições de data; exclusão de saldo zero/positivo; patrimônio preservado, resgate único e tentativas em outra instância; backups antigos e v4; flag inválida, arquivo arquivado com saldo e bloqueio de novos movimentos.
- APK 0.10.0/code10, API 26–35, manifesto sem debuggable, assinatura v2 verificada e mesmo certificado da versão anterior. `zipalign -c -P 16 4` passou. Checksum em [SHA256SUMS](../downloads/SHA256SUMS).
- Revisão independente de `charts_brands_qa` sem achados bloqueantes em calendário UTC, transação, arquivamento, idempotência e referências de backup. O detalhe do extrato não sugere usar um cofrinho já excluído.

## Preview web e Impeccable

- `goals-delete-qa.cjs`: PASS temas claro/escuro, confirmação/cancelamento, resgate integral, preservação do histórico, recarga, rollback em falha de Storage e foco após exclusão.
- `goals.test.cjs`, `goals-qa.cjs`, `goals-robust-qa.cjs`, `goals-layout-qa.cjs`, `qa.cjs` e `audit-tokens.cjs`: PASS. Regressão de 72 combinações, sem chamadas externas/falhas HTTP; contraste sobre vermelho 4,88:1 nos dois temas.
- Log local `/tmp/katto-v10-web-tests.log`; Node e Playwright com `KATTO_PLAYWRIGHT_MODULE` e `PLAYWRIGHT_BROWSERS_PATH`, preview servido em `127.0.0.1:8916`.
- O QA independente encontrou foco no BODY quando um diálogo já aberto trocava para confirmação. Corrigido preservando o foco externo original e focando Fechar após substituir conteúdo. Reteste Chromium: Fechar, Shift+Tab para Voltar à edição, Enter para editar e Escape retornando ao Editar original, sem bloqueio.
- Impeccable orientou a revisão nativa e o detector web. Nenhum finding de qualidade; permanece um advisory preexistente de listras analíticas em uma série de gráfico, mantidas para distinção visual. Hooks Android continuam habilitados mas seu scanner não cobre Kotlin; não equivalem a testes nativos.
- Capturas web da confirmação: `/tmp/katto-delete-v10-light.png` e `/tmp/katto-delete-v10-dark.png`. São dados fictícios e não capturas do Android.

## Limites

Ainda não houve validação visual do novo calendário em aparelho/emulador Android, TalkBack, fontes ampliadas, gestos e instalação sobre versão anterior. Os testes de banco usam Robolectric; a comparação de certificado confirma compatibilidade de identidade, não uma instalação real. A faixa de novos prazos do calendário vai até 2100, preservando prazos legados posteriores. O extrato da demonstração tem meses fixos de outubro–dezembro de 2026; seu histórico de cofrinhos continua exibindo movimentos em outras datas. Não houve alteração ou implantação de backend Open Finance.
