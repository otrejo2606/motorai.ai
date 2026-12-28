#!/bin/sh
# Cifrado autenticado de los respaldos (cifrar y luego autenticar): AES-256-CBC con PBKDF2 (openssl enc) y una
# HMAC-SHA256 del archivo cifrado con una llave distinta, derivada también de BACKUP_ENCRYPTION_PASSPHRASE con
# PBKDF2 y una sal aleatoria propia. restore.sh verifica la HMAC ANTES de descifrar: un respaldo alterado o con la
# frase equivocada se rechaza sin llegar a pg_restore.
# Lo cargan backup.sh y restore.sh (". /usr/local/bin/crypto.sh"). La frase solo se lee de la variable de entorno.

BACKUP_KDF_ITER=200000

# Llave HMAC (hex) para una sal (16 hex): -P imprime la llave derivada sin cifrar nada.
backup_mac_key() {
  openssl enc -aes-256-cbc -pbkdf2 -iter "$BACKUP_KDF_ITER" -md sha256 -S "$1" -pass env:BACKUP_ENCRYPTION_PASSPHRASE -P |
    sed -n 's/^key=//p'
}

backup_hmac() { # <archivo> <llave hex>
  openssl dgst -sha256 -mac HMAC -macopt "hexkey:$2" -r "$1" | cut -d' ' -f1
}

# backup_encrypt <entrada> <salida.enc>: escribe <salida.enc> y <salida.enc>.mac ("<sal> <hmac>").
backup_encrypt() {
  openssl enc -aes-256-cbc -pbkdf2 -iter "$BACKUP_KDF_ITER" -md sha256 -salt -pass env:BACKUP_ENCRYPTION_PASSPHRASE \
    -in "$1" -out "$2"
  salt="$(openssl rand -hex 8)"
  key="$(backup_mac_key "$salt")"
  [ -n "$key" ] || { echo "no se pudo derivar la llave HMAC" >&2; return 1; }
  echo "$salt $(backup_hmac "$2" "$key")" > "$2.mac"
}

# backup_verify <archivo.enc>: 0 solo si <archivo.enc>.mac existe y la HMAC coincide.
backup_verify() {
  [ -f "$1.mac" ] || { echo "falta $1.mac: respaldo sin autenticar" >&2; return 1; }
  read -r salt expected < "$1.mac" || return 1
  case "$salt" in *[!0-9a-f]*|'') echo "sal inválida en $1.mac" >&2; return 1 ;; esac
  key="$(backup_mac_key "$salt")"
  actual="$(backup_hmac "$1" "$key")"
  [ -n "$actual" ] && [ "$actual" = "$expected" ] || { echo "HMAC no coincide: respaldo alterado o frase incorrecta" >&2; return 1; }
}

# backup_decrypt <archivo.enc> <salida>: verifica y descifra.
backup_decrypt() {
  backup_verify "$1" || return 1
  openssl enc -d -aes-256-cbc -pbkdf2 -iter "$BACKUP_KDF_ITER" -md sha256 -pass env:BACKUP_ENCRYPTION_PASSPHRASE \
    -in "$1" -out "$2"
}
