# Katto

Aplicativo Android de finanças pessoais em reais. Funciona com banco local, sem cadastro e sem anúncios. Criado a partir dos requisitos de 13/11/2026; a revisão visual atual usa a paleta e os exemplos enviados pelo usuário.

## O que esta versão faz

| Módulo | Comportamento implementado |
| --- | --- |
| Resumo | Saldo realizado hoje, saldo projetado, evolução dos gastos, barras do mês e anel por categoria; ordem e visibilidade dos blocos personalizáveis. |
| Extrato | Cadastro, busca, filtros, edição e exclusão de receitas/despesas de caixa; confirmação de pagamento/recebimento. |
| Agenda | Calendário mensal navegável com seleção de dia e compromissos. |
| Avisos | WorkManager diário com janela flexível; contas atrasadas ou nos próximos três dias; permissão contextual Android 13+. Ativar/desativar em Dados e privacidade. |
| Cartões | Cadastro de limite/fechamento/vencimento e escolha de cor do cartão; compra em até 360 parcelas; faturas por mês, dívida total, limite disponível e parcelas em faturas ainda pendentes; quitação integral manual. |
| Recorrências | Receitas/despesas mensais e assinaturas; geração idempotente ao abrir o mês; encerramento de novas gerações preservando histórico. |
| Categorias | Criar, renomear, escolher ícone/cor/grupo e reordenar; identificadores estáveis preservam o histórico. |
| Cofrinhos | Criar meta, guardar e resgatar; transferências alteram caixa e reserva atomicamente. |
| Investimentos | Cadastro e atualização manual de posições já existentes, com capital aplicado, valor atual e variação em reais. |
| Backup | Exportar/restaurar JSON versionado pelo seletor de arquivos do Android; validação e restauração em transação. |
| Open Finance | Endpoint protegido, widget Pluggy Connect e webhook com fila durável/worker no serviço web; login, associação de conexões e importação bancária ainda pendentes. |

O banco começa sem valores financeiros. As categorias iniciais são apenas classificações. Cadastre o saldo inicial como receita já recebida. Os exemplos financeiros do preview são demonstração e não são carregados no aplicativo.

## Preview interativo

Prepare a fonte Satoshi original uma vez, na raiz do projeto:

```bash
python3 preview/assets/fonts/fetch-fonts.py --android
```

Abra a [galeria de seis telas](preview/board.html) para comparar o layout ou o [aplicativo navegável](preview/index.html) para explorar uma tela por vez; não é necessário servidor ou instalar dependências JavaScript. Mantenha `styles.css` e `assets/` junto do HTML. A prévia funciona sem rede após preparar as fontes. Elas são ignoradas pelo Git por restrição de redistribuição da licença; [origem, hashes e licença](preview/assets/fonts/README.md) acompanham o downloader.

O preview **0.3.0** usa somente `#04704E`, `#FFF3C3`, `#DEE9E3` e `#032F32`. Os dados são fictícios, identificados como demonstração. É possível navegar, editar e selecionar categorias por grupo, reordenar os blocos do resumo, escolher modelos de cartão, explorar os gráficos e alternar o tema. As escolhas do preview ficam no navegador e não alteram o banco do Android; a seleção de categorias afeta novos lançamentos da demonstração e preserva o histórico existente.

A revisão deixou de usar Figma a pedido do usuário. O [mapa de referências atual](docs/design/references-v3.md) relaciona todos os links e anexos às decisões de layout e registra as limitações de acesso. O [sistema visual](DESIGN.md) define os tokens. A [validação atual](docs/validation-v3.md) separa inspeção do preview de verificações Android; a [validação 0.2](docs/validation-v2.md) permanece como histórico.

## Servidor de Connect Tokens

O diretório [server/](server/README.md) contém o endpoint Next.js `POST /api/connect-token`, com `pluggy-sdk` e credenciais exclusivamente server-side. Por escolha do usuário, o adaptador de login fica para uma etapa posterior: a rota retorna **401** até uma sessão real ser integrada. Informar credenciais Pluggy, sozinho, não remove essa proteção.

Configure você mesmo `CLIENT_ID` e `CLIENT_SECRET` no ambiente do servidor ou em `server/.env.local` ignorado pelo Git. Não envie esses valores no chat, APK, preview ou variáveis `NEXT_PUBLIC_*`. O backend tem instalação e validação próprias; não foi implantado e não altera os dados locais do Android. Veja a [validação do endpoint](docs/validation-connect-token.md).

