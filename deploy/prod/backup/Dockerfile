# Contenedor de respaldos: herramientas de Postgres 16 + aws-cli (bucket S3 opcional) y un programador propio
# (entrypoint.sh). Corre como el usuario postgres (uid 70), sin root: el directorio del servidor montado en /backups
# (BACKUP_DIR) debe pertenecer a 70:70 (README, sección 5).
FROM postgres:16.16-alpine
RUN apk add --no-cache aws-cli openssl tzdata \
 && install -d -o postgres -g postgres -m 700 /backups
COPY --chmod=0755 backup.sh restore.sh entrypoint.sh crypto.sh cron.sh /usr/local/bin/
USER postgres
VOLUME /backups
ENTRYPOINT ["/usr/local/bin/entrypoint.sh"]
