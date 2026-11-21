# Catálogo local de assinaturas — preview web

O arquivo `preview/v7/data/subscriptions.json` contém 34 serviços de vídeo, música, nuvem, produtividade, jogos, educação e saúde, com ID estável, nome, grupo, página oficial e aliases conservadores para busca. O catálogo foi organizado em 20/11/2026 como referência de identificação, sem preços ou afirmação de que o usuário assina os serviços. As URLs de cada registro apontam ao serviço; dados de um extrato nunca são enviados a esses endereços.

A identificação retorna um serviço explícito (`serviceId`) ou, apenas para movimentos já categorizados em `subscriptions` ou marcados `isSubscription`, uma correspondência inequívoca de descrição e alias; dois serviços ou texto genérico como `APPLE.COM/BILL`, `AMAZON` e `GOOGLE` retornam desconhecido. Transferências, estornos e reembolsos não são automaticamente identificados por este mecanismo. O identificador é uma sugestão visual: ocorrência, nome do comerciante ou uso de ícone não prova renovação, assinatura ativa, preço, titularidade ou categorização financeira.

Aliases são normalizados (caixa, acentos, pontuação e `+`) e comparados por palavras delimitadas, sem busca por substrings arbitrárias. A busca do catálogo é independente de transações. Marcas ausentes ou descrição ambígua permanecem com ícone genérico, permitindo correção pelo usuário. Identificadores e aliases devem ser revisados conforme apareçam novas descrições reais, sem registrar descrições ou dados pessoais nesta base.

## Fontes e licenças

Os 21 SVGs disponíveis foram obtidos de [Simple Icons, commit 32e0300](https://github.com/simple-icons/simple-icons/tree/32e030086fdc605196391aab28519b14dc4295b4/icons). O projeto publica os arquivos sob [CC0 1.0](../../preview/v7/assets/brands/LICENSE-CC0.md). A licença não concede direitos de marca: logotipos pertencem aos respectivos titulares e são usados para identificar serviços, sem sugerir afiliação. A origem do SVG consta em `iconSource` de cada item; registros sem SVG utilizam fallback genérico, sem inventar logotipo. Os arquivos são locais, validados como SVG contendo apenas `title` e `path`, sem scripts, recursos remotos nem dados pessoais. Não há chamadas de rede no uso do catálogo. Custo previsto R$ 0.

A base e os logotipos são somente da prévia web; não foram ligados ao banco Android nem ao processamento real da Pluggy. Catálogo não é lista exaustiva nem evidência de que todo comércio utilize o mesmo identificador. O campo `verifiedAt` registra a data da curadoria dos nomes e URLs; não representa verificação de cada descritor bancário ou relacionamento comercial com a marca.

## Manutenção e testes

Após editar `data/subscriptions.json`, execute `python3 preview/v7/data/build-subscriptions.py` para regenerar `preview/v7/subscriptions.js` com os mesmos dados embutidos, sem fetch em runtime. Rode `node preview/v7/subscriptions.test.cjs`. O teste cobre unicidade, correspondência explícita, aliases confiáveis, colisões, descritores ambíguos, estorno, transferência e existência de SVGs. Revisar origens e licença antes de adicionar novos vetores. O campo `icon` aceita somente caminhos locais já curados: nunca inserir HTML ou paths recebidos de extrato ou API.

## Cor de referência dos serviços

Os 21 SVGs disponíveis usam `brandColor`, extraída do campo `hex` no mesmo commit do catálogo Simple Icons, com a origem registrada em `colorSource`. O atributo `fill` fica no vetor local: não há filtro CSS que invente a tonalidade. Netflix usa `#E50914`, Spotify `#1ED760`, YouTube `#FF0000` e Dropbox `#0061FF`. Marcas monocromáticas na fonte permanecem monocromáticas; serviços sem vetor continuam com ícone genérico. São símbolos monocromáticos na cor de referência, não recriações de logos oficiais multicoloridos.

`iconBackground` escolhe Rich Black ou Platinum para o maior contraste com o símbolo (mínimo verificado de 3:1). A placa mantém a mesma cor nos dois temas para preservar a leitura e o hue da marca; tokens estão em `preview/v7/brand-colors.css`. Dados e regras financeiras não mudam.
