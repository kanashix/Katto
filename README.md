# Katto

Aplicativo Android de finanças pessoais em reais. Funciona com banco local e sem anúncios. O uso manual dispensa cadastro; Open Finance exige login por e-mail e consentimento bancário. Criado a partir dos requisitos de 13/11/2026; a revisão visual atual usa a paleta e os exemplos enviados pelo usuário.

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
| Cofrinhos | Criar meta, guardar e resgatar; transferências alteram caixa e reserva atomicamente. |
| Investimentos | Cadastro e atualização manual de posições já existentes, com capital aplicado, valor atual e variação em reais. |
| Backup | Exportar/restaurar JSON versionado pelo seletor de arquivos do Android; validação e restauração em transação. |
| Open Finance | Integração 0.4.0: login por e-mail, Connect em navegador HTTPS, vínculo de Item verificado no servidor e cache bancário separado. Firebase configurado; cadastro/confirmação do titular e fluxo real ainda em validação. |

O banco começa sem valores financeiros. As categorias iniciais são apenas classificações. Cadastre o saldo inicial como receita já recebida. Os exemplos financeiros do preview são demonstração e não são carregados no aplicativo.

## Preview interativo

Prepare a fonte Satoshi original uma vez, na raiz do projeto:

```bash
python3 preview/assets/fonts/fetch-fonts.py --android
```

Abra a [galeria de seis telas](preview/board.html) para comparar o layout ou o [aplicativo navegável](preview/index.html) para explorar uma tela por vez; não é necessário servidor ou instalar dependências JavaScript. Mantenha `styles.css` e `assets/` junto do HTML. A prévia funciona sem rede após preparar as fontes. Elas são ignoradas pelo Git por restrição de redistribuição da licença; [origem, hashes e licença](preview/assets/fonts/README.md) acompanham o downloader.

O preview **0.3.0** usa somente `#04704E`, `#FFF3C3`, `#DEE9E3` e `#032F32`. Os dados são fictícios, identificados como demonstração. É possível navegar, editar e selecionar categorias por grupo, reordenar os blocos do resumo, escolher modelos de cartão, explorar os gráficos e alternar o tema. As escolhas do preview ficam no navegador e não alteram o banco do Android; a seleção de categorias afeta novos lançamentos da demonstração e preserva o histórico existente.

A revisão deixou de usar Figma a pedido do usuário. O [mapa de referências atual](docs/design/references-v3.md) relaciona todos os links e anexos às decisões de layout e registra as limitações de acesso. O [sistema visual](DESIGN.md) define os tokens. A [validação atual](docs/validation-v3.md) separa inspeção do preview de verificações Android; a [validação 0.2](docs/validation-v2.md) permanece como histórico.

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
- SQLite privado com tabelas por entidade e corpo JSON validado reduz o número de ferramentas de geração no MVP. Transações protegem parcelas, movimentos de patrimônio e restauração. Schema do banco e do backup estão na versão 2; a migração preserva o banco anterior e a importação continua aceitando backups da versão 1.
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
