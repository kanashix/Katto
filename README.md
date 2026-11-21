# Katto

Aplicativo Android de finanças pessoais em reais. Funciona com banco local e sem anúncios. O uso manual dispensa cadastro; Open Finance exige login por e-mail e consentimento bancário. Criado a partir dos requisitos de 13/11/2026; a revisão visual atual usa a paleta e os exemplos enviados pelo usuário.

## APK Android atual — 0.10.0

[Baixar APK](downloads/Katto-0.10.0.apk) · [Google Drive](https://drive.google.com/file/d/1FA00SdFGlgbQMxDXTs-XRcWPRG1OGvzo/view?usp=drivesdk). O prazo agora é escolhido em um calendário Material3. A edição também permite excluir metas/cofrinhos com confirmação: o saldo retorna ao caixa como transferência e o histórico permanece. [Decisão](docs/adr/0012-goal-calendar-and-deletion.md) · [Validação 0.10.0](docs/validation-v10.md). A versão 0.9.0 adiciona **Metas** dentro de Cofrinhos: objetivo, prazo, barra animada e reserva mensal sugerida, com edição que preserva o saldo. A identidade Android inclui a nova paleta claro/escuro, gráficos com cores por categoria, navegação expansível, Keyline e catálogo de 34 assinaturas/21 marcas coloridas. Os padrões EaseUI foram adaptados em Compose, sem incorporar React no Android.

Metas divide o valor restante pelos meses até o prazo, incluindo este mês e o mês final, com arredondamento para cima no centavo. Sem rendimento estimado ou aporte automático. [Decisão](docs/adr/0011-goals-and-monthly-funding.md) · [UI e movimento](docs/design/goals-v9.md) · [Revisão de ícones](docs/design/icons-v9.md) · [Validação 0.9.0](docs/validation-v9.md).

O APK não é depurável e usa o mesmo certificado da distribuição anterior para permitir atualização sem desinstalar. A chave é de desenvolvimento para sideload pessoal, sem configuração de publicação em loja. [SHA-256 e instruções](downloads/README.md).

Em 0.10.0 passaram 123 testes Android, lint debug/release e build release. Na versão 0.8.0 foram corrigidos problemas de backup, concorrência, recorrências e gravação/retorno de formulários. [Revisão de segurança](docs/security-review-v8.md) · [Validação independente](docs/validation-v8.md). Passaram 103 testes Android, lint debug/release, build, 135 testes cloud e smokes simulados. Consulta OSV de 69 coordenadas Maven e audit npm sem avisos registrados nessa consulta. Não equivale a garantia de ausência de vulnerabilidades.

A tentativa em emulador sem KVM não produziu execução/captura estável. Android físico, TalkBack, fontes ampliadas, lembretes em aparelho e consentimento bancário real continuam pendentes. O app inicia sem dados financeiros de demonstração.

## O que esta versão faz

| Módulo | Comportamento implementado |
| --- | --- |
| Resumo | Saldo realizado hoje, saldo projetado, evolução dos gastos, barras do mês e anel por categoria; ordem e visibilidade dos blocos personalizáveis. |
| Extrato | Movimentos manuais e Open Finance em uma lista; filtros por origem e categoria a revisar, atualização bancária e correção de categoria com regras locais. |
| Agenda | Calendário mensal navegável com seleção de dia e compromissos. |
| Avisos | WorkManager diário com janela flexível; contas atrasadas ou nos próximos três dias; permissão contextual Android 13+. Ativar/desativar em Dados e privacidade. |
| Cartões | Cadastro de limite/fechamento/vencimento e escolha de cor do cartão; compra em até 360 parcelas; faturas por mês, dívida total, limite disponível e parcelas em faturas ainda pendentes; quitação integral manual. |
| Recorrências | Receitas/despesas mensais e assinaturas; geração idempotente ao abrir o mês; encerramento de novas gerações preservando histórico. |
| Categorias | Criar, renomear, escolher ícone/cor/grupo e reordenar; identificadores estáveis preservam o histórico. |
| Cofrinhos | Reservas sem prazo e Metas com data, barra animada, edição e cálculo mensal em centavos. Guardar/resgatar altera caixa e reserva atomicamente; planejar não movimenta dinheiro. |
| Investimentos | Cadastro e atualização manual de posições já existentes, com capital aplicado, valor atual e variação em reais. |
| Backup | Exportar/restaurar JSON versionado pelo seletor de arquivos do Android; validação e restauração em transação. |
| Open Finance | Integração 0.4.0: login por e-mail, Connect em navegador HTTPS, vínculo de Item verificado no servidor e cache bancário separado. Firebase configurado; cadastro/confirmação do titular e fluxo real ainda em validação. |

O banco começa sem valores financeiros. As categorias iniciais são apenas classificações. Cadastre o saldo inicial como receita já recebida. Os exemplos financeiros do preview são demonstração e não são carregados no aplicativo.

## Preview web atual — revisão 07

A revisão atual usa **somente preview web**, conforme pedido do usuário. Abra [a prévia interativa 07](http://127.0.0.1:8916/v7/index.html) após iniciar o servidor na raiz: `python3 -m http.server 8916 --bind 127.0.0.1 --directory preview`. O arquivo é [preview/v7/index.html](preview/v7/index.html); a URL depende do servidor local em execução.

Nova paleta: Rich Black `#0A0A11`, Platinum `#E2E7EA`, Red `#F22F16`, Black Olive `#3F3F3F`. Superfícies e divisórias usam misturas dessas cores. Vermelho marca a ação, com texto preto de contraste suficiente; receitas/despesas também têm sinal e texto. Satoshi e escala 4/8/16/24/32/48/64 preservadas.

O gráfico de categorias usa cores analíticas próprias, diferentes nos temas claro/escuro, com todos os rótulos, valores e percentuais. IDs iniciais mantêm suas cores; categorias personalizadas têm escolha determinística e podem reutilizar uma das oito cores. Esses tons não mudam as cores da interface ou dos cartões.

Ícones funcionais foram unificados em 41 desenhos Keyline locais, estilo stroke/rounded, grade 24 e traço de 2 px. [Origem e licença MIT](preview/v7/assets/keyline/manifest.json) acompanham os SVGs. Marcas usam símbolos próprios. O [catálogo de assinaturas](docs/design/subscription-catalog.md) tem 34 serviços, 21 logotipos locais e fallback genérico nos demais; fica acessível em Planejar → Assinaturas. A cobrança fictícia Netflix mostra a aplicação no extrato e agenda. Identificação por alias só em movimento já classificado como assinatura e com descrição inequívoca; sem chamadas externas, preços, mudança automática de categoria ou prova de contratação. O banco de referência é JSON versionado, com módulo JS derivado e busca local; Android 0.8.0 utiliza o catálogo local para identificação visual; isso não altera o processamento financeiro da Pluggy.

[Skills instaladas e decisões aplicadas](docs/design/skills-icons-chart-review.md) e [validação desta revisão](docs/validation-charts-subscriptions.md) registram origem, uso e limites.

Os três componentes EaseUI foram adaptados em React/Motion como ilhas: **Expandable Tabs** na navegação, **Tabs** nos filtros do extrato e **Theme Toggle** nos controles de aparência. O restante da demonstração permanece HTML/JS. [Origem, licença, instalação e build](docs/design/easeui-integration.md) explicam a adaptação dos comandos shadcn fornecidos. O bundle é local, sem CDN em tempo de execução. Recompile com `pnpm --dir preview/easeui install --frozen-lockfile --ignore-scripts` e `pnpm --dir preview/easeui build`; `pnpm --dir preview/easeui typecheck` valida TypeScript.

Dados e login são fictícios, as escolhas ficam no navegador e não alteram contas reais. A implementação web é independente; a identidade e o catálogo foram adotados no Android 0.8.0. Backend e Figma histórico permanecem independentes. Veja [validação da revisão 07](docs/validation-ui-v7.md) e [movimento atualizado](animated.md).

## Previews da revisão UI/UX 06

- [Figma editável — temas claro e escuro](https://www.figma.com/design/qxUw5xjFH5TO1diCZfQbO9?node-id=4-2): quatro fluxos (Resumo, Extrato, Open Finance e Entrada), oito telas, componentes locais e padrões de categoria/filtros. Manrope foi aprovada pelo usuário somente no Figma; app e web mantêm Satoshi.
- [Preview web interativo](preview/v6/index.html): dashboard, gráficos, extrato, agenda, cartões, categorias, reordenação e fluxos demonstrativos de conexão/entrada. Dados fictícios, armazenamento somente no navegador, sem chamadas bancárias ou autenticação real.

Prepare Satoshi uma vez com `python3 preview/assets/fonts/fetch-fonts.py --android`. Na raiz do projeto, execute `python3 -m http.server 8916 --bind 127.0.0.1 --directory preview` e abra [o preview local](http://127.0.0.1:8916/v6/index.html). A URL depende do servidor local em execução; não é hospedagem pública. As fontes têm origem, hashes e licença em [fonts/README.md](preview/assets/fonts/README.md); os binários não são redistribuídos no Git.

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
python3 preview/assets/fonts/fetch-fonts.py --android
./gradlew testDebugUnitTest lintDebug assembleDebug --no-daemon
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

O APK de desenvolvimento usa a assinatura debug do ambiente de build. Uma distribuição estável exige assinatura de release própria e incremento de versão. Não publique chaves de assinatura, bancos pessoais, backups ou credenciais no Git.

## Dados e decisões

- Kotlin, Compose e componentes Material 3 mantêm navegação, teclado, acessibilidade e tema coerentes com Android.
- SQLite privado com tabelas por entidade e corpo JSON validado reduz o número de ferramentas de geração no MVP. Transações protegem parcelas, movimentos de patrimônio e restauração. Schema SQLite permanece na versão 2; backup exporta versão 4 e aceita versões 1, 2, 3 e 4. A data opcional preserva os cofrinhos anteriores como reservas sem prazo.
- Dinheiro é `Long` em centavos, BRL. A divisão de parcelas distribui o resto de forma determinística, sem ponto flutuante.
- `date` é a data civil de competência/vencimento; `settledOn` registra a liquidação real de caixa quando aplicável. Fatura tem competência própria em `invoiceMonth`; pagar hoje altera o caixa hoje.
- Compras no cartão são despesas por competência da parcela. O pagamento é transferência de caixa e não repete consumo. O limite disponível considera todas as faturas abertas, inclusive parcelas futuras.
- Cofrinhos continuam no patrimônio, mas saem do caixa disponível. Posições de investimento representam patrimônio anterior informado; ajustá-las não cria entradas/saídas no caixa.
- Recorrências mensais começam no mês de criação e ajustam dias 29–31 ao último dia válido. Excluir uma ocorrência não a recria ao reabrir o mês. Encerrar a regra preserva ocorrências já materializadas; remova previsões indesejadas pelo extrato.
- Tema claro e escuro com os quatro HEX da prancha, Satoshi original e espaçamento 4/8/16/24/32/48/64 dp. Ícones, sinais, contornos e rótulos distinguem categorias e estados sem adicionar cores. Referências web orientam interações, sem incorporar componentes React no Android.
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
