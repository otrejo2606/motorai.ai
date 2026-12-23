#!/bin/sh
# Aplica a un realm YA CREADO la configuración de registro que el archivo keycloak/motoria-realm.json solo trae para
# un realm nuevo (Keycloak no vuelve a importar un realm que existe). Es idempotente: puede correrse varias veces.
#
#   1. Acción requerida «Terms and Conditions» habilitada y por defecto: guarda la fecha de aceptación en el atributo
#      terms_and_conditions del usuario y la pide a quien entra sin haber pasado por el formulario (Google, Facebook,
#      cuentas creadas por un administrador).
#   2. Flujo de registro: «Terms and conditions» en REQUIRED (casilla obligatoria, validada por el servidor).
#   3. Cliente del portal: el access token lleva terms_accepted_at (segundos desde 1970); el backend registra con esa
#      fecha el consentimiento de tratamiento de datos.
#   4. Correos (verificación, restablecer contraseña) con el tema «motoria» y «¿Olvidó su contraseña?» habilitado.
#
# Corre DENTRO del contenedor de Keycloak (usa su kcadm.sh). Desde deploy/prod:
#   docker compose exec -T -e KC_ADMIN_USER=<usuario> -e KC_ADMIN_PASSWORD=<clave> keycloak sh -s < scripts/keycloak-registro.sh
# Con un cliente de servicio (un administrador con 2FA no puede usar usuario y clave aquí):
#   docker compose exec -T -e KC_ADMIN_CLIENT=<cliente> -e KC_ADMIN_SECRET=<secreto> keycloak sh -s < scripts/keycloak-registro.sh
# Variables opcionales: KC_URL (http://localhost:8080), KC_REALM (motoria), KC_PORTAL_CLIENT (motoria-portal-cliente),
# KC_EMAIL_THEME (motoria; vacío para no tocar el tema de correo), KC_RESET_PASSWORD (true; vacío para no tocarlo).
set -eu

KC_URL="${KC_URL:-http://localhost:8080}"
KC_REALM="${KC_REALM:-motoria}"
KC_PORTAL_CLIENT="${KC_PORTAL_CLIENT:-motoria-portal-cliente}"
KC_EMAIL_THEME="${KC_EMAIL_THEME-motoria}"
KC_RESET_PASSWORD="${KC_RESET_PASSWORD-true}"
MAPPER_NAME="aceptacion-terminos"
KCADM="${KCADM:-/opt/keycloak/bin/kcadm.sh}"
# La sesión de kcadm (con su token) queda en un archivo temporal que se borra al terminar.
KCADM_CONFIG="$(mktemp)"
trap 'rm -f "$KCADM_CONFIG"' EXIT
kc() { "$KCADM" "$@" --config "$KCADM_CONFIG"; }

if [ -n "${KC_ADMIN_CLIENT:-}" ]; then
  kc config credentials --server "$KC_URL" --realm master --client "$KC_ADMIN_CLIENT" --secret "${KC_ADMIN_SECRET:?Defina KC_ADMIN_SECRET}" >/dev/null
else
  kc config credentials --server "$KC_URL" --realm master --user "${KC_ADMIN_USER:?Defina KC_ADMIN_USER o KC_ADMIN_CLIENT}" \
    --password "${KC_ADMIN_PASSWORD:?Defina KC_ADMIN_PASSWORD}" >/dev/null
fi

echo "1. Acción requerida TERMS_AND_CONDITIONS: habilitada y por defecto"
kc update "authentication/required-actions/TERMS_AND_CONDITIONS" -r "$KC_REALM" -s enabled=true -s defaultAction=true

echo "2. Flujo de registro: «Terms and conditions» en REQUIRED"
FLOW="$(kc get "realms/$KC_REALM" --fields registrationFlow --format csv --noquotes)"
# id, proveedor y prioridad del paso. La prioridad se reenvía tal cual: si falta, Keycloak la pone en 0 y el paso
# quedaría antes de la creación del usuario.
STEP="$(kc get "authentication/flows/$FLOW/executions" -r "$KC_REALM" --fields id,providerId,priority --format csv --noquotes \
  | grep ',registration-terms-and-conditions,' | head -n1)"
if [ -z "$STEP" ]; then
  echo "ERROR: el flujo de registro «$FLOW» no tiene el paso registration-terms-and-conditions." >&2
  echo "Agréguelo en la consola: Authentication > $FLOW > Add step > Terms and conditions." >&2
  exit 1
fi
EXECUTION="$(printf '%s' "$STEP" | cut -d, -f1)"
PRIORITY="$(printf '%s' "$STEP" | cut -d, -f3)"
kc update "authentication/flows/$FLOW/executions" -r "$KC_REALM" -n \
  -b "{\"id\":\"$EXECUTION\",\"requirement\":\"REQUIRED\",\"priority\":${PRIORITY:-70}}"

echo "3. Cliente $KC_PORTAL_CLIENT: claim terms_accepted_at en el access token"
CLIENT="$(kc get clients -r "$KC_REALM" -q "clientId=$KC_PORTAL_CLIENT" --fields id --format csv --noquotes | head -n1)"
if [ -z "$CLIENT" ]; then
  echo "ERROR: no existe el cliente $KC_PORTAL_CLIENT en el realm $KC_REALM." >&2
  exit 1
fi
if kc get "clients/$CLIENT/protocol-mappers/models" -r "$KC_REALM" --fields name --format csv --noquotes | grep -qx "$MAPPER_NAME"; then
  echo "   ya existe"
else
  kc create "clients/$CLIENT/protocol-mappers/models" -r "$KC_REALM" \
    -s "name=$MAPPER_NAME" -s protocol=openid-connect -s protocolMapper=oidc-usermodel-attribute-mapper \
    -s 'config."user.attribute"=terms_and_conditions' -s 'config."claim.name"=terms_accepted_at' \
    -s 'config."jsonType.label"=long' -s 'config."access.token.claim"=true' -s 'config."id.token.claim"=false' \
    -s 'config."userinfo.token.claim"=false' -s 'config."introspection.token.claim"=true'
fi

if [ -n "$KC_EMAIL_THEME" ]; then
  echo "4. Tema de los correos: $KC_EMAIL_THEME"
  kc update "realms/$KC_REALM" -s "emailTheme=$KC_EMAIL_THEME"
fi
if [ -n "$KC_RESET_PASSWORD" ]; then
  echo "   «¿Olvidó su contraseña?»: $KC_RESET_PASSWORD"
  kc update "realms/$KC_REALM" -s "resetPasswordAllowed=$KC_RESET_PASSWORD"
fi

echo "Listo. Compruebe: la página de registro muestra la casilla y un registro sin marcarla se rechaza."
