#!/bin/sh
# Restaura una base desde un respaldo de backup.sh.
#
#   restore.sh --test <carpeta> [base]   restaura en una base temporal <base>_restore_test, cuenta tablas y la borra.
#                                        No toca producción: úselo cada mes para probar los respaldos.
#   restore.sh --apply <carpeta> <base>  REEMPLAZA la base <base>. Detenga antes backend y keycloak (README).
#   restore.sh --fetch <carpeta>         descarga /backups/<carpeta> desde el bucket S3 (BACKUP_S3_*).
#
# <carpeta> es el nombre dentro de /backups, por ejemplo 2026-12-20_0230.
set -eu
. /usr/local/bin/crypto.sh

usage() { sed -n '2,10p' "$0"; exit 2; }
log() { echo "[restore $(date '+%F %T')] $*"; }

[ $# -ge 2 ] || usage
mode="$1"; folder="$2"; db="${3:-motoria}"
dir="/backups/$folder"

if [ "$mode" = "--fetch" ]; then
  [ -n "${BACKUP_S3_BUCKET:-}" ] || { echo "BACKUP_S3_BUCKET no está definido" >&2; exit 1; }
  set -- --only-show-errors
  if [ -n "${BACKUP_S3_ENDPOINT:-}" ]; then
    set -- "$@" --endpoint-url "$BACKUP_S3_ENDPOINT"
  fi
  aws s3 cp "$@" --recursive "s3://$BACKUP_S3_BUCKET/${BACKUP_S3_PREFIX:-motoria/db}/$folder/" "$dir/"
  log "descargado en $dir"
  exit 0
fi

[ -d "$dir" ] || { echo "No existe $dir" >&2; exit 1; }
(cd "$dir" && sha256sum -c SHA256SUMS >/dev/null) || { echo "SHA256SUMS no coincide: respaldo dañado" >&2; exit 1; }

dump="$dir/$db.dump"
tmp=""
if [ -f "$dump.enc" ]; then
  [ -n "${BACKUP_ENCRYPTION_PASSPHRASE:-}" ] || { echo "El respaldo está cifrado: falta BACKUP_ENCRYPTION_PASSPHRASE" >&2; exit 1; }
  tmp="$(mktemp /tmp/restore.XXXXXX)"
  trap 'rm -f "$tmp"' EXIT
  if [ -f "$dump.enc.mac" ]; then
    # Verifica la HMAC antes de descifrar: un respaldo alterado se rechaza aquí.
    backup_decrypt "$dump.enc" "$tmp" || exit 1
  elif [ "${BACKUP_ALLOW_LEGACY:-}" = "1" ]; then
    log "AVISO: respaldo antiguo sin HMAC (BACKUP_ALLOW_LEGACY=1): no se puede comprobar que no fue alterado"
    openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -pass env:BACKUP_ENCRYPTION_PASSPHRASE -in "$dump.enc" -out "$tmp"
  else
    echo "Respaldo sin autenticar ($dump.enc.mac no existe). Si es un respaldo anterior a la HMAC y confía en su origen: BACKUP_ALLOW_LEGACY=1" >&2
    exit 1
  fi
  dump="$tmp"
elif [ -f "$dump" ] && [ "${BACKUP_ALLOW_LEGACY:-}" != "1" ]; then
  echo "Respaldo sin cifrar: solo se restaura con BACKUP_ALLOW_LEGACY=1 (respaldos anteriores al cifrado obligatorio)" >&2
  exit 1
fi
[ -f "$dump" ] || { echo "No hay respaldo de $db en $dir" >&2; exit 1; }

case "$mode" in
  --test)
    target="${db}_restore_test"
    log "restaurando $db en $target (prueba)"
    dropdb --if-exists "$target"
    createdb "$target"
    pg_restore --no-owner --exit-on-error --dbname="$target" "$dump"
    tables="$(psql -At -d "$target" -c "select count(*) from information_schema.tables where table_schema='public'")"
    log "prueba correcta: $tables tablas en public"
    if [ "$db" = "motoria" ]; then
      psql -At -d "$target" -c "select 'migraciones Flyway: ' || count(*) || ', última: ' || max(version) from flyway_schema_history where success" 2>/dev/null || true
    fi
    dropdb "$target"
    log "base de prueba borrada"
    ;;
  --apply)
    owner="$(echo "select pg_get_userbyid(datdba) from pg_database where datname = :'db'" | psql -At -d postgres -v db="$db")"
    [ -n "$owner" ] || { echo "La base $db no existe" >&2; exit 1; }
    active="$(echo "select count(*) from pg_stat_activity where datname = :'db'" | psql -At -d postgres -v db="$db")"
    if [ "$active" != "0" ]; then
      echo "Hay $active conexiones abiertas a $db: detenga backend y keycloak primero (docker compose stop backend keycloak)" >&2
      exit 1
    fi
    log "REEMPLAZANDO $db (dueño $owner)"
    dropdb "$db"
    createdb --owner="$owner" "$db"
    pg_restore --no-owner --role="$owner" --exit-on-error --dbname="$db" "$dump"
    log "restaurada $db"
    ;;
  *) usage ;;
esac
