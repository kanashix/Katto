# Proposta editável no Figma

Arquivo: [Katto — Android](https://www.figma.com/design/yQpGDrRJlohQTJHxwgpxga). Data: 13/11/2026.

## Estado da entrega

Foram criadas seis telas com texto, hierarquia de auto layout, vetores e instâncias de componentes editáveis. A inspeção estrutural contou 87 instâncias, 190 textos e zero fills de imagem nas telas; nenhuma tela foi importada como screenshot achatado.

A primeira inspeção visual encontrou cortes de rótulos em contêineres horizontais com altura de 1 px. O limite de ferramentas do plano Figma Starter impediu a chamada seguinte de correção. Portanto, o estado inicial **não foi aprovado visualmente**. O script idempotente de correção foi preparado em `repair-figma.js` neste diretório. O resultado de eventual nova tentativa deve ser registrado abaixo antes de apresentar o Figma como final validado.

## Telas e navegação

| Tela | Node ID | Link direto |
| --- | --- | --- |
| Resumo | `5:1016` | [Abrir](https://www.figma.com/design/yQpGDrRJlohQTJHxwgpxga?node-id=5-1016) |
| Extrato | `5:1097` | [Abrir](https://www.figma.com/design/yQpGDrRJlohQTJHxwgpxga?node-id=5-1097) |
| Agenda | `5:1160` | [Abrir](https://www.figma.com/design/yQpGDrRJlohQTJHxwgpxga?node-id=5-1160) |
| Cartões | `5:1223` | [Abrir](https://www.figma.com/design/yQpGDrRJlohQTJHxwgpxga?node-id=5-1223) |
| Planejar | `5:1286` | [Abrir](https://www.figma.com/design/yQpGDrRJlohQTJHxwgpxga?node-id=5-1286) |
| Categorias | `5:1342` | [Abrir](https://www.figma.com/design/yQpGDrRJlohQTJHxwgpxga?node-id=5-1342) |

Cada tela mede 412 × 928 unidades. A navegação usa quatro destinos: Resumo, Extrato, Agenda e Planejar; Cartões e Categorias são superfícies auxiliares. As abas de navegação possuem ligações de protótipo entre os destinos. Os controles financeiros são representação visual; os formulários e persistência pertencem à implementação Android.

## Decisões e recursos reutilizados

- Paleta da implementação: marfim `#F8F8F4`, texto `#202B24`, verde `#275C45`, pêssego `#ECA98B`; fundos de apoio e cores semânticas relacionados.
- Roboto disponível e confirmada na ferramenta antes da edição.
- Coleção local `Katto / cores e espaços`, ID `VariableCollectionId:5:2`, com cores e tokens 4/8/16/24/32/48/64.
- Biblioteca Material 3 Design Kit descoberta. Reutilizados Navigation Bar: Vertical items, Button e Filter chip por instâncias, além do estilo M3/body/medium.
- Não havia Code Connect no projeto inicial. A proposta não estabelece mapeamento automático entre os componentes Figma e Compose.
- Todas as telas apresentam “Demonstração · dados fictícios”. Valores ilustrativos não são dados pessoais nem resultado de sincronização.
- Símbolos vetoriais do conteúdo foram criados como SVG editável de geometria simples, sem fotografias ou rasterização da UI.

## Limitações e validação pendente

O Figma é proposta de organização e estilo, não prova de funcionamento Android. Não atesta notificações, banco local, backup ou integração Pluggy. O tema escuro, fonte ampliada, rotação, dobrável e TalkBack precisam ser verificados no aplicativo. As referências inacessíveis estão discriminadas na [auditoria](../audit.md).

### Resultado da tentativa de correção

A segunda tentativa de aplicar o script também foi recusada pelo limite MCP do plano Starter em 13/11/2026. Nenhuma correção foi aplicada nessa tentativa. O script está entregue em `repair-figma.js`, ao lado deste documento, para reaplicação quando a ferramenta estiver disponível. O arquivo Figma continua editável, mas contém os recortes descritos e não deve ser tratado como design visualmente finalizado.
