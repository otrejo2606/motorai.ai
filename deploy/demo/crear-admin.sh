#!/usr/bin/env bash
# Crea en el Keycloak del demo (realm "motoria") un administrador propio con los roles ADMIN y BACKOFFICE y una
# contraseña TEMPORAL (Keycloak pide cambiarla en el primer inicio de sesión). Así no hace falta guardar correos
# reales en el repositorio. Opcional y solo local: necesita el demo arriba (docker compose up).
#
#   ./crear-admin.sh <correo> [clave]      crea el usuario (si omite la clave, se la pide sin mostrarla)
#   ./crear-admin.sh --borrar <correo>     borra el usuario
#
# Usa la cuenta de administración de Keycloak del demo (admin / admin-demo, docker-compose.yml); otra con
# KC_ADMIN_USER y KC_ADMIN_PASSWORD. Equivalente para Windows: crear-admin.ps1.
set -euo pipefail
cd "$(dirname "$0")"

usage() { sed -n '2,10p' "$0" | sed 's/^# \{0,1\}//'; exit 2; }

delete=0
if [[ "${1:-}" == "--borrar" ]]; then
  delete=1
  shift
fi
email="${1:-}"
[[ -n "$email" ]] || usage
if [[ ! "$email" =~ ^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$ ]]; then
  echo "Correo no válido: $email" >&2
  exit 1
fi
email="${email,,}"

kc_user="${KC_ADMIN_USER:-admin}"
kc_password="${KC_ADMIN_PASSWORD:-admin-demo}"
for value in "$kc_user" "$kc_password"; do
  if [[ "$value" == *"'"* ]]; then
    echo "KC_ADMIN_USER y KC_ADMIN_PASSWORD no pueden llevar comillas simples." >&2
    exit 1
  fi
done

# Sesión de kcadm en un archivo temporal dentro del contenedor, borrado al terminar.
login="set -e; cfg=\$(mktemp); trap 'rm -f \"\$cfg\"' EXIT; kc=/opt/keycloak/bin/kcadm.sh;
\$kc config credentials --config \"\$cfg\" --server http://localhost:8180 --realm master \
  --user '$kc_user' --password '$kc_password' >/dev/null 2>&1 ||
  { echo 'No se pudo entrar a Keycloak como $kc_user (¿está el demo arriba? ¿KC_ADMIN_PASSWORD?)' >&2; exit 1; }"

if [[ "$delete" -eq 1 ]]; then
  docker compose exec -T keycloak bash -c "$login
id=\$(\$kc get users --config \"\$cfg\" -r motoria -q exact=true -q username=\"\$1\" --fields id --format csv --noquotes)
[ -n \"\$id\" ] || { echo \"No existe el usuario \$1\" >&2; exit 1; }
\$kc delete users/\$id --config \"\$cfg\" -r motoria
echo \"Usuario \$1 borrado.\"" _ "$email"
  exit 0
fi

password="${2:-}"
if [[ -z "$password" ]]; then
  read -r -s -p "Clave temporal para $email: " password
  echo
  read -r -s -p "Repita la clave: " again
  echo
  [[ "$password" == "$again" ]] || { echo "Las claves no coinciden." >&2; exit 1; }
fi
if [[ ${#password} -lt 8 ]]; then
  echo "La clave debe tener 8 caracteres o más." >&2
  exit 1
fi
if [[ "$password" =~ [[:cntrl:]] ]]; then
  echo "La clave no puede tener caracteres de control." >&2
  exit 1
fi

json_escape() {
  local s="$1"
  s="${s//\\/\\\\}"
  s="${s//\"/\\\"}"
  printf '%s' "$s"
}

# El usuario (con la clave) va por la entrada estándar: la clave no aparece en la línea de comandos del contenedor.
printf '{"username":"%s","email":"%s","emailVerified":true,"enabled":true,"firstName":"Administrador","lastName":"Demo","credentials":[{"type":"password","value":"%s","temporary":true}]}' \
  "$email" "$email" "$(json_escape "$password")" |
  docker compose exec -T keycloak bash -c "$login
\$kc create users --config \"\$cfg\" -r motoria -f - >/dev/null
\$kc add-roles --config \"\$cfg\" -r motoria --uusername \"\$1\" --rolename ADMIN --rolename BACKOFFICE
echo \"Usuario \$1 creado con ADMIN y BACKOFFICE. Clave temporal: Keycloak pedirá cambiarla al iniciar sesión.\"" _ "$email"
