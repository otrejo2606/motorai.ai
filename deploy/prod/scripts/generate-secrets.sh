#!/usr/bin/env bash
# Llena en el .env los secretos que se pueden generar al azar:
#   CHANGE_ME_RANDOM     -> 48 caracteres hexadecimales (contraseñas internas; sin símbolos para no romper URLs)
#   CHANGE_ME_BASE64_32  -> 32 bytes al azar en base64 (llaves de cifrado del backend)
# Los demás CHANGE_ME (dominio, SMTP, S3, proveedores) los completa usted a mano.
# Uso: ./scripts/generate-secrets.sh .env
set -euo pipefail

file="${1:-.env}"
[[ -f "$file" ]] || { echo "No existe $file (copie antes .env.example a .env)" >&2; exit 1; }
command -v openssl >/dev/null || { echo "Falta openssl" >&2; exit 1; }

tmp="$(mktemp)"
trap 'rm -f "$tmp"' EXIT
count=0
while IFS= read -r line || [[ -n "$line" ]]; do
  if [[ "$line" =~ ^([A-Z0-9_]+)=CHANGE_ME_RANDOM$ ]]; then
    line="${BASH_REMATCH[1]}=$(openssl rand -hex 24)"
    count=$((count + 1))
  elif [[ "$line" =~ ^([A-Z0-9_]+)=CHANGE_ME_BASE64_32$ ]]; then
    line="${BASH_REMATCH[1]}=$(openssl rand -base64 32)"
    count=$((count + 1))
  fi
  printf '%s\n' "$line" >> "$tmp"
done < "$file"
cat "$tmp" > "$file"
chmod 600 "$file"
echo "$count secretos generados en $file."
if grep -nE '^[A-Z0-9_]+=.*CHANGE_ME' "$file"; then
  echo "Complete a mano las líneas de arriba que aún dicen CHANGE_ME." >&2
fi
