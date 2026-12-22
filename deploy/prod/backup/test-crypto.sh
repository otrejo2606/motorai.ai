#!/bin/sh
# Prueba del cifrado autenticado de los respaldos (crypto.sh), sin base de datos:  sh test-crypto.sh
# Comprueba: ida y vuelta, rechazo de un archivo alterado, de una frase incorrecta y de un .mac ausente.
set -eu
here="$(cd "$(dirname "$0")" && pwd)"
. "$here/crypto.sh"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
fail() { echo "FALLO: $*" >&2; exit 1; }

export BACKUP_ENCRYPTION_PASSPHRASE='frase de prueba larga 2026'
head -c 300000 /dev/urandom > "$work/db.dump"
backup_encrypt "$work/db.dump" "$work/db.dump.enc"
backup_decrypt "$work/db.dump.enc" "$work/out" || fail "no descifra un respaldo válido"
cmp -s "$work/db.dump" "$work/out" || fail "el descifrado no es idéntico"

cp "$work/db.dump.enc" "$work/bad.enc"; cp "$work/db.dump.enc.mac" "$work/bad.enc.mac"
printf 'X' | dd of="$work/bad.enc" bs=1 seek=5000 conv=notrunc 2>/dev/null
if backup_decrypt "$work/bad.enc" "$work/out2" 2>/dev/null; then fail "aceptó un respaldo alterado"; fi
[ ! -s "$work/out2" ] || fail "descifró un respaldo alterado"

BACKUP_ENCRYPTION_PASSPHRASE='otra frase' 
if backup_verify "$work/db.dump.enc" 2>/dev/null; then fail "aceptó una frase incorrecta"; fi
BACKUP_ENCRYPTION_PASSPHRASE='frase de prueba larga 2026'

rm "$work/db.dump.enc.mac"
if backup_verify "$work/db.dump.enc" 2>/dev/null; then fail "aceptó un respaldo sin .mac"; fi
echo "crypto.sh: 4 comprobaciones correctas"
