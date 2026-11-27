#!/usr/bin/env bash
set -euo pipefail

bundle=${1:?Informe um diretório novo para o pacote da prévia}
mkdir "$bundle"
bundle=$(realpath "$bundle")
install -d "$bundle/v7" "$bundle/easeui/src" "$bundle/assets/fonts"

cd "$(dirname "$0")"
install -m 644 v7/{index.html,styles.css,brand-colors.css,icons.js,goals.js,subscriptions.js,easeui.js} "$bundle/v7/"
cp -R v7/assets "$bundle/v7/"
install -m 644 easeui/src/components.css "$bundle/easeui/src/"
install -m 644 easeui/LICENSE-EASEUI "$bundle/easeui/"
install -m 644 assets/fonts/{Satoshi-Variable.woff2,FONT-LICENSE.txt,Figtree-Variable.woff2,Figtree-OFL.txt} "$bundle/assets/fonts/"

printf '%s\n' '/ /v7/ 302' > "$bundle/_redirects"
cat > "$bundle/_headers" <<'HEADERS'
/*
  Content-Security-Policy: form-action 'none'; frame-ancestors 'none'; connect-src 'none'
  X-Content-Type-Options: nosniff
HEADERS
