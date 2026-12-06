# Katto

<!-- impeccable:product-schema 1 -->

## Platform
android

## Stack
Kotlin e Jetpack Compose, SQLite local e Android 8 ou posterior. O Open Finance é opcional e usa entrada com Google ou e-mail e senha, backend Cloudflare e cache privado no aparelho.

## Product Purpose
Organizar o dinheiro pessoal: entender o saldo, antecipar vencimentos e acompanhar gastos, cartões, assinaturas e patrimônio.

## Capabilities and Constraints
Escopo solicitado: agenda e notificações; receitas/despesas categorizadas e projeção; recorrências; parcelas e faturas; contrato de plugin Open Finance/Pluggy; banco local; backup; gráfico; assinaturas; cofrinho; investimentos.
Sem anúncios. Escala de espaçamento 4/8/16/24/32/48/64 dp. O Extrato mostra movimentos bancários categorizados, com revisão e regras locais. Conexão e atualização dependem de autenticação, consentimento e disponibilidade externa.

## Users
Hipótese desta versão: uso pessoal no Brasil, valores em reais, organização manual em um aparelho. Uso familiar, múltiplas moedas e sincronização entre dispositivos são decisões abertas.

## Evidence on Hand
O repositório inclui o Android, a prévia v7 com dados fictícios, o Worker de Open Finance e um servidor Next.js de referência. As verificações locais usam dados de teste. [Validação e versões do Android](downloads/README.md).

## Product Principles
- Explicar saldo realizado, compromissos e projeção separadamente.
- Não duplicar despesa ao pagar a fatura.
- Proteger credenciais e permitir exportação dos dados.
- Oferecer ações explícitas com recuperação de erros.
