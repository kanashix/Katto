# Handoff Figma — revisão 06

Arquivo: [Katto — Light & Dark](https://www.figma.com/design/qxUw5xjFH5TO1diCZfQbO9?node-id=4-2), página `06 · Katto — Light & Dark`. Estado e identificadores estão em [figma-state-v6.json](figma-state-v6.json).

Oito telas 432×960: Resumo, Extrato, Open Finance e Entrada, cada uma nos temas Light e Dark. Quatro padrões adicionais: categoria e filtros em ambos os temas. Componentes locais reutilizáveis, textos editáveis, variáveis primitivas/semânticas/geometria e estilos de texto; sem UI achatada em imagens. Manrope substitui Satoshi somente neste arquivo, por escolha expressa do usuário após consulta de disponibilidade.

No modo de protótipo, os chips Claro/Escuro alternam o par de telas; Resumo/Extrato navegam entre os dois fluxos; movimentos abrem a categoria; a ação de Open Finance abre Entrada. Salvar categoria e Aplicar filtros fecham a sobreposição. Os campos e valores são exemplos estáticos; não autentique nem informe credenciais. Os demais destinos são composição para revisão, sem implementação de negócio. O preview web contém mais telas, gráficos e interação; este arquivo é uma representação simplificada dos quatro fluxos principais.

O arquivo atual do usuário é a fonte de verdade para as alterações de design: ler antes de editar, comparar com o registro de IDs, conservar textos/posições/estilos alterados pelo usuário e aplicar somente mudanças necessárias. Mudanças de tokens devem ser refletidas no contrato de código após revisão. Não há monitoramento ou sincronização contínua automática.

Auditoria em 20/11/2026: oito raízes 432×960, temas explicitamente vinculados, 152 nós de texto em Manrope, 78 instâncias e zero preenchimentos de imagem nas telas. Fontes e vinculações foram inspecionadas pela API, além de conferência visual do board final. A auditoria estrutural não comprova execução das transições no player nem leitura assistiva.
