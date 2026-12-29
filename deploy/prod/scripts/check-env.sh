#!/usr/bin/env bash
# Revisa el .env antes de arrancar: placeholders sin llenar, llaves con el formato correcto y la sintaxis de Compose.
# Uso (desde deploy/prod): ./scripts/check-env.sh [.env]
set -euo pipefail

file="${1:-.env}"
cd "$(dirname "$0")/.."
status=0

if grep -nE '^[A-Z0-9_]+=.*CHANGE_ME' "$file"; then
  echo "ERROR: hay valores CHANGE_ME sin completar (arriba)." >&2
  status=1
fi

value() { grep -E "^$1=" "$file" | tail -n1 | cut -d= -f2-; }

for key in MOTORIA_IDENTITY_HASH_KEY MOTORIA_USER_CRYPTO_KEY MOTORIA_NOTARY_OTP_HASH_KEY; do
  v="$(value "$key")"
  if [[ "$(printf '%s' "$v" | base64 -d 2>/dev/null | wc -c)" -ne 32 ]]; then
    echo "ERROR: $key debe ser base64 de 32 bytes (openssl rand -base64 32)." >&2
    status=1
  fi
done

for key in MOTORIA_LISTING_AVAILABILITY_SECRET MOTORIA_VIDEO_WORKER_SECRET; do
  v="$(value "$key")"
  if [[ -n "$v" && ${#v} -lt 32 ]]; then
    echo "ERROR: $key debe tener 32 caracteres o más." >&2
    status=1
  fi
done

for key in REDIS_PASSWORD RABBITMQ_PASSWORD; do
  if [[ ! "$(value "$key")" =~ ^[A-Za-z0-9]+$ ]]; then
    echo "ERROR: $key solo puede tener letras y números (va dentro de una URL)." >&2
    status=1
  fi
done

for key in BACKOFFICE_ALLOWED_CIDRS KEYCLOAK_ADMIN_ALLOWED_CIDRS; do
  v="$(value "$key")"
  if [[ -z "$v" || " $v " == *" 0.0.0.0/0 "* || " $v " == *" ::/0 "* ]]; then
    echo "ERROR: $key debe listar las IP de la oficina o la VPN (no vacío, sin 0.0.0.0/0 ni ::/0)." >&2
    status=1
  fi
done

v="$(value TRUSTED_PROXIES)"
if [[ " $v " == *" 0.0.0.0/0 "* || " $v " == *" ::/0 "* || " $v " == *" private_ranges "* ]]; then
  echo "ERROR: TRUSTED_PROXIES debe listar solo los rangos del balanceador (sin 0.0.0.0/0, ::/0 ni private_ranges):" \
    "cualquiera podría falsear su IP con X-Forwarded-For." >&2
  status=1
fi

v="$(value BACKUP_ENCRYPTION_PASSPHRASE)"
if [[ ${#v} -lt 20 ]]; then
  echo "ERROR: BACKUP_ENCRYPTION_PASSPHRASE es obligatoria y debe tener 20 caracteres o más." >&2
  status=1
fi

if [[ "$(value MOTORIA_PAYMENT_PROVIDER)" == "sandbox" ]]; then
  echo "ERROR: MOTORIA_PAYMENT_PROVIDER=sandbox no está permitido en producción." >&2
  status=1
fi

# add-pagos-facturero: con servicios asignados, el backend no arranca si falta algo.
if [[ -n "$(value MOTORIA_FACTURERO_PURPOSES)" ]]; then
  for key in MOTORIA_FACTURERO_BASE_URL MOTORIA_FACTURERO_API_KEY MOTORIA_FACTURERO_WEBHOOK_SECRET \
             MOTORIA_FACTURERO_CABYS MOTORIA_PAYMENT_CHECKOUT_ORIGINS; do
    if [[ -z "$(value "$key")" ]]; then
      echo "ERROR: $key es obligatoria con MOTORIA_FACTURERO_PURPOSES." >&2
      status=1
    fi
  done
  if [[ "$(value MOTORIA_FACTURERO_API_KEY)" == test_* ]]; then
    echo "AVISO: MOTORIA_FACTURERO_API_KEY es de prueba: no se cobra dinero real." >&2
  fi
fi

for key in MOTORIA_PERSON_REGISTRY_PROVIDER MOTORIA_VEHICLE_REGISTRY_PROVIDER MOTORIA_AI_PROVIDER \
           MOTORIA_PHOTO_CLASSIFIER_PROVIDER MOTORIA_INSPECTION_VISION_PROVIDER; do
  if [[ "$(value "$key")" == "stub" ]]; then
    echo "AVISO: $key=stub (respuestas simuladas). Cámbielo cuando tenga el contrato del proveedor." >&2
  fi
done

# add-tipo-cambio-bccr: con el servicio del BCCR habilitado, el correo y el token de la suscripción son obligatorios.
if [[ "$(value MOTORIA_BCCR_ENABLED)" != "false" ]]; then
  if [[ "$(value MOTORIA_BCCR_EMAIL)" != *@* || -z "$(value MOTORIA_BCCR_TOKEN)" ]]; then
    echo "ERROR: MOTORIA_BCCR_ENABLED no es false: defina MOTORIA_BCCR_EMAIL y MOTORIA_BCCR_TOKEN (suscripción gratuita" \
      "a los indicadores económicos del BCCR) o ponga MOTORIA_BCCR_ENABLED=false." >&2
    status=1
  fi
fi

if [[ "$(value MOTORIA_MAILER_MOCK)" == "true" ]]; then
  echo "AVISO: MOTORIA_MAILER_MOCK=true: el backend no envía correos de verdad." >&2
fi

for idp in GOOGLE FACEBOOK; do
  v="$(value "MOTORIA_${idp}_ENABLED")"
  if [[ -n "$v" && "$v" != "true" && "$v" != "false" ]]; then
    echo "ERROR: MOTORIA_${idp}_ENABLED debe ser true o false." >&2
    status=1
  elif [[ "$v" == "true" && ( -z "$(value "MOTORIA_${idp}_CLIENT_ID")" || -z "$(value "MOTORIA_${idp}_CLIENT_SECRET")" ) ]]; then
    echo "ERROR: MOTORIA_${idp}_ENABLED=true exige MOTORIA_${idp}_CLIENT_ID y MOTORIA_${idp}_CLIENT_SECRET (README 4.1)." >&2
    status=1
  fi
done

docker compose --env-file "$file" config -q && echo "docker-compose.yml válido con $file."
exit "$status"
