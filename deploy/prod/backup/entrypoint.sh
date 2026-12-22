#!/bin/sh
# Programa backup.sh con el cron de BACKUP_CRON (por defecto 02:30 hora de Costa Rica) y deja crond en primer plano.
set -eu
: "${BACKUP_ENCRYPTION_PASSPHRASE:?Defina BACKUP_ENCRYPTION_PASSPHRASE: los respaldos siempre se cifran}"
schedule="${BACKUP_CRON:-30 2 * * *}"
mkdir -p /backups
# crond no hereda el entorno del contenedor: se guarda en un archivo que backup.sh carga.
export -p | grep -E ' (PG[A-Z]*|BACKUP_[A-Z0-9_]*|AWS_[A-Z_]*|TZ)=' > /etc/backup.env
chmod 600 /etc/backup.env
echo "$schedule . /etc/backup.env && /usr/local/bin/backup.sh >> /proc/1/fd/1 2>&1" > /etc/crontabs/root
echo "Respaldo programado: $schedule (TZ=${TZ:-UTC})"
exec crond -f -l 8
