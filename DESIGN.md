# Sistema visual Katto

Interface de operação pessoal: leitura clara, ações nativas e poucos acentos. As referências Rocket Money e organizadores financeiros orientam a hierarquia, sem reproduzir telas inacessíveis.

- Superfície clara marfim `#F8F8F4`, texto `#202B24`, ação verde `#275C45`, acento pêssego `#ECA98B`. Tema escuro com superfície `#141C17` e verde claro `#A8D5B7`.
- Tipografia: escala Material 3, fonte do sistema Android, valores tabulares quando disponíveis; textos em sp.
- Espaçamento: `Space.xs=4`, `sm=8`, `md=16`, `lg=24`, `xl=32`, `xxl=48`, `huge=64` dp. Somente esses tokens para padding, gaps e margens.
- Navegação compacta: Resumo, Extrato, Agenda, Planejar. Telas auxiliares para cartões, recorrências, assinaturas, categorias e dados.
- Ícones Material Outlined consistentes, alvo mínimo 48 dp. O catálogo 21st confirma múltiplas famílias; no Android a família nativa evita dependência de componentes React.
- Estados: banco vazio com ação de cadastro; carregamento real; erros recuperáveis; dados persistidos; confirmação antes de restaurar backup ou excluir registro.
- Gráficos têm legenda textual e valores equivalentes; cores não são o único canal.
- Movimento acompanha componentes Material e configuração do sistema. Sem efeito contínuo em badges financeiros.
- Figma é proposta editável. Capturas do Figma não comprovam execução Android.
