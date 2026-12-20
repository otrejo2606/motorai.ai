#!/bin/sh
# Crea las bases y usuarios de Motoria y Keycloak. La imagen de Postgres corre este archivo UNA sola vez, cuando el
# volumen de datos está vacío. Para cambiar una contraseña después, use ALTER ROLE (ver README, "Cambiar secretos").
set -eu

: "${MOTORIA_DB_USER:?}" "${MOTORIA_DB_PASSWORD:?}" "${KEYCLOAK_DB_USER:?}" "${KEYCLOAK_DB_PASSWORD:?}"

create_db() {
  # Las contraseñas viajan como variables de psql (:'pw'), nunca pegadas en el SQL.
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
    -v usr="$1" -v pw="$2" -v db="$3" <<'SQL'
CREATE ROLE :"usr" LOGIN PASSWORD :'pw';
CREATE DATABASE :"db" OWNER :"usr" ENCODING 'UTF8' TEMPLATE template0;
REVOKE ALL ON DATABASE :"db" FROM PUBLIC;
SQL
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$3" -v usr="$1" <<'SQL'
ALTER SCHEMA public OWNER TO :"usr";
REVOKE ALL ON SCHEMA public FROM PUBLIC;
SQL
}

create_db "$MOTORIA_DB_USER" "$MOTORIA_DB_PASSWORD" motoria
create_db "$KEYCLOAK_DB_USER" "$KEYCLOAK_DB_PASSWORD" keycloak
echo "Bases motoria y keycloak creadas"
