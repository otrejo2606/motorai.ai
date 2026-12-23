#!/bin/sh
# Buzón de correo del demo: un servidor SMTP mínimo que NO entrega nada. Recibe los correos de Keycloak (restablecer
# la contraseña) y los escribe en el log del contenedor, con el enlace en una línea aparte para copiarlo:
#   docker compose logs mail
# Solo para el demo local: sin TLS, sin autenticación y sin reenvío. Lo ejecuta `nc -e` una vez por conexión, con la
# conexión en la entrada y la salida estándar; lo que va al log sale por el descriptor 2.
set -u
CR="$(printf '\r')"
say() { printf '%s\r\n' "$1"; }
log() { printf '%s\n' "$1" >&2; }

message="$(mktemp)"
trap 'rm -f "$message"' EXIT
in_data=0
say "220 buzon.motoria.demo ESMTP (demo: no entrega correos)"
while IFS= read -r line; do
  line="${line%"$CR"}"
  if [ "$in_data" = 1 ]; then
    if [ "$line" = "." ]; then
      in_data=0
      say "250 2.0.0 Recibido"
      # Cuerpo «quoted-printable»: se unen los cortes de línea (= al final) y se restituye el signo igual, para que
      # el enlace quede entero. Del encabezado solo se muestran remitente, destinatario y asunto.
      decoded="$(sed -e ':a' -e '/=$/{N;s/=\n//;ba' -e '}' "$message" | sed -e 's/=3D/=/g')"
      log "================ CORREO DEL DEMO (no se envió a nadie) ================"
      sed -e '/^$/q' "$message" | grep -i -E '^(From|To|Subject):' | while IFS= read -r header; do
        case "$header" in
          *'=?UTF-8?Q?'*)
            # Asunto con tildes («encoded-word»): _ es espacio y =XX un byte en hexadecimal.
            text="$(printf '%s' "$header" | sed -e 's/=?UTF-8?Q?//g' -e 's/?=//g' -e 's/_/ /g' -e 's/%/%%/g' -e 's/=\([0-9A-F][0-9A-F]\)/\\x\1/g')"
            # shellcheck disable=SC2059
            printf "$text\n" >&2 ;;
          *) log "$header" ;;
        esac
      done
      link="$(printf '%s\n' "$decoded" | grep -o -E 'https?://[^ "<>]*/login-actions/action-token[^ "<>]*' | head -n 1 | sed -e 's/&amp;/\&/g')"
      if [ -n "$link" ]; then
        log "ENLACE: $link"
      else
        printf '%s\n' "$decoded" >&2
      fi
      log "======================================================================="
      : > "$message"
    else
      # RFC 5321: una línea que empieza con punto llega con un punto de más.
      case "$line" in ..*) line="${line#.}" ;; esac
      printf '%s\n' "$line" >> "$message"
    fi
    continue
  fi
  case "$(printf '%s' "$line" | cut -c1-4 | tr 'a-z' 'A-Z')" in
    EHLO) say "250-buzon.motoria.demo"; say "250 8BITMIME" ;;
    HELO) say "250 buzon.motoria.demo" ;;
    DATA) in_data=1; say "354 Termine con una línea que solo tenga un punto" ;;
    QUIT) say "221 2.0.0 Hasta luego"; exit 0 ;;
    *) say "250 2.0.0 OK" ;;
  esac
done
