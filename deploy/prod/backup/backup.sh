#!/bin/sh
# Respaldo de las bases de Motoria (pg_dump en formato custom), rotación local y copia opcional a S3.
#   docker compose exec backup backup.sh        respaldo manual inmediato
# Variables: PGHOST, PGUSER, PGPASSWORD, BACKUP_DATABASES, BACKUP_RETENTION_DAYS, BACKUP_ENCRYPTION_PASSPHRASE,
#            BACKUP_S3_BUCKET, BACKUP_S3_PREFIX, BACKUP_S3_ENDPOINT, AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY.
set -eu
. /usr/local/bin/crypto.sh
: "${BACKUP_ENCRYPTION_PASSPHRASE:?Defina BACKUP_ENCRYPTION_PASSPHRASE: los respaldos siempre se cifran}"

databases="${BACKUP_DATABASES:-motoria keycloak}"
retention="${BACKUP_RETENTION_DAYS:-14}"
stamp="$(date +%Y-%m-%d_%H%M)"
dir="/backups/$stamp"

log() { echo "[backup $(date '+%F %T')] $*"; }

mkdir -p "$dir"
chmod 700 "$dir"
for db in $databases; do
  out="$dir/$db.dump"
  log "pg_dump $db"
  pg_dump --format=custom --compress=6 --no-owner --dbname="$db" --file="$out"
  # Si el archivo no se puede leer como respaldo, se detiene aquí (y cron lo deja en el log).
  pg_restore --list "$out" > /dev/null
  # Cifrado autenticado (crypto.sh): <db>.dump.enc + <db>.dump.enc.mac; el volcado en claro no queda en disco.
  backup_encrypt "$out" "$out.enc"
  backup_verify "$out.enc"
  rm -f "$out"
done
pg_dumpall --globals-only --no-role-passwords > "$dir/globals.sql"
backup_encrypt "$dir/globals.sql" "$dir/globals.sql.enc"
rm -f "$dir/globals.sql"
(cd "$dir" && sha256sum ./* > SHA256SUMS)
log "listo: $dir ($(du -sh "$dir" | cut -f1))"

if [ -n "${BACKUP_S3_BUCKET:-}" ]; then
  set -- --only-show-errors
  if [ -n "${BACKUP_S3_ENDPOINT:-}" ]; then
    set -- "$@" --endpoint-url "$BACKUP_S3_ENDPOINT"
  fi
  target="s3://$BACKUP_S3_BUCKET/${BACKUP_S3_PREFIX:-motoria/db}/$stamp/"
  log "subiendo a $target"
  aws s3 cp "$@" --recursive "$dir" "$target"
  # La retención del bucket se define con una regla de ciclo de vida en el proveedor (README).
fi

# Rotación local: borra carpetas de respaldo con más de N días.
find /backups -mindepth 1 -maxdepth 1 -type d -name '20*' -mtime +"$retention" -print -exec rm -rf {} + |
  while read -r old; do log "borrado por antigüedad: $old"; done
log "fin"