Após iniciar o serviço, abra `http://127.0.0.1:3001/open-finance`. O botão solicita um token por **POST**, trata erros e carrega o widget somente depois da autorização do servidor. A tela mantém o bloqueio 401 até integrar o login e não usa tokens colados no código. A opção de incluir instituições de teste começa ativada, como no exemplo solicitado; desative-a para produção. A conclusão do widget ainda não persiste a conexão nem importa dados para o Android. [Decisões da tela](docs/design/openfinance-widget.md) e [validação](docs/validation-connect-widget.md).

O receptor local `POST /api/webhooks/pluggy` autentica notificações, confere a aplicação e grava sinais numa fila SQLite antes do ACK. Um worker separado reconsulta o Item e registra somente seu ciclo de vida, sem importar dados financeiros ou criar vínculo de usuário. Essa versão exige segredo e volume persistente; o endereço público usa o adaptador cloud abaixo. [Configuração e operação](server/WEBHOOKS.md), [ADR 0005](docs/adr/0005-durable-pluggy-webhooks.md) e [validação](docs/validation-pluggy-webhooks.md).

O [webhook HTTPS público](https://katto-pluggy-webhooks.katto-pluggy-cloud.workers.dev/api/webhooks/pluggy) foi publicado com [cloud/](cloud/README.md), usando Cloudflare Workers, D1 e Queues dentro das cotas gratuitas, sem depender deste computador ligado. Em 13/11/2026, as credenciais foram migradas para a nova aplicação Pluggy no servidor local e na nuvem, com registros ativos `all` e `item/created` e cabeçalho secreto. Os dois callbacks gerenciados da aplicação anterior foram desativados; callbacks e dados foram preservados. Os três eventos de Item são processados e os demais ignorados. Login e importação continuam pendentes. O [ADR 0006](docs/adr/0006-free-cloudflare-webhook.md) registra a escolha; a [validação cloud](docs/validation-cloud-webhook.md) documenta a migração e o teste histórico de ACK de 451 ms, anterior à troca e sem conexão bancária real.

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
- Nenhuma chave Pluggy vai ao APK. `meu.pluggy.ai` é o portal do consumidor; uma integração exige o backend descrito na especificação. Esta versão não possui permissão de Internet nem realiza chamadas bancárias.

## Segurança e backup

Os dados ficam na área privada do aplicativo; não há telemetria nem upload automático. O banco não usa criptografia adicional à proteção do sistema Android. Auto Backup do Android está desativado para evitar cópia silenciosa de dados financeiros.

O arquivo JSON exportado **não é criptografado**. Use um destino privado. A restauração substitui o banco apenas após validação integral e confirmação; salve um backup atual antes. A seleção aceita até 10 MB pela interface. Não há recuperação após desinstalação sem backup exportado. Exportação inclui a personalização do resumo, ícones/grupos das categorias e cores dos cartões. Não inclui a preferência de notificações do Android.

Avisos dependem da permissão, canal de notificações, bateria e agendador do sistema; não há garantia de horário exato. Não mostramos nomes de contas ou valores na notificação bloqueada.

## Projeto e documentação

- [Intenção e especificação de produto](docs/specs/product.md)
- [Auditoria e propostas priorizadas](docs/audit.md)
- [Contrato de Open Finance](docs/specs/openfinance.md)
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

Uso pessoal em BRL, com caixa agregado único. Sem contas múltiplas, importação OFX/CSV, sincronização, ciclos anuais de assinatura, juros/rotativo, estornos completos, cotação ou negociação de investimentos. Compras no dia do fechamento entram no ciclo atual; alguns emissores têm regras diferentes. A UI registra quitação integral da fatura; não interpreta dívida bancária automaticamente.

Investimentos são acompanhamento manual, sem recomendação financeira. Bloqueio biométrico, backup criptografado, acessibilidade em dispositivos reais, tamanho de fonte ampliado, orientação, dobráveis e publicação na Play Store precisam de uma rodada própria antes de distribuição ampla. A conexão Pluggy depende de backend autenticado, conta/contrato do provedor, consentimento e testes reais.
