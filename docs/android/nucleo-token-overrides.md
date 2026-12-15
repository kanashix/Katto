# Android token notes

The approved Núcleo 2.1.0 source is in the MUSE handoff bundle. [tokens.json](tokens.json) records the 2.1.1 Android override for the pressed foreground across the eight palette and mode pairs.

## Pressed brand foreground (audit B5)

`onBrandPressed` is explicit in `NucleoThemeTokens.kt`. It normally equals `onBrand`; an alternate is permitted only when the normal foreground on `brandPressed` would fall below WCAG AA 4.5:1. Maré dark uses `#121417` because the regular `#05272B` yields 4.00:1 on `#4A8A90`; the alternate yields 4.68:1. All other palette/mode pairs keep their regular on-brand foreground. The button interpolates foreground and fill together, so the intermediate pressed frames are also tested.

## Papéis de erro (auditoria B6)

Em claro, o texto sobre a cor de erro é branco (6,57:1). Em escuro, usa o neutro-900 da aparência sobre o erro-300 `#F485A4`.

| Aparência | Texto sobre erro no escuro | Contraste do texto | Painel claro (texto / fundo) | Contraste do painel claro |
|---|---|---:|---|---:|
| Original | `#1A1514` | 7,52:1 | `#7F1D1D` / `#FDE8E7` | 8,53:1 |
| Brasa | `#211711` | 7,31:1 | `#B42318` / `#FEF3F2` | 6,05:1 |
| Maré | `#131C1D` | 7,21:1 | `#B42318` / `#FEF3F2` | 6,05:1 |
| Musgo | `#1C2413` | 6,66:1 | `#B42318` / `#FEF3F2` | 6,05:1 |

Brasa, Maré e Musgo em claro usam erro-600 sobre erro-50. No Original claro, o par do painel fica preservado. Em escuro, o passo 100 da escala aprovada é claro (`#FEE4E2`) e atinge apenas 1,99:1 com erro-300. As quatro paletas mantêm o fundo escuro existente `#4A1D24` e usam o texto erro-300, com 5,85:1. Nenhum HEX novo foi introduzido nas escalas.

## Disabled roles (audit B8)

Disabled controls use neutral surfaces and content: light `#E2E7EA`/`#606873`, dark `#3F3F3F`/`#A0ACB9`. These are presentation tokens only; disabled controls must still be non-interactive and must not receive an enabled action treatment.

## Stable scrim (audit B6)

The scrim source is neutral black in every palette and mode. A surface that uses it applies opacity independently, so palette selection cannot change the shade or strength of the overlay.
