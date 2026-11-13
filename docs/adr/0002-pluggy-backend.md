# ADR 0002 — Pluggy atrás de backend autenticado

- Estado: aceito para a preparação; ativação de produção pendente.
- Data: 13/11/2026.
- Contexto: o Katto será local no Android e deve preparar conexão Open Finance via Pluggy. O link Meu Pluggy é uma experiência de consumidor; o app requer integração própria. A documentação do provedor exige que as credenciais amplas sejam usadas somente em servidor seguro.

## Decisão

Manter módulo de integração desacoplado do banco e da UI. O aplicativo não conterá `CLIENT_SECRET`, API Key ou formulário para senha bancária. Um backend autenticado emitirá sessões limitadas de Connect, validará a propriedade das conexões e fará leitura/normalização dos produtos. O plugin terá estado explicitamente não configurado até que esse backend esteja disponível.

A primeira integração é somente leitura. Dados bancários serão cópias locais com origem, identidade externa e data de atualização. Importação será idempotente e preservará ajustes manuais por política explícita. Falhas do fornecedor não impedem uso manual.

## Alternativas consideradas

1. **Chaves no APK ou campo de chave na tela:** rejeitada. APK é distribuível e inspecionável; segredo no cliente expõe dados com alcance maior que uma sessão.
2. **Abrir Meu Pluggy e considerar integrado:** rejeitada. Abertura de página não implementa consentimento associado ao Katto nem contrato de dados e sincronização.
3. **Implementar cliente contra backend próprio:** escolhida. Acrescenta operação e autenticação, mas mantém a fronteira de confiança exigida pelo provedor.
4. **Deixar Open Finance ausente:** não atende à preparação pedida; adota-se contrato e estados sem simular conexão real.

## Consequências

O modo manual permanece independente de rede. Conexão real exige backend, conta/ambiente Pluggy, autenticação, callback OAuth, política de retenção, testes de sandbox e revisão de isolamento. Nenhuma credencial será solicitada para executar ou avaliar a versão local. Custo, cobertura bancária e frequência de atualização dependem do contrato escolhido com o provedor.

## Evidência e revisão

[Autenticação oficial](https://docs.pluggy.ai/en/docs/authentication) e [guia Connect](https://v2.docs.pluggy.ai/en/docs/connect-widget/authentication), consultados em 13/11/2026. Rever o contrato do fornecedor no momento da ativação e após mudanças de SDK/API. Critérios de aceite em [Open Finance](../specs/openfinance.md).
