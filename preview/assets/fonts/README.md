# Fontes da prévia web

## Satoshi

Arquivos originais obtidos diretamente da [Fontshare](https://www.fontshare.com/fonts/satoshi), em 13/11/2026. `source.json` registra a origem e os hashes. Os arquivos permanecem sem conversão, subset ou outra modificação.

Para preparar a prévia local:

```bash
python3 preview/assets/fonts/fetch-fonts.py
```

O download verifica hashes e a licença antes de instalar. O preview funciona sem rede depois dessa preparação. Pesos estáticos: Regular 400, Medium 500 e Bold 700; `Satoshi-Variable.woff2` cobre 300–900.

A [licença original](FONT-LICENSE.txt), ITF FFL 2.0, permite hospedar a fonte no próprio site e incorporá-la no próprio aplicativo. Ela restringe modificações e redistribuição dos arquivos em repositórios. Por isso os binários estão ignorados pelo Git; cada instalação os obtém diretamente da fonte oficial.


## Figtree

A revisão 07 usa Figtree variável (pesos 300–900) em todas as telas. O Extrato usa a opção OpenType `tnum`. O WOFF2 foi gerado com FontTools a partir do mesmo [TTF do Google Fonts](https://github.com/google/fonts/blob/7888febb355d9e2c2c4aa357d20734e383f2198f/ofl/figtree/Figtree%5Bwght%5D.ttf) incluído no Android. O pacote da prévia inclui o WOFF2 e a [licença OFL](Figtree-OFL.txt).
