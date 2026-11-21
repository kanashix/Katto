# Instruções de projeto — Katto

- Antes de projetar ou alterar animações, transições, gestos e feedback visual, leia [animated.md](animated.md). Os valores nele são tokens propostos e devem ser validados na plataforma. Atualize o documento ao alterar o comportamento.
- A revisão web `preview/v7/` usa a nova paleta aprovada em 20/11/2026: Rich Black `#0A0A11`, Platinum `#E2E7EA`, Red `#F22F16` e Black Olive `#3F3F3F`, com superfícies neutras derivadas. Esta substituição vale apenas para a revisão web; não sincronize Android/Figma sem pedido.
- Gráficos da revisão web usam paleta analítica própria em `preview/v7/tokens.json`, com cores estáveis por ID de categoria, legenda completa e seleção por teclado. Cores de dados e logotipos são exceções intencionais à paleta da interface. Não inferir assinatura ou trocar categoria financeira por causa de um ícone. Catálogo e limites em `docs/design/subscription-catalog.md`.
- Nos artefatos anteriores e no Android, preserve os temas claro/escuro e a paleta aprovada `#04704E`, `#FFF3C3`, `#DEE9E3`, `#032F32`. Use tokens semânticos para cores, estados, bordas, sombras e raios; não dependa somente de cor para comunicar significado.
- Use a escala de espaçamento `4, 8, 16, 24, 32, 48, 64` em px na web e dp no Android. Reutilize componentes e padrões de login, formulários, filtros e diálogos; justifique exceções de plataforma.
- Respeite `prefers-reduced-motion`, as configurações Android, navegação por teclado, foco, TalkBack e fontes ampliadas. Preserve a origem e o estado de dados financeiros e evite animações que ocultem valores.
- Antes de atualizar qualquer frame do Figma, leia as alterações atuais do usuário e trabalhe incrementalmente; não substitua nem descarte edições sem instrução expressa. Registre decisões, testes e limitações no README/changelog.
- Sem anúncios. Segredos, dados financeiros reais, vídeos de referência e quadros extraídos não entram no Git nem são enviados a serviços externos sem autorização específica.
