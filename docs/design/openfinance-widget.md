# Open Finance — extensão web

Modo: operação. Escopo: integrar o widget React solicitado à rota Next.js existente, preservando a decisão de configurar login depois. O Android e o preview offline continuam separados.

## Direção herdada

Preservar [DESIGN.md](../../DESIGN.md): verde floresta `#235A43`, fundo `#F5F6F3`, texto `#1D2923`, superfície branca, fonte de sistema e escala 4/8/16/24/32/48/64 px. Um painel concentra a ação de conectar; o restante explica consentimento e a ausência atual de importação. Não há dados financeiros fictícios, anúncios ou marca de banco presumidamente conectado.

A composição usa cabeçalho Katto, título Open Finance, painel de conexão e nota sobre as etapas no provedor. O ícone de instituição é SVG geométrico em traço uniforme. Controles têm altura mínima de 48 px, foco visível, erro textual e regiões de status. O layout adapta o mesmo conteúdo a 320 px e desktop.

## Intenção e estados

- A conexão começa por botão, sem criar tokens ou carregar o fornecedor ao visitar a página.
- O controle de instituições de teste descreve a inclusão de conectores fictícios, sem prometer ambiente exclusivamente sandbox.
- A preparação oferece cancelamento e tempo limite de 20 segundos; cada tentativa solicita um novo token.
- Falhas de sessão, rede, resposta, limite, import do pacote e inicialização do widget permitem recuperação e não mostram dados brutos do provedor.
- O resultado de sucesso é preservado mesmo se o SDK emitir fechamento ao desmontar. Não significa importação para o Android.
- Não há campos para credenciais do servidor ou senhas bancárias, nem persistência de Connect Token pelo Katto.

O acesso real permanece fechado por `getAuthenticatedUser` até configurar login. A confirmação, associação de Item e importação dependem de backend adicional com autorização de propriedade. Não houve teste bancário real.

## Evidência

Tipagem e build verificam a separação de código servidor/navegador. A [validação do widget](../validation-connect-widget.md) registra testes HTTP e inspeção em navegador com tráfego externo bloqueado. O sistema visual principal não foi substituído.
