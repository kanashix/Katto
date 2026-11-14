# Satoshi

Arquivos originais obtidos diretamente da [Fontshare](https://www.fontshare.com/fonts/satoshi), em 13/11/2026. `source.json` registra a origem e os hashes. Os arquivos permanecem sem conversão, subset ou outra modificação.

Para preparar o preview local e as fontes Android:

```bash
python3 preview/assets/fonts/fetch-fonts.py --android
```

O download verifica hashes e a licença antes de instalar. O preview funciona sem rede depois dessa preparação. Pesos estáticos: Regular 400, Medium 500 e Bold 700; `Satoshi-Variable.woff2` cobre 300–900.

A [licença original](FONT-LICENSE.txt), ITF FFL 2.0, permite hospedar a fonte no próprio site e incorporá-la no próprio aplicativo. Ela restringe modificações e redistribuição dos arquivos em repositórios. Por isso os binários estão ignorados pelo Git; cada instalação os obtém diretamente da fonte oficial.
