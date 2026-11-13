# Intenção e padrões de implementação

## Intenção
Permitir registrar e prever compromissos financeiros sem exigir serviço externo. A confiança depende de números reproduzíveis e rótulos que indiquem a diferença entre previsão, competência e dinheiro realizado.

## Contratos
- Valores em centavos inteiros, sempre positivos nas entidades; tipo e sentido representam entrada/saída. Zero só em totais patrimoniais permitidos.
- Datas civis ISO 8601. Não converter vencimentos em instantes UTC para exibição.
- Identificadores estáveis; categorias são referenciadas por ID, não pelo nome.
- Operações de vários registros usam transações. Não atualizar patrimônio sem seu lançamento de transferência.
- Backup: formato, versão e moeda explícitos; rejeitar tipos, duplicatas, referências e datas inválidas antes de substituir qualquer dado. Nenhuma exceção deve revelar conteúdo financeiro em logs.
- Recorrências materializadas mantêm IDs estáveis; exclusão de ocorrência é lembrada no backup.

## Camadas
- `Finance.kt`: domínio puro; sem Android, SQL, rede ou UI.
- `FinanceStore.kt`: persistência, serialização, validação integral e transações; não depende de Compose.
- `Reminders.kt`: integração com WorkManager e notificações sem dados sensíveis.
- `OpenFinance.kt`: interface inativa; futura implementação deve depender de backend autenticado, nunca de segredo embutido.
- UI: componentes Material, textos em português, operações de banco em `Dispatchers.IO`, erros recuperáveis e listas em `LazyColumn`.

## UI
Tokens 4/8/16/24/32/48/64 dp, cores semânticas e fonte em sp. Ações com ícone têm descrição; controles nativos fornecem papéis de acessibilidade. Gráficos apresentam valores textuais equivalentes. Ordem pode ser alterada por botões, sem exigir arrastar. Respeitar insets do Android e do teclado.

## Mudanças
Use commits com intenção: `feat(finance): ...`, `fix(ledger): ...`, `docs(architecture): ...`. Explique o comportamento final e a razão. Atualize README quando execução, dados ou limites mudarem; CHANGELOG quando o usuário perceber a alteração. Uma mudança de contrato pede nova ADR ou substituição explícita da anterior.

## Verificação
Execute `./gradlew testDebugUnitTest lintDebug assembleDebug`. Testes devem cobrir invariantes financeiros e falhas de restauração, não apenas repetir a implementação. Para UI, usar Android real/emulado e registrar origem da captura. Testar tema claro/escuro, fonte ampliada, persistência após reinício e negação de permissão. Falhas e limitações não viram sucesso por falta de ferramenta.

O currículo de engenharia de IA indicado nas instruções não foi aplicado como arquitetura: este aplicativo não executa modelos de IA. O método de linha de base, casos representativos e de borda e evidência reproduzível é atendido pelos testes de domínio e persistência, sem acrescentar serviços de IA desnecessários.
