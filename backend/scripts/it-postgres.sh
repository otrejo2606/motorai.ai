#!/usr/bin/env bash
# Pruebas de integración contra un PostgreSQL 16 real (etiqueta JUnit "postgres", perfil Maven it-postgres).
#
#   backend/scripts/it-postgres.sh                 # todas
#   backend/scripts/it-postgres.sh -Dtest=DemoSeedsPostgresTest
#   MVN_FLAGS=-o backend/scripts/it-postgres.sh    # sin red
#
# Levanta un contenedor temporal (nombre y puerto propios, datos en memoria), aplica todas las migraciones con Flyway
# desde las pruebas y elimina el contenedor al terminar, pase lo que pase. No toca ninguna otra base ni contenedor.
#
# Variables:
#   IT_PG_CONTAINER  nombre del contenedor            (por omisión itpg-motoria)
#   IT_PG_PORT       puerto en 127.0.0.1              (por omisión 55432)
#   IT_PG_IMAGE      imagen                           (por omisión postgres:16-alpine)
#   IT_PG_KEEP=1     no elimina el contenedor al salir (para inspeccionar la base tras un fallo)
#   MVN_FLAGS        opciones de Maven, p. ej. -o
#
# Con una base propia ya levantada no hace falta este script:
#   MOTORIA_IT_DB_URL=jdbc:postgresql://host:5432/motoria_it MOTORIA_IT_DB_USER=... MOTORIA_IT_DB_PASSWORD=... \
#     mvn test -Pit-postgres
# (la base debe llamarse *_it, estar vacía y el usuario debe poder crear bases: la prueba de semillas crea la suya).
set -euo pipefail

CONTAINER="${IT_PG_CONTAINER:-itpg-motoria}"
PORT="${IT_PG_PORT:-55432}"
IMAGE="${IT_PG_IMAGE:-postgres:16-alpine}"
DB_USER="motoria"
DB_PASSWORD="it-only-$$"
DB_NAME="motoria_it"

case "$CONTAINER" in
  itpg-*) ;;
  *) echo "IT_PG_CONTAINER debe empezar con itpg- (recibido: $CONTAINER)" >&2; exit 2 ;;
esac
if ! command -v docker >/dev/null 2>&1 || ! docker info >/dev/null 2>&1; then
  echo "Docker no está disponible: estas pruebas necesitan un PostgreSQL real." >&2
  exit 2
fi

cleanup() {
  if [ "${IT_PG_KEEP:-0}" = "1" ]; then
    echo "IT_PG_KEEP=1: el contenedor $CONTAINER queda en 127.0.0.1:$PORT (usuario $DB_USER, clave $DB_PASSWORD)."
  else
    docker rm -f "$CONTAINER" >/dev/null 2>&1 || true
  fi
}
trap cleanup EXIT

# Un contenedor anterior con el mismo nombre es de una corrida interrumpida de este mismo script.
docker rm -f "$CONTAINER" >/dev/null 2>&1 || true
docker run -d --name "$CONTAINER" \
  -e POSTGRES_USER="$DB_USER" -e POSTGRES_PASSWORD="$DB_PASSWORD" -e POSTGRES_DB="$DB_NAME" \
  -p "127.0.0.1:$PORT:5432" --tmpfs /var/lib/postgresql/data \
  "$IMAGE" >/dev/null

echo "Esperando a PostgreSQL ($CONTAINER, 127.0.0.1:$PORT)..."
ready=0
for _ in $(seq 1 60); do
  # Con -h: el servidor definitivo ya escucha por TCP (el de inicialización solo usa el socket local).
  if docker exec "$CONTAINER" pg_isready -q -h 127.0.0.1 -U "$DB_USER" -d "$DB_NAME" 2>/dev/null; then
    ready=1
    break
  fi
  sleep 1
done
if [ "$ready" != "1" ]; then
  echo "PostgreSQL no respondió a tiempo." >&2
  docker logs "$CONTAINER" 2>&1 | tail -20 >&2
  exit 1
fi

export MOTORIA_IT_DB_URL="jdbc:postgresql://127.0.0.1:$PORT/$DB_NAME"
export MOTORIA_IT_DB_USER="$DB_USER"
export MOTORIA_IT_DB_PASSWORD="$DB_PASSWORD"

cd "$(dirname "$0")/.."
# shellcheck disable=SC2086
mvn ${MVN_FLAGS:-} test -Pit-postgres "$@"
