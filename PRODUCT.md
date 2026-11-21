# Katto

<!-- impeccable:product-schema 1 -->

## Platform
android

## Stack
Kotlin e Jetpack Compose, SQLite local, Android 8 ou posterior. Componentes nativos e finanças manuais locais; Open Finance opcional usa login por e-mail, backend Cloudflare e cache privado.

## Product Purpose
Organizar o dinheiro pessoal: entender o saldo, antecipar vencimentos e acompanhar gastos, cartões, assinaturas e patrimônio.

## Capabilities and Constraints
Escopo solicitado: agenda e notificações; receitas/despesas categorizadas e projeção; recorrências; parcelas e faturas; contrato de plugin Open Finance/Pluggy; banco local; backup; gráfico; assinaturas; cofrinho; investimentos.
Sem anúncios. Escala de espaçamento 4/8/16/24/32/48/64 dp. Dados reais apenas fornecidos pelo usuário. Open Finance 0.5.0 projeta movimentos categorizados no extrato, com revisão e regras locais; conexão e atualização dependem de autenticação, consentimento e disponibilidade externa.

## Users
Hipótese desta versão: uso pessoal no Brasil, valores em reais, organização manual em um aparelho. Uso familiar, múltiplas moedas e sincronização entre dispositivos são decisões abertas.

## Evidence on Hand
Requisitos e referências fornecidos pelo usuário. O repositório remoto tinha apenas README inicial. Não havia aplicativo executável a auditar. O preview usa exemplos identificados como demonstração. O usuário substituiu o fluxo Figma por preview local na revisão 0.2.

## Product Principles
- Explicar saldo realizado, compromissos e projeção separadamente.
- Não duplicar despesa ao pagar a fatura.
- Proteger credenciais e permitir exportação dos dados.
- Oferecer ações explícitas com recuperação de erros.
