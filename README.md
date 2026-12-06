# Katto

Aplicativo Android de finanças pessoais em reais. Funciona com banco local e sem anúncios. O uso manual dispensa cadastro; Open Finance exige entrada com Google ou e-mail e senha, além do consentimento bancário. Criado a partir dos requisitos de 13/11/2026; a revisão visual atual usa a paleta e os exemplos enviados pelo usuário.

## APK Android atual — 0.46.0

[Baixar APK](downloads/Katto-0.46.0.apk) · [Google Drive](https://drive.google.com/file/d/1RmKV2whPnjxvZ7I5vWFfwXVWiT3lAUxk/view?usp=drivesdk) · [Versões e integridade](downloads/README.md).

No Resumo, selecione uma categoria no gráfico de gastos e toque em **Ver lançamentos** para abrir o Extrato filtrado. Em **Planejar → Categorias**, revise e edite as regras de categorização. Em **Assinaturas**, consulte as próximas cobranças com data e forma de pagamento. [Auditoria de design](docs/design/auditoria-categorias-2026-12-06.md).

No Android, os ícones Solar Linear e os logos coloridos do Extrato ficam centralizados na altura de cada lançamento. O cadastro de cartão mantém as ações ao alcance quando o teclado abre. Os formulários destacam a seleção com preenchimento e marca.

Em **Planejar → Investimentos**, abra uma posição para excluí-la se ela estiver sem movimentações ou arquivá-la se tiver histórico. Posições arquivadas ficam disponíveis para consulta e reativação e saem do patrimônio ativo. O backup mantém o estado de arquivamento.

Em **Dados e privacidade → Open Finance**, toque em **Entrar no Open Finance** e escolha **Entrar com Google** no navegador. Use a conta com o e-mail já autorizado para acessar as conexões existentes.

No Extrato, **Sincronizar** baixa os dados disponíveis na Pluggy. **Dados do banco** mostra o horário da última atualização da instituição confirmada na cópia local. As conexões espelhadas do Meu Pluggy seguem a atualização da conexão original. Se uma instituição falhar, o Katto sinaliza a sincronização parcial e mantém a última cópia dessa instituição.

O Open Finance identifica parcelas de cartão e recebimentos de salário quando há dados disponíveis. O Extrato concilia lançamentos manuais quando encontra uma correspondência única. Etiquetas de recorrência ajudam a identificar contas de aluguel, internet e celular.

[Prancha de estudos do ícone Reserva](preview/icon-studies/index.html) · [Referências de design](preview/icon-studies/README.md).

Abra o sino no topo para revisar possíveis duplicatas entre lançamentos manuais e bancários. Confirme o vínculo para mostrar um lançamento no Extrato ou mantenha os dois. Se uma transação ficar temporariamente ausente, o Katto conserva sua categoria e sua decisão de duplicata por 30 dias. Desconectar a instituição remove esses dados da cópia local. Use **Desfazer** no aviso de confirmação para reabrir a revisão.

Em **Dados e privacidade**, use **Importar OFX** para revisar um arquivo em reais de uma conta corrente ou poupança e escolher quais linhas salvar no aparelho. O Katto usa o identificador do banco e da conta para reconhecer uma linha já importada. Sem identificador de transação, a proteção cobre a reimportação do arquivo idêntico. Extratos de cartão e arquivos com várias contas ficam fora desta versão.

No **Resumo**, toque no ícone de informação ao lado do saldo previsto para ver o cálculo e abrir as entradas e saídas previstas. A aba **Assinaturas** calcula custo anual e média mensal a partir das recorrências. O backup guarda a frequência anual e as exclusões de linhas OFX para evitar reimportá-las. As versões anteriores do backup continuam aceitas.

Em **Assinaturas**, escolha **Cartão** ou **Pix** ao cadastrar. Toque em uma assinatura para alterar a forma de pagamento. Cadastros antigos ficam em **Forma de pagamento a definir** até receberem uma escolha. Esse agrupamento organiza as recorrências e usa o mesmo fluxo de confirmação de lançamentos do Extrato.

Em **Cartões**, compras feitas a partir do dia de fechamento entram no próximo ciclo. A data original da compra permanece registrada, e o formulário mostra o primeiro vencimento antes de salvar. A atualização corrige parcelas antigas que correspondem à regra anterior quando as faturas afetadas estão sem pagamento registrado.

Em **Configurações → Aparência**, escolha Original, Brasa, Maré ou Musgo. O modo claro, escuro ou do sistema é independente da paleta.

## O que esta versão faz

| Módulo | Comportamento implementado |
| --- | --- |
| Resumo | Saldo manual realizado, saldo projetado e saldo bancário em um cartão separado no topo, evolução dos gastos, barras do mês e anel por categoria; ordem e visibilidade dos blocos personalizáveis. |
| Extrato | Lançamentos agrupados por data, busca e filtros, status bancário compacto e revisão de categorias. |
| Agenda | Calendário mensal navegável com seleção de dia e compromissos. |
| Avisos | WorkManager diário com janela flexível; contas atrasadas ou nos próximos três dias; permissão contextual Android 13+. Ativar/desativar em Dados e privacidade. |
| Cartões | Capas personalizadas e compras em até 360 parcelas. Toque em uma parcela manual para editar descrição, valor ou categoria, ou para excluir apenas aquela parcela. Faturas com pagamento registrado preservam suas parcelas. Excluir cartão com histórico o arquiva e mantém as faturas acessíveis. |
| Recorrências | Receitas/despesas mensais e assinaturas; geração idempotente ao abrir o mês; encerramento de novas gerações preservando histórico. |
| Categorias | Criar, renomear, escolher ícone/cor/grupo e reordenar; identificadores estáveis preservam o histórico. |
| Cofrinhos | Reservas sem prazo e Metas com data, barra animada, edição e cálculo mensal em centavos. Guardar/resgatar altera caixa e reserva atomicamente; planejar não movimenta dinheiro. |
| Investimentos | Cadastro e atualização manual de posições já existentes, com capital aplicado, valor atual e variação em reais. |
| Backup | Exportar/restaurar JSON versionado pelo seletor de arquivos do Android; validação e restauração em transação. |
| Open Finance | Integração 0.4.0: login com Google ou e-mail e senha, Connect em navegador HTTPS, vínculo de Item verificado no servidor e cache bancário separado. Firebase configurado; cadastro/confirmação do titular e fluxo real ainda em validação. |

O banco começa sem valores financeiros. As categorias iniciais são apenas classificações. Cadastre o saldo inicial como receita já recebida. Os exemplos financeiros do preview são demonstração e não são carregados no aplicativo.

## Preview web atual — revisão 07

[Abra a prévia pública do Katto](https://katto-preview.pages.dev/). A prévia usa dados fictícios, Figtree em todas as telas e dígitos tabulares no Extrato.

Para testar localmente, execute `python3 -m http.server 8916 --bind 127.0.0.1 --directory preview` na raiz do repositório e abra a [prévia local](http://127.0.0.1:8916/v7/index.html). O arquivo de entrada é [preview/v7/index.html](preview/v7/index.html).

O [workflow da prévia](.github/workflows/preview.yml) publica no projeto `katto-preview` do Cloudflare Pages após mudanças em `preview/` na `main`. Ele usa os secrets `CLOUDFLARE_ACCOUNT_ID` e `CLOUDFLARE_PAGES_API_TOKEN`. Para o token, conceda `Account > Cloudflare Pages > Edit` apenas à conta que hospeda a prévia.

Um push que altera apenas este README fica fora do filtro de publicação automática.

Nova paleta: Rich Black `#0A0A11`, Platinum `#E2E7EA`, Red `#F22F16`, Black Olive `#3F3F3F`. Superfícies e divisórias usam misturas dessas cores. Vermelho marca a ação, com texto preto de contraste suficiente; receitas/despesas também têm sinal e texto. A escala de espaçamento segue 4/8/16/24/32/48/64.

O gráfico de categorias usa cores analíticas próprias, diferentes nos temas claro/escuro, com todos os rótulos, valores e percentuais. IDs iniciais mantêm suas cores; categorias personalizadas têm escolha determinística e podem reutilizar uma das oito cores. Esses tons não mudam as cores da interface ou dos cartões.

Ícones funcionais foram unificados em 41 desenhos Keyline locais, estilo stroke/rounded, grade 24 e traço de 2 px. [Origem e licença MIT](preview/v7/assets/keyline/manifest.json) acompanham os SVGs. Marcas usam símbolos próprios. O [catálogo de assinaturas](docs/design/subscription-catalog.md) tem 34 serviços, 21 logotipos locais e fallback genérico nos demais; fica acessível em Planejar → Assinaturas. A cobrança fictícia Netflix mostra a aplicação no extrato e agenda. Identificação por alias só em movimento já classificado como assinatura e com descrição inequívoca; sem chamadas externas, preços, mudança automática de categoria ou prova de contratação. O banco de referência é JSON versionado, com módulo JS derivado e busca local; Android 0.8.0 utiliza o catálogo local para identificação visual; isso não altera o processamento financeiro da Pluggy.

[Skills instaladas e decisões aplicadas](docs/design/skills-icons-chart-review.md) e [validação desta revisão](docs/validation-charts-subscriptions.md) registram origem, uso e limites.

Os três componentes EaseUI foram adaptados em React/Motion como ilhas: **Expandable Tabs** na navegação, **Tabs** nos filtros do extrato e **Theme Toggle** nos controles de aparência. O restante da demonstração permanece HTML/JS. [Origem, licença, instalação e build](docs/design/easeui-integration.md) explicam a adaptação dos comandos shadcn fornecidos. O bundle é local, sem CDN em tempo de execução. Recompile com `pnpm --dir preview/easeui install --frozen-lockfile --ignore-scripts` e `pnpm --dir preview/easeui build`; `pnpm --dir preview/easeui typecheck` valida TypeScript.

Dados e login são fictícios, as escolhas ficam no navegador e não alteram contas reais. A implementação web é independente; a identidade e o catálogo foram adotados no Android 0.8.0. Backend e Figma histórico permanecem independentes. Veja [validação da revisão 07](docs/validation-ui-v7.md) e [movimento atualizado](animated.md).

## Previews da revisão UI/UX 06

- [Figma editável — temas claro e escuro](https://www.figma.com/design/qxUw5xjFH5TO1diCZfQbO9?node-id=4-2): quatro fluxos (Resumo, Extrato, Open Finance e Entrada), oito telas, componentes locais e padrões de categoria/filtros. Manrope foi aprovada pelo usuário somente no Figma; naquela revisão, app e web usavam Satoshi.
- [Preview web interativo](preview/v6/index.html): dashboard, gráficos, extrato, agenda, cartões, categorias, reordenação e fluxos demonstrativos de conexão/entrada. Dados fictícios, armazenamento somente no navegador, sem chamadas bancárias ou autenticação real.

Prepare Satoshi para o preview com `python3 preview/assets/fonts/fetch-fonts.py`. Na raiz do projeto, execute `python3 -m http.server 8916 --bind 127.0.0.1 --directory preview` e abra [o preview local](http://127.0.0.1:8916/v6/index.html). A URL depende do servidor local em execução; não é hospedagem pública. As fontes têm origem, hashes e licença em [fonts/README.md](preview/assets/fonts/README.md); os binários não são redistribuídos no Git.

A revisão mantém a paleta estrita e espaçamento 4/8/16/24/32/48/64. Claro, Escuro e Sistema persistem no navegador e agora também no Android em Dados e privacidade. Componentes web consomem tokens semânticos de cor, feedback, borda, raio, sombra, espaço e movimento. O Android recebeu seleção de aparência e tokens de formas; a composição visual completa da proposta web/Figma ainda depende de adoção e validação nativa.

[Decisões e análise da UIArc](docs/design/ui-review-v6.md), [contrato de movimento](animated.md), [handoff Figma](docs/design/figma-v6.md) e [validação web](docs/validation-ui-v6-web.md) documentam a proposta. Os vídeos fornecidos foram amostrados com FFmpeg; os tempos de movimento são decisões do Katto, não medições exatas das curvas dos vídeos. Antes de alterar movimento, consulte `animated.md`, conforme [AGENTS.md](AGENTS.md).

As edições feitas pelo usuário no Figma são preservadas: leia o arquivo atual antes de uma sincronização e aplique mudanças incrementais. Não existe sincronização automática em segundo plano. O Figma representa os fluxos principais com estrutura simplificada; não é uma captura idêntica de todas as telas da web.

Validação desta rodada: 88 testes Android passaram, lint sem ocorrências e APK debug compilado; checks web de temas, persistência, filtros, modal/foco, movimento reduzido e tokens passaram. A revisão independente não encontrou overflow horizontal nas larguras testadas nem alvos habilitados menores que 44×44 px nas nove telas verificadas. Faltam leitor de tela, fonte ampliada, toque e renderização em Android físico. Consulte [evidência e limites](docs/validation-ui-v6.md).

As [prévias anteriores](preview/board.html) e o [mapa de referências original](docs/design/references-v3.md) permanecem como histórico.

## Open Finance no Android

A implementação 0.4.0 usa o serviço TypeScript em [cloud/](cloud/README.md). O Android abre o login por e-mail no navegador; um código de uso único, protegido por PKCE, retorna ao aparelho. O servidor verifica assinatura, validade e e-mail confirmado no Firebase, além da lista de acesso autorizada. A sessão do aparelho fica protegida pelo Android Keystore. Sem configuração do provedor, o login responde 503 e permanece fechado.

Depois de entrar, o app solicita uma sessão Connect e abre a experiência oficial Pluggy em HTTPS. Apenas o servidor emite o Connect Token, deriva a identidade do usuário e confirma a propriedade do Item na API da Pluggy. O widget usa instituições de produção, com sandbox desativado. Credenciais bancárias são tratadas pelo fluxo da instituição e da Pluggy.

Contas e transações são consultadas pelo servidor e sincronizadas em um cache privado separado do banco manual. A troca do snapshot é atômica após todas as páginas e a confirmação de uma versão estável do Item. Valores e moedas são preservados; não existe conversão cambial inventada. Na versão 0.5.0, os movimentos bancários aparecem no extrato e despesas confirmadas em BRL participam dos gráficos. Saldo bancário e caixa manual permanecem separados. Transferências próprias identificadas, pagamentos de fatura, principal de investimentos/empréstimos e créditos de cartão não viram consumo ou salário automaticamente. Estornos ficam identificados no extrato; não há conciliação automática de estorno com a compra original. Toque num movimento para corrigir sua categoria e, opcionalmente, usar uma regra na mesma descrição e direção. Casos sem categoria confiável ficam em **A classificar**. Um registro manual equivalente pode ser vinculado explicitamente, um a um: ambos continuam visíveis, mas o bancário vinculado não é somado novamente aos gráficos. O vínculo pode ser desfeito. Não se deduplica só por valor/data.

O app tenta atualizar ao abrir/retomar (intervalo mínimo de cinco minutos) e a cada hora em segundo plano, com internet e bateria suficiente. O Android pode adiar tarefas; a Pluggy pode disponibilizar os dados apenas diariamente conforme o plano. Há botão **Atualizar bancos** no extrato e opção para desativar a atualização automática em Open Finance.

O cache e as correções/regras bancárias não entram no backup JSON; sair remove sessão e cache locais. Remover uma conexão é uma operação distinta, que também solicita exclusão no provedor.

Configure `CLIENT_ID`, `CLIENT_SECRET` e `PLUGGY_WEBHOOK_SECRET` apenas no servidor. Para o login, configure `AUTH_PROVIDER=firebase`, `FIREBASE_PROJECT_ID`, `FIREBASE_API_KEY` e `AUTH_ALLOWED_EMAIL_SHA256`. O último campo é o SHA-256 do e-mail permitido, normalizado em minúsculas; não registre o endereço em Git. A chave pública Firebase identifica o projeto no navegador; os segredos Pluggy nunca saem do servidor. Veja [contrato e configuração](docs/specs/openfinance.md).

O [webhook HTTPS](https://katto-pluggy-webhooks.katto-pluggy-cloud.workers.dev/api/webhooks/pluggy) já possui implantação histórica na Cloudflare Workers com D1 e Queues. O receptor confirma a gravação durável antes do ACK e processa o Item fora da requisição. Migrações e publicação da integração 0.4.0 estão registradas no [relatório de validação](docs/validation-openfinance-v4.md); a existência do webhook não comprova login ou sincronização bancária real.

O diretório [server/](server/README.md) preserva o protótipo Next.js anterior. Ele continua fechado por padrão e não é o backend usado pelo aplicativo Android. Não é necessário executar esse protótipo para usar o serviço cloud.

## Executar e compilar

Requisitos: JDK 17 ou 21, Android SDK API 35 e Build Tools 35.0.0, acesso às dependências Maven/Google e Gradle 8.9 (wrapper com SHA256). Android mínimo: 8.0 / API 26; target: API 35.

1. Abra a pasta no Android Studio ou configure `JAVA_HOME` e `ANDROID_HOME`.
2. Para SDK em outro caminho, crie `local.properties` com `sdk.dir=/caminho/do/android-sdk`. Esse arquivo não entra no Git.
3. Execute:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug --no-daemon
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

O APK de desenvolvimento usa a assinatura debug do ambiente de build. Uma distribuição estável exige assinatura de release própria e incremento de versão. Não publique chaves de assinatura, bancos pessoais, backups ou credenciais no Git.

## Dados e decisões

- Kotlin, Compose e componentes Material 3 mantêm navegação, teclado, acessibilidade e tema coerentes com Android.
- SQLite privado com tabelas por entidade e corpo JSON validado reduz o número de ferramentas de geração no MVP. Transações protegem parcelas, movimentos de patrimônio e restauração. O banco de finanças usa o esquema SQLite v4. O backup exporta a versão 6 e aceita as versões 1 a 6. A restauração preserva os vencimentos gravados em backups v6. A data opcional preserva os cofrinhos anteriores como reservas sem prazo.
- Dinheiro é `Long` em centavos, BRL. A divisão de parcelas distribui o resto de forma determinística, sem ponto flutuante.
- `date` é a data civil de competência/vencimento; `settledOn` registra a liquidação real de caixa quando aplicável. A data original da compra fica em `purchaseDate`, quando disponível. A fatura tem competência própria em `invoiceMonth`; pagar hoje altera o caixa hoje.
- Compras no cartão são despesas por competência da parcela. O pagamento é transferência de caixa e não repete consumo. O limite disponível considera todas as faturas abertas, inclusive parcelas futuras.
- Cofrinhos continuam no patrimônio, mas saem do caixa disponível. Posições de investimento representam patrimônio anterior informado; ajustá-las não cria entradas/saídas no caixa.
- Recorrências mensais começam no mês de criação e ajustam dias 29–31 ao último dia válido. Excluir uma ocorrência não a recria ao reabrir o mês. Encerrar a regra preserva ocorrências já materializadas; remova previsões indesejadas pelo extrato.
- Tema claro e escuro com os quatro HEX da prancha, Figtree no Android e espaçamento 4/8/16/24/32/48/64 dp. Ícones, sinais, contornos e rótulos distinguem categorias e estados sem adicionar cores. Referências web orientam interações, sem incorporar componentes React no Android.
- Nenhuma credencial Pluggy vai ao APK. A permissão de Internet atende exclusivamente à integração opcional; dados manuais continuam locais. O Android acessa a API própria, que consulta a Pluggy no servidor.

## Segurança e backup

Os dados manuais ficam na área privada do aplicativo; não há telemetria nem upload automático desses lançamentos. Ao usar Open Finance, autenticação e consultas passam pelo Firebase, pelo backend Katto e pela Pluggy conforme o consentimento. O banco não usa criptografia adicional à proteção do sistema Android. Auto Backup do Android está desativado para evitar cópia silenciosa de dados financeiros.

O arquivo JSON exportado **não é criptografado**. Use um destino privado. A restauração substitui o banco apenas após validação integral e confirmação; salve um backup atual antes. A seleção aceita até 10 MB pela interface. Não há recuperação após desinstalação sem backup exportado. Exportação inclui a personalização do resumo, ícones/grupos das categorias e cores dos cartões. Não inclui a preferência de notificações do Android.

Avisos dependem da permissão, canal de notificações, bateria e agendador do sistema; não há garantia de horário exato. Não mostramos nomes de contas ou valores na notificação bloqueada.

## Projeto e documentação

- [Intenção e especificação de produto](docs/specs/product.md)
- [Auditoria e propostas priorizadas](docs/audit.md)
- [Contrato de Open Finance](docs/specs/openfinance.md)
- [Validação do extrato 0.5.0](docs/validation-bank-ledger-v5.md)
- [Validação integrada 0.4.0 e pendências](docs/validation-openfinance-v4.md)
- [ADRs](docs/adr/)
- [Padrões de implementação](docs/standards.md)
- [Sistema visual](DESIGN.md)
- [Revisão visual e todas as referências atuais](docs/design/references-v3.md)
- [Revisão visual 0.2, histórica](docs/design/review-v2.md)
- [Decisão de backend Pluggy](docs/adr/0003-connect-token-backend.md)
- [Preview interativo](preview/index.html)
- [Figma anterior, somente histórico](docs/design/figma.md)
- [Validação atual e limites observados](docs/validation-v3.md)
- [Validação histórica 0.2](docs/validation-v2.md)
- [Validação histórica 0.1](docs/validation.md)
- [Changelog](CHANGELOG.md)

O diretório `app/src/main/java/dev/katto/app` separa domínio (`Finance`), persistência (`FinanceStore`), lembretes, contrato de plugin, tema e telas. As especificações incluem propostas para próximas versões; a tabela acima e o relatório de validação indicam o que foi efetivamente entregue.

## Limites e evolução

Uso pessoal em BRL, com caixa agregado único. Sem consolidação de contas bancárias no caixa manual, importação OFX/CSV, sincronização de lançamentos manuais, ciclos anuais de assinatura, juros/rotativo, estornos completos, cotação ou negociação de investimentos. Compras no dia do fechamento entram no ciclo atual; alguns emissores têm regras diferentes. A UI registra quitação integral da fatura; não interpreta dívida bancária automaticamente.

Investimentos são acompanhamento manual, sem recomendação financeira. Bloqueio biométrico, backup criptografado, acessibilidade em dispositivos reais, tamanho de fonte ampliado, orientação, dobráveis e publicação na Play Store precisam de uma rodada própria antes de distribuição ampla. A conexão Pluggy depende de backend autenticado, conta/contrato do provedor, consentimento e testes reais.

## Hooks de design no ambiente local

O detector Impeccable está habilitado em `.impeccable/config.json`. A instalação local foi conectada ao Codex em `.codex/hooks.json`, com link para a skill instalada; esses caminhos e o consentimento local não são publicados no Git. A aprovação do usuário já está registrada no Codex para os eventos do plugin PostToolUse/Stop. O teste direto do hook foi executado e retornou `skipped: native-platform` para o projeto Android: o scanner Impeccable não analisa Kotlin. Android é validado por Gradle, lint, testes e revisão independente, sem simular cobertura do detector web. Em outro computador, instale a skill para o Codex e execute `$impeccable hooks on` novamente.

Os logotipos de assinatura disponíveis no preview usam as cores de referência dos serviços, com fundo neutro escolhido por contraste; veja a origem e os limites no documento do catálogo.
