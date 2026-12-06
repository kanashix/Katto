# Catálogo local de assinaturas — Android e preview web

O arquivo `preview/v7/data/subscriptions.json` contém 34 serviços de vídeo, música, nuvem, produtividade, jogos, educação e saúde, com ID estável, nome, grupo, página oficial e aliases conservadores para busca. O catálogo foi organizado em 20/11/2026 como referência de identificação, sem preços ou afirmação de que o usuário assina os serviços. As URLs de cada registro apontam ao serviço; dados de um extrato nunca são enviados a esses endereços.

A identificação retorna um serviço explícito (`serviceId`) ou, para movimentos já categorizados em `subscriptions` ou marcados `isSubscription`, uma correspondência inequívoca de descrição e alias. Dois serviços ou texto genérico como `APPLE.COM/BILL`, `AMAZON` e `GOOGLE` retornam desconhecido. Transferências, estornos e reembolsos ficam fora desse mecanismo.

O Extrato do Android também aceita correspondência integral para despesas bancárias em Serviços, como Google One. Essa regra decide só o logo exibido. Categoria, valores, recorrência e origem do lançamento continuam registrados da mesma forma.

Aliases são normalizados (caixa, acentos, pontuação e `+`) e comparados por palavras delimitadas, sem busca por substrings arbitrárias. A busca do catálogo é independente de transações. Marcas ausentes ou descrição ambígua permanecem com ícone genérico, permitindo correção pelo usuário. Identificadores e aliases devem ser revisados conforme apareçam novas descrições reais, sem registrar descrições ou dados pessoais nesta base.

## Fontes e licenças

Os 21 SVGs originais foram obtidos de [Simple Icons, commit 32e0300](https://github.com/simple-icons/simple-icons/tree/32e030086fdc605196391aab28519b14dc4295b4/icons). O projeto publica os arquivos sob [CC0 1.0](../../preview/v7/assets/brands/LICENSE-CC0.md). A licença não concede direitos de marca: logotipos pertencem aos respectivos titulares e são usados para identificar serviços, sem sugerir afiliação. A origem do SVG consta em `iconSource` de cada item; esses vetores continuam no catálogo. Os arquivos são locais, validados como SVG contendo apenas `title` e `path`, sem scripts, recursos remotos nem dados pessoais. Não há chamadas de rede no uso do catálogo. Custo previsto R$ 0.

Os 13 serviços restantes usam arte publicada pelos respectivos titulares para identificar o serviço. Doze vêm das páginas oficiais dos desenvolvedores na App Store, incluindo o app Xbox para Game Pass, o Nintendo Switch App para Nintendo Switch Online e o app Microsoft que sucedeu o Office/Microsoft 365 mobile. Adobe Creative Cloud usa a arte publicada no [site da Adobe](https://www.adobe.com/federal/ace1201/products/submenus/design.html). A origem de cada imagem está em `iconSource` e a página de referência em `iconReference`. As novas imagens são PNGs locais de 96 px, com cores preservadas. A licença CC0 dos vetores não se aplica a essas imagens.

O teste do preview verifica a igualdade de bytes das cópias PNG usadas no catálogo. No navegador, a arte de aplicativo ocupa todo o selo arredondado. O Google One usa o mesmo símbolo oficial com fundo transparente do Android, adaptado para SVG. HBO Max, EA Play e Ubisoft+ usam marcas monocromáticas claras sobre fundo escuro no tema escuro. O mecanismo de identificação continua visual, inclusive nas transações do Extrato já categorizadas como assinatura. Nomes desconhecidos e cobranças ambíguas conservam o ícone genérico.

## Ampliação do catálogo Android

O catálogo Android tem 46 marcas, incluindo MUBI, Nebula, SoundCloud, Audible, Patreon, Proton Drive, Figma, Todoist, Perplexity, Claude, 1Password e Bitwarden. Os novos vetores e as cores vêm do mesmo [commit do Simple Icons](https://github.com/simple-icons/simple-icons/tree/32e030086fdc605196391aab28519b14dc4295b4/icons), sob CC0. Cada vetor conserva a cor de referência. As placas claras ou escuras foram escolhidas pelo contraste com o símbolo.

Google One usa o numeral multicolorido da [arte oficial do Google](https://ssl.gstatic.com/subscriptions/management/home/logo_one_48dp_1147f17d6d2f67ab3a9ce3c55600631b.svg) em um vetor Android com fundo transparente. Identificadores e descrições ambíguas como `AMAZON` continuam sem correspondência específica.

## Manutenção e testes

Após editar `data/subscriptions.json`, execute `python3 preview/v7/data/build-subscriptions.py` para regenerar `preview/v7/subscriptions.js` com os mesmos dados embutidos, sem fetch em runtime. Rode `node preview/v7/subscriptions.test.cjs`. O teste cobre unicidade, correspondência explícita, aliases confiáveis, colisões, descritores ambíguos, estorno, transferência e existência de SVGs. Revisar origens e licença antes de adicionar novos vetores. O campo `icon` aceita somente caminhos locais já curados: nunca inserir HTML ou paths recebidos de extrato ou API.

## Cor de referência dos serviços

Os 21 SVGs disponíveis usam `brandColor`, extraída do campo `hex` no mesmo commit do catálogo Simple Icons, com a origem registrada em `colorSource`. O atributo `fill` fica no vetor local: não há filtro CSS que invente a tonalidade. Netflix usa `#E50914`, Spotify `#1ED760`, YouTube `#FF0000` e Dropbox `#0061FF`. Marcas monocromáticas na fonte permanecem monocromáticas. Os 13 PNGs são exibidos sem tintura. São símbolos monocromáticos na cor de referência, não recriações de logos oficiais multicoloridos.

`iconBackground` escolhe Rich Black ou Platinum para o maior contraste com o símbolo (mínimo verificado de 3:1). A placa mantém a mesma cor nos dois temas para preservar a leitura e o hue da marca; tokens estão em `preview/v7/brand-colors.css`. Dados e regras financeiras não mudam.
