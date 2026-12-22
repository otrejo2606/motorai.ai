# Contenedor de respaldos: herramientas de Postgres 16 + aws-cli (bucket S3 opcional) + cron.
FROM postgres:16.16-alpine
RUN apk add --no-cache aws-cli openssl tzdata procps
COPY backup.sh restore.sh entrypoint.sh crypto.sh /usr/local/bin/
RUN chmod 755 /usr/local/bin/backup.sh /usr/local/bin/restore.sh /usr/local/bin/entrypoint.sh /usr/local/bin/crypto.sh
VOLUME /backups
ENTRYPOINT ["/usr/local/bin/entrypoint.sh"]
