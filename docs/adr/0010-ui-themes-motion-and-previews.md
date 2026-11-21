# ADR 0010 — temas, movimento e previews editáveis

Status: aceito para a revisão de interface, 20/11/2026.

## Contexto

O usuário pediu UIArc como referência, temas claro/escuro, fundações em tokens, componentes e soluções reutilizáveis, análise FFmpeg e dois previews. A identidade aprovada e o app Android com backend protegido já existem.

## Decisão

Preservar quatro cores e Satoshi, usar papéis semânticos em ambos os temas e a escala de espaço 4/8/16/24/32/48/64. Sinalizar feedback com palavras/ícones, evitando depender de vermelho/verde. Manter Material 3 no Android; não instalar componentes React no código Kotlin. UIArc orienta organização e padrões, sem copiar itens Pro.

Criar preview web isolado com dados fictícios e Figma com componentes/variáveis e quatro fluxos centrais. Usar Manrope apenas no Figma por aprovação expressa, mantendo Satoshi no app/web. Conservar edições do usuário no arquivo antes de mudanças incrementais. Fluxos de autenticação dos previews são demonstrações, sem enfraquecer o serviço existente.

Documentar os frames examinados e o contrato de movimento em `animated.md`; entrada 220ms/8px, saída 160ms, resposta 120ms, padrão 180ms e movimento reduzido. Esses tempos são decisões propostas, não extração exata das referências.

## Consequências

As fundações são reaproveitáveis, mas não existe sincronização automática Figma/código. A prévia web é mais abrangente que os quatro fluxos Figma. O Android recebeu preferência persistente de tema e tokens de formas; adoção integral da composição e validação física continuam separadas da aprovação do preview. Evidência em `docs/validation-ui-v6.md`.
