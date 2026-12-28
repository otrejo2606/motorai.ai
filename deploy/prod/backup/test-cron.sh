#!/bin/sh
# Prueba de cron.sh (horario de los respaldos), sin base de datos:  sh test-cron.sh
set -eu
here="$(cd "$(dirname "$0")" && pwd)"
. "$here/cron.sh"
fail() { echo "FALLO: $*" >&2; exit 1; }
yes() { cron_due "$1" $2 || fail "\"$1\" debía correr en $2"; }
no() { if cron_due "$1" $2; then fail "\"$1\" no debía correr en $2"; fi; }

# minuto hora día mes día-de-la-semana
yes '30 2 * * *' '30 2 20 12 0'
no '30 2 * * *' '31 2 20 12 0'
no '30 2 * * *' '30 3 20 12 0'
yes '*/15 * * * *' '45 7 1 1 3'
no '*/15 * * * *' '46 7 1 1 3'
yes '0 1-5/2 * * *' '0 3 1 1 3'
no '0 1-5/2 * * *' '0 4 1 1 3'
yes '0 0 1,15 * *' '0 0 15 6 2'
no '0 0 1,15 * *' '0 0 16 6 2'
yes '0 4 * * 7' '0 4 20 12 0'
yes '0 4 * * 1-5' '0 4 22 12 2'
no '0 4 * * 1-5' '0 4 20 12 0'
# Día del mes y de la semana restringidos: basta con uno (como cron).
yes '0 4 1 * 1' '0 4 7 12 1'
yes '0 4 1 * 1' '0 4 1 12 3'
no '0 4 1 * 1' '0 4 2 12 3'
yes '0 0 */2 * *' '0 0 3 1 3'
no '0 0 */2 * *' '0 0 2 1 3'
cron_valid '30 2 * * *' || fail "expresión válida rechazada"
if cron_valid '30 2 * *'; then fail "aceptó 4 campos"; fi
if cron_valid '30 2 * * MON'; then fail "aceptó nombres"; fi
if cron_valid '30 2 * * *; rm -rf /'; then fail "aceptó caracteres raros"; fi
echo "test-cron: todo correcto"
