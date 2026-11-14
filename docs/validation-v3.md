# Validação visual 0.3.0

Data: 13/11/2026, horário de Fortaleza. Escopo: paleta fornecida pelo usuário, Satoshi, composição e interações do preview e aplicação dos mesmos tokens no Android. Os endpoints e as credenciais Pluggy não foram alterados nesta revisão.

## Direção e fontes

Os quatro HEX da prancha são normativos: `#04704E`, `#FFF3C3`, `#DEE9E3` e `#032F32`. O RGB impresso para Teal Green diverge do HEX; a implementação segue o HEX. A [matriz de referências](design/references-v3.md) registra todos os links e os seis anexos, incluindo o que foi observado e o que permaneceu inacessível.

Satoshi original foi obtida na fonte oficial e verificada por hashes e licença antes da instalação local. Os binários não são incluídos no Git; o downloader prepara o preview e o build Android. [Proveniência e licença](../preview/assets/fonts/README.md).

## Preview reproduzível

```bash
python3 preview/assets/fonts/fetch-fonts.py
cd preview
pnpm install --frozen-lockfile
pnpm exec playwright install chromium --only-shell
pnpm test
```

O teste abre `index.html` via `file://`, sem servidor ou chamadas remotas, depois da preparação das fontes. `KATTO_QA_OUTPUT` pode direcionar o relatório e as capturas para outro diretório. A galeria `board.html` usa seis instâncias reais do preview com rotas explícitas; não são imagens de um APK.

A auditoria inspeciona cores calculadas de texto, fundos, bordas, preenchimentos e traços SVG e pseudo-elementos. Transparência usa apenas as bases aprovadas; antialiasing, captura e partes nativas do navegador não constituem novos tokens. O contraste textual é calculado sobre o fundo efetivo: esses checks não substituem uma auditoria completa de acessibilidade ou teste com leitor de tela.

## Resultados do preview

O [relatório consolidado](validation/v3/v3-preview-qa.json) registra **22 verificações aprovadas**: edição e criação de dados fictícios, persistência, arraste e alternativa por botões, foco/Escape, seleção de categorias por teclado, preservação do histórico, prevenção de seletor vazio, cartões, filtros, valores negativos e ocultação acessível de valores.

- 45 estados de pintura auditados: somente as quatro bases da paleta; zero violações.
- 1.109 comparações de contraste textual calculado: zero falhas, dentro do escopo do auditor.
- Sete telas sem overflow horizontal em 320/390/768/1440 px; galeria de seis telas sem overflow em 320/768/1440 px.
- Satoshi local carregada; execução funcional por arquivo sem erros JavaScript ou chamadas HTTP.
- Botões de salvar visíveis nos três formulários roláveis; 29 campos/opções acessíveis ao focar, sem cobertura pelo rodapé.

As rodadas e seus limites ficam separados no JSON. Durante uma recaptura, o servidor HTTP local ficou indisponível; a galeria foi revalidada por `file://` e o servidor foi reiniciado para o preview aberto no navegador. Depois do ajuste do rodapé, foram exercitados somente os três formulários afetados e a galeria, sem repetir toda a suíte.

Capturas finais: [galeria](validation/v3/v3-preview-board.png), [dashboard](validation/v3/v3-preview-mobile.png), [tema escuro](validation/v3/v3-preview-dark.png), [seleção de categorias](validation/v3/v3-preview-category-selection.png), [editor de cartões](validation/v3/v3-preview-card-editor.png), [gráficos](validation/v3/v3-preview-graphs.png), [reordenação](validation/v3/v3-preview-reorder.png) e [agenda](validation/v3/v3-preview-calendar.png). Capturas sem toast ou animação de entrada pendente.

O detector visual apontou texto de navegação abaixo de 11 px e sombras, ajustados antes das capturas finais. A hachura da barra de despesas foi mantida como codificação de dados, para diferenciar séries dentro da paleta; não é decoração do fundo.

## Revisão independente do preview

A revisão visual independente examinou as 12 capturas principais, o código e as referências. Encontrou uma sobreposição do botão flutuante sobre o atalho “Ver tudo” somente no iframe do Resumo na galeria. O modo incorporado passou a ocultar esse botão; o aplicativo individual conserva o atalho Adicionar.

A verificação localizada confirmou FAB oculto na galeria, “Ver tudo” recebendo o clique no centro sem rolar, e FAB visível na tela individual. As duas capturas da galeria foram refeitas; a regressão ficou incluída no QA. O relatório distingue esse teste localizado da suíte anterior. No parecer final, o revisor classificou o P2 como resolvido e autorizou **ship no escopo do preview**; o reteste visual final se limitou a esse achado, preservando a avaliação anterior das demais capturas.

## Android

O [relatório Android](validation-v3-android.md) registra compilação, lint, fontes, pacote e SHA-256 do APK 0.3.0. O emulador falhou em serviços do próprio Android antes de instalar o aplicativo; não houve captura nativa válida. As imagens desta entrega são exclusivamente do preview HTML. Tema escuro e texto ampliado em Android real continuam pendentes.

## Limites

Demonstração com dados fictícios, sem conectar bancos ou movimentar finanças reais. A seleção por grupo inspirada em Cleo é um recurso do preview; o Android mantém sua lista e editor próprios. O funcionamento de login, importação bancária e sincronização continua no estado descrito no README.
