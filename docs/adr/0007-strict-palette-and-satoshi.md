# ADR 0007 — Paleta fechada e Satoshi

Status: aceita a partir da instrução explícita do usuário em 13/11/2026.

## Contexto

O usuário fixou quatro HEX e Satoshi na prancha, pedindo que as referências anteriores orientassem o layout e que houvesse preview sem Figma. As cores adicionais da revisão 0.2 deixaram de representar a identidade solicitada. Os exemplos de categorias e gráficos usam mais cores que a nova paleta permite.

## Decisão

Usar exclusivamente Teal Green, Barley White, Mercury e Firefly como bases nos temas claros/escuros, categorias, modelos de cartão, gráficos e ícone. O HEX prevalece sobre o RGB impresso divergente. Sinais, ícones, contornos, rótulos e hachura funcional distinguem informação quando as cores se repetem. Os tokens e seus papéis estão em DESIGN.md.

Manter Satoshi original e sem conversão. O downloader obtém os arquivos oficiais e verifica hashes e licença antes do uso. Fontes originais ficam fora do Git; o build Android prepara as TTF e as incorpora no aplicativo, uso permitido pela licença. O CI executa a preparação antes do Gradle.

Preservar os dados existentes: cores antigas são adaptadas ao renderizar o Android, sem mudar IDs ou lançamentos. O preview usa dados fictícios e armazenamento separado; a seleção visual por grupo não apaga histórico. A galeria usa o mesmo HTML navegável, com o botão flutuante oculto no modo incorporado para manter os links livres.

## Consequências

Checkouts novos precisam baixar a fonte oficial antes de abrir o preview com a tipografia final ou compilar o APK. Mudanças no pacote ou na licença oficial interrompem a preparação para revisão explícita. Durante o uso preparado não há carregamento remoto de fontes.

O preview comprova composição e interações web, sem comprovar execução nativa. Os relatórios de validação registram evidências e limitações separadas. Não foram incluídas bibliotecas de UI web dentro do Android; suas interações foram adaptadas aos componentes de cada plataforma.
