#!/bin/sh
# Corre backup.sh según BACKUP_CRON (por defecto 02:30 hora de Costa Rica), como el usuario postgres (sin root).
# El crond de busybox no ejecuta tareas sin root: este bucle compara cada minuto la hora local (TZ) con la expresión
# (cron.sh). La salida va al log del contenedor (docker compose logs backup).
set -eu
. /usr/local/bin/cron.sh
: "${BACKUP_ENCRYPTION_PASSPHRASE:?Defina BACKUP_ENCRYPTION_PASSPHRASE: los respaldos siempre se cifran}"
schedule="${BACKUP_CRON:-30 2 * * *}"
# Lo revisa el healthcheck del compose: si el bucle se detiene, deja de actualizarse.
alive=/tmp/backup-scheduler.alive

log() { echo "[backup $(date '+%F %T')] $*"; }

if ! cron_valid "$schedule"; then
  echo "BACKUP_CRON no válido: \"$schedule\" (5 campos con números, *, comas, guiones y /)" >&2
  exit 1
fi
if ! [ -d /backups ] || ! [ -w /backups ]; then
  echo "No se puede escribir en /backups como $(id -un) (uid $(id -u)). En el servidor:" >&2
  echo "  sudo mkdir -p \"\$BACKUP_DIR\" && sudo chown -R $(id -u):$(id -g) \"\$BACKUP_DIR\" && sudo chmod 700 \"\$BACKUP_DIR\"" >&2
  exit 1
fi

trap 'log "detenido"; exit 0' TERM INT
log "respaldo programado: $schedule (TZ=${TZ:-UTC}), usuario $(id -un)"
last=""
while :; do
  touch "$alive"
  # shellcheck disable=SC2046
  set -- $(date '+%M %H %d %m %w %Y%m%d%H%M')
  if [ "$6" != "$last" ] && cron_due "$schedule" "${1#0}" "${2#0}" "${3#0}" "${4#0}" "$5"; then
    last=$6
    /usr/local/bin/backup.sh || log "ERROR: el respaldo falló (código $?)"
    touch "$alive"
  fi
  seconds=$(date +%S)
  sleep $((60 - ${seconds#0})) &
  wait $! || true
done
