# Validação da prévia web v0.6

Data: 20/11/2026. Verificação independente no Chromium headless do ambiente local, com dados fictícios, usando Playwright 1.62.1 e servidor `http://127.0.0.1:8916/v6/index.html`. Não é teste do aplicativo Android nem aprovação de acessibilidade em aparelho.

## Evidência observada

- Nas larguras de 360, 432 e 1280 px, com sistema claro e escuro, documento e região principal não apresentaram overflow horizontal. Às larguras móveis, também verificados Resumo, Gráficos, Extrato, Agenda, Cartões, Categorias, Editar resumo e Open Finance. Navegação visual das telas por seletor da prévia no teste; não implica que as opções escondidas no desktop apareçam no celular.
- Capturas do Resumo em 360 px nos dois esquemas foram inspecionadas visualmente: hierarquia de saldo, gráficos, controles e navegação visíveis. Não foram examinadas todas as telas por captura visual.
- Seleção **Despesas** atualizou `aria-pressed`; busca sem resultado apresentou estado vazio. Selecionar Saúde para o movimento de exemplo e recarregar preservou a categoria em armazenamento local da prévia.
- Ao abrir o modal, foco inicial ficou no botão Fechar; Escape o fechou e devolveu foco à transação de origem. Inicialmente, o navegador apresentou um passo com foco no `body` ao passar do último controle. Após correção, um reteste com dez avanços de Tab manteve o foco nos quatro controles do diálogo e retornou do último ao primeiro. Dez passos de Shift+Tab também circularam dentro do diálogo.
- Aparência **Claro**, **Escuro** e **Sistema** foi selecionada no desktop e persistiu após recarga. No celular, alternância claro/escuro também persistiu. Sistema foi observado com os dois valores `colorScheme` do navegador em contextos separados.
- Com `prefers-reduced-motion: reduce`, a animação calculada da tela foi `none`. A auditoria automatizada `node preview/v6/audit-tokens.cjs` passou após migração das propriedades para tokens. Os tokens propostos em `animated.md` estão presentes no CSS (120/180/220/160 ms, distância de 8 px); o comportamento de transição de saída não foi cronometrado nesta rodada.
- Prévia identifica dados fictícios. Fluxo de login inclui aviso para não usar credenciais reais; submissão com valores sintéticos mostrou mensagem de demonstração. Nenhum pedido de rede externo foi observado; não foram usados dados pessoais ou credenciais.
- Nenhum `pageerror` foi registrado nos cenários observados.

## Contraste

Para as quatro cores sólidas da paleta e texto sem transparência, cálculo de contraste WCAG: Teal/Barley **5,49:1**, Teal/Mercury **4,91:1**, Firefly/Barley **12,95:1**, Firefly/Mercury **11,58:1**. Firefly/Teal tem **2,36:1** e não deve ser usado para texto pequeno ou controles que necessitem contraste. Uma varredura amostral de texto visível no Resumo em ambos os temas não encontrou pares sólidos abaixo de 4,5:1; isso não constitui auditoria integral, pois não cobre texto oculto, imagens, estados interativos ou composição com transparência.

## Achados encaminhados à implementação

1. **Foco em diálogo — corrigido:** ciclo Tab retestado após a correção, sem passar pelo `body`; Tab e Shift+Tab retestados; confirmar com leitor de tela.
2. **Área de toque no celular — corrigida:** a primeira medição encontrou controles de 40×32 a 40×48 px e um toggle de 32×24 px. Após ajuste do frontend, nova varredura em 360 px por nove telas, incluindo ordenação de categorias, não encontrou botão, input ou select visível e habilitado com caixa inferior a 44×44 px. O calendário usa alvo mínimo de 44 px e rolagem horizontal interna quando necessário; a tela não apresentou overflow de documento. A verificação não substitui toque em dispositivo real.
3. **Texto pequeno:** rótulos/legendas de 10–11 px existem no CSS e devem ser conferidos com zoom de 200%, tamanho de fonte ampliado e leitores de tela em aparelho. Sem essa evidência, não declarar validação de legibilidade completa.

## Limites

Os vídeos de referência e a amostragem com FFmpeg estão registrados em [motion-v6.md](design/motion-v6.md). A inspeção do preview foi feita em Chromium headless com dados simulados. Faltam validação manual com teclado e leitor de tela, ampliação de fonte/zoom, toque real, TalkBack, conferência em Android físico e comparação com Figma após mudanças feitas pelo usuário. O login e Open Finance da prévia não acessam a API.


## Reteste após correções

Em 360 e 432 px, as oito telas novamente permaneceram sem overflow horizontal do documento e da área principal; o estado vazio de busca, tema móvel persistido e ciclo de foco no modal passaram. Dez passos de Tab e dez de Shift+Tab ficaram dentro do diálogo. Em 360 px, a varredura de controles visíveis e habilitados das nove telas cobertas não encontrou caixa menor que 44×44 px. O script da auditoria de tokens terminou com sucesso. Permanecem as limitações de fonte ampliada, leitor de tela e aparelho descritas acima.
