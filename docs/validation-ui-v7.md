# Validação da prévia web 07

Verificação independente em 20/11/2026 com Chromium headless, dados fictícios e servidor local em `http://127.0.0.1:8916/v7/index.html`.

| Área | Resultado observado |
| --- | --- |
| Navegação | Setas, Home e End selecionam a aba e mantêm o foco nela. A navegação retorna ao início após a última aba. Apenas a aba selecionada revela o rótulo. O painel aponta para a aba ativa. |
| Extrato | Seleção de receitas e pendentes mostrou os lançamentos esperados. Tipo, origem e categoria foram combinados. Busca sem resultado abriu o estado vazio. A categoria bancária editada persistiu após recarregar. |
| Modal | Tab e Shift+Tab mantiveram o foco no diálogo. Escape fechou e devolveu o foco à transação. |
| Tema | Botão alternou o esquema e a escolha persistiu após recarga. A opção Sistema acompanhou a mudança da preferência do navegador. O fluxo com movimento reduzido aplicou o novo tema sem iniciar o efeito circular. |
| Responsividade | 72 combinações de nove telas, quatro larguras (320, 360, 432 e 1280 px) e dois temas passaram. Sem overflow horizontal em documento, tela principal, moldura e navegação. Os quatro rótulos de filtro ficaram visíveis e os controles habilitados amostrados mediram pelo menos 44 × 44 px. A agenda usa rolagem horizontal interna quando necessário. |
| Contraste e composição | Rich Black sobre o vermelho da área de saldo mediu 4,88:1 nos dois temas. As capturas a 360 px confirmaram a projeção sobre o fundo sólido e os quatro filtros inteiros. |
| Rede e execução | Sem erros de página, avisos/erros de console, falhas HTTP ou pedidos externos durante o teste. |

O primeiro teste encontrou perda do foco quando o host do filtro era retirado e recolocado no DOM. A correção preserva o elemento ativo. A inspeção visual inicial encontrou o quarto rótulo cortado a 360 px e sobreposição do anel decorativo sobre a projeção do saldo. A versão retestada usa quatro abas que se ajustam à largura e fundo sólido no saldo.

A licença MIT do EaseUI e os avisos dos pacotes distribuídos constam em `preview/easeui`. O TypeScript, a compilação do bundle e a adaptação a partir da versão revisada estão registrados na documentação de integração. [Integração EaseUI](design/easeui-integration.md)

Para repetir, sirva `preview/` pela porta 8916 e execute `node preview/v7/qa.cjs` com Playwright e Chromium instalados. Opcionalmente use `KATTO_PLAYWRIGHT_MODULE`, `PLAYWRIGHT_BROWSERS_PATH` e `KATTO_SCREENSHOTS_DIR=/tmp`. O script produz as capturas `katto-v7-{resumo,extrato}-{light,dark}.png` quando o diretório de screenshots é informado.

A validação cobre Chromium e inclui contraste da área do saldo. Leitores de tela, ampliação de texto, outros motores de navegador e toque físico ficam pendentes.
