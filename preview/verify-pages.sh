#!/usr/bin/env bash
set -euo pipefail

public_url=${1:?Informe a URL pública}
reference=${2:?Informe o pacote local ou a URL imutável de referência}
scratch=$(mktemp -d)
trap 'rm -rf "$scratch"' EXIT
downloaded="$scratch/public"
figtree_required=false
googleone_required=false

check_file() {
  local route=$1 destination=$2 file=$3 mime=$4 response status effective type attempt
  local expected="$reference/$file"
  if [[ "$reference" == https://* ]]; then
    expected="$scratch/reference"
    curl --fail --silent --show-error --location --proto '=https' --proto-redir '=https' \
      --max-redirs 3 --connect-timeout 5 --max-time 15 --output "$expected" "$reference/$route"
  fi
  for attempt in {1..6}; do
    if response=$(curl --fail --silent --show-error --location \
      --proto '=https' --proto-redir '=https' --max-redirs 3 \
      --connect-timeout 5 --max-time 15 --output "$downloaded" \
      --write-out '%{http_code}|%{url_effective}|%{content_type}' "$public_url/$route"); then
      IFS='|' read -r status effective type <<< "$response"
      type=${type%%;*}
      if [[ "$status" == 200 && "$effective" == "$public_url/$destination" && "$type" == "$mime" ]] \
        && cmp -s "$expected" "$downloaded"; then
        if [[ "$file" == v7/styles.css ]] && grep -Fq 'Figtree-Variable.woff2' "$downloaded"; then
          figtree_required=true
        fi
        if [[ "$file" == v7/subscriptions.js ]] && grep -Fq 'assets/brands/googleone.svg' "$downloaded"; then
          googleone_required=true
        fi
        printf 'Verificado: /%s (%s)\n' "$route" "$mime"
        return 0
      fi
      printf 'Resposta ou conteúdo diferente para /%s: %s\n' "$route" "$response" >&2
    fi
    if [[ "$attempt" != 6 ]]; then sleep 5; fi
  done
  return 1
}

check_file '' v7/ v7/index.html text/html
while read -r asset mime; do
  check_file "$asset" "$asset" "$asset" "$mime"
done <<'ASSETS'
v7/styles.css text/css
v7/brand-colors.css text/css
easeui/src/components.css text/css
v7/icons.js application/javascript
v7/goals.js application/javascript
v7/subscriptions.js application/javascript
v7/easeui.js application/javascript
assets/fonts/Satoshi-Variable.woff2 font/woff2
ASSETS

# Deploys anteriores à Figtree continuam elegíveis para verificação após rollback.
if [[ "$figtree_required" == true ]]; then
  check_file assets/fonts/Figtree-Variable.woff2 assets/fonts/Figtree-Variable.woff2 assets/fonts/Figtree-Variable.woff2 font/woff2
fi
if [[ "$googleone_required" == true ]]; then
  check_file v7/assets/brands/googleone.svg v7/assets/brands/googleone.svg v7/assets/brands/googleone.svg image/svg+xml
fi
