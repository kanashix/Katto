# Referências de movimento e hierarquia — revisão 0.6

Análise realizada em 20/11/2026 com cópias locais temporárias das mídias públicas vinculadas pelo usuário. Os vídeos e quadros são apenas referência de estudo; não são distribuídos no repositório ou usados como ativos do Katto. As observações visuais são de uma amostragem, não uma transcrição completa de cada quadro.

## Fontes e metadados observados

| Publicação | Vídeo recebido | `ffprobe` | Papel |
| --- | --- | --- | --- |
| [Zayn Hao](https://x.com/ZaynHao/status/2123023750774096097) | mídia `1843261247904444416` | 720 × 720; 60000/1001 fps (~59,94); 996 quadros; 16,6166 s | Coleção de microinterações de interface; o próprio texto destaca o menu “Create new”. |
| [Michael Filipiuk](https://x.com/MichaelFilipiuk/status/2123039288870977737) | mídia `2123039270390947840` | 1080 × 1080; 60 fps; 744 quadros; 12,4 s | Comparação visual da proximidade entre título e descrição em cartões; animação explica espaçamentos. |

As páginas HTML do X retornaram 403 na busca web, mas o extrator local `yt-dlp` obteve as mídias públicas das URLs fornecidas sem cookies. O `id` acima é o identificador da mídia retornado pelo extrator, não o da postagem. O catálogo `resources.cesaroeduardo.com` não ficou acessível; nenhum recurso externo foi instalado ou incorporado.

## Procedimento reproduzível

As cópias temporárias e imagens foram mantidas fora do repositório, em `work/motion-v6/` na raiz do workspace. Executáveis locais: FFmpeg/ffprobe já instalados; nenhum novo pacote foi instalado.

```sh
ffprobe -v error -select_streams v:0 \
  -show_entries stream=width,height,r_frame_rate,avg_frame_rate,nb_frames,duration \
  -of json zayn.mp4
ffprobe -v error -select_streams v:0 \
  -show_entries stream=width,height,r_frame_rate,avg_frame_rate,nb_frames,duration \
  -of json michael.mp4
ffmpeg -i zayn.mp4 -vf 'fps=2,scale=240:-1,tile=4x5' -frames:v 2 zayn-sheet-%d.jpg
ffmpeg -i michael.mp4 -vf 'fps=2,scale=240:-1,tile=4x4' -frames:v 2 michael-sheet-%d.jpg
ffmpeg -ss 0 -t 2 -i zayn.mp4 -vf 'fps=8,scale=300:-1,tile=4x4' -frames:v 1 detail-menu.jpg
ffmpeg -ss 5.5 -t 2.5 -i zayn.mp4 -vf 'fps=6,scale=300:-1,tile=5x3' -frames:v 1 detail-form.jpg
ffmpeg -ss 11.5 -t 2.5 -i zayn.mp4 -vf 'fps=6,scale=300:-1,tile=5x3' -frames:v 1 detail-reorder.jpg
```

As pranchas são lidas da esquerda à direita e de cima para baixo. `fps=2` gera intervalos de 0,5 s; as pranchas de detalhe usam intervalos de 125 ms ou ~167 ms. Isso limita a precisão temporal e não identifica a curva de easing nem a duração exata de cada ação.

## O que os quadros mostram

**Zayn, 0–2 s, menu:** um botão “Create New” se transforma em painel com título e grade de opções; depois a seleção sob o ponteiro ganha superfície. Na amostra a 8 fps, botão, estado intermediário e painel estável aparecem em quadros sucessivos. O painel existe antes de o ponteiro passar pelas opções. O vídeo demonstra transição espacial e feedback de seleção, mas a amostragem não comprova a duração exata.

**Zayn, aproximadamente 5,5–8 s, formulário:** após a passagem de uma agenda ilustrada, uma lista de opções cede lugar a formulário com três campos; ao fechar, o conteúdo anterior reaparece. Nos quadros de detalhe aparece uma sobreposição curta entre estados. A interpretação é transição entre contextos, não transferência bancária real do Katto.

**Zayn, aproximadamente 11,5–14 s, lista:** uma lista de transações dá lugar a uma lista de pessoas; um item é destacado em uma superfície elevada e se desloca entre posições, enquanto os itens vizinhos se rearranjam. Depois surge um gráfico com controles deslizantes. Reordenação no Katto terá alternativa por botões e anúncio de posição.

**Michael, 0–12,4 s, cartões:** dois cartões lado a lado têm imagem, título e descrição. Guias coloridas e medidas mudam sucessivamente enquanto título e descrição se aproximam; a demonstração reforça que texto relacionado deve formar um grupo separado da imagem. Na prancha a 2 fps são visíveis as etapas de destaque da borda, espaço abaixo da imagem, espaço entre título e descrição e separação entre cartões. Os números vistos são do exemplo, não uma escala exigida para o Katto. O app mantém sua escala própria de 4/8/16/24/32/48/64.

## Tradução para o Katto

- Abrir detalhe/categoria por transição curta de superfície, preservando contexto e foco; não ocultar números financeiros com blur ou contagem decorativa.
- Em reordenação, deslocar irmãos pelo espaço real e oferecer ações equivalentes para teclado e acessibilidade; a ordem só é persistida pelo fluxo de salvar.
- Agrupar descrição e título nas linhas/cartões, com distância entre grupos maior que a distância interna. Em extrato, mostrar descrição, categoria e origem como um grupo e valor/status alinhados.
- Tratar a alternância de tema como troca de tokens; respeitar movimento reduzido. Cores de feedback não são o único sinal: usar ícones e rótulos.
- [animated.md](../../animated.md) contém tokens e critérios de implementação; seus tempos são propostas, não medidas dos vídeos.

## Pendências de validação

As pranchas foram inspecionadas visualmente; não houve teste físico Android nesta análise. Verificar contraste dos temas, toque, foco, TalkBack, escala de fonte e `prefers-reduced-motion` nas implementações. Caso seja necessário copiar uma curva ou tempo específico, exportar quadros individuais com `showinfo` ao redor da ação e medir início/fim; as pranchas aqui não bastam para afirmar esses números.
