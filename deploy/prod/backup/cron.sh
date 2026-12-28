#!/bin/sh
# Evaluación de expresiones de cron de 5 campos para entrypoint.sh (el crond de busybox no ejecuta tareas sin root).
# Admite números, *, listas (a,b), rangos (a-b) y pasos (*/n, a-b/n); el 7 del día de la semana es domingo, como el 0.
# Prueba: sh test-cron.sh

# cron_valid <expresión>: 0 si tiene 5 campos y solo números, *, comas, guiones y /.
cron_valid() {
  set -f
  # shellcheck disable=SC2086
  set -- $1
  set +f
  [ $# -eq 5 ] || return 1
  ! printf '%s' "$*" | grep -q '[^0-9*,/ -]'
}

# cron_match <valor> <campo> <mínimo>: 0 si el valor cumple el campo.
cron_match() {
  value=$1
  old_ifs=$IFS
  IFS=,
  set -f
  for part in $2; do
    step=1
    case "$part" in */*) step=${part#*/}; part=${part%%/*} ;; esac
    case "$part" in
      '*') lo=$3; hi=99 ;;
      *-*) lo=${part%-*}; hi=${part#*-} ;;
      *) lo=$part; if [ "$step" -eq 1 ]; then hi=$part; else hi=99; fi ;;
    esac
    if [ "$value" -ge "$lo" ] && [ "$value" -le "$hi" ] && [ $(((value - lo) % step)) -eq 0 ]; then
      IFS=$old_ifs
      set +f
      return 0
    fi
  done
  IFS=$old_ifs
  set +f
  return 1
}

# cron_due <expresión> <minuto> <hora> <día> <mes> <día de la semana 0-6>: 0 si toca correr.
cron_due() {
  expr=$1
  shift
  set -f
  # shellcheck disable=SC2086
  set -- "$@" $expr
  set +f
  cron_match "$1" "$6" 0 && cron_match "$2" "$7" 0 && cron_match "$4" "$9" 1 || return 1
  dom_ok=1
  dow_ok=1
  cron_match "$3" "$8" 1 || dom_ok=0
  { cron_match "$5" "${10}" 0 || { [ "$5" -eq 0 ] && cron_match 7 "${10}" 0; }; } || dow_ok=0
  # Como cron: si se restringen el día del mes y el de la semana, basta con uno de los dos.
  if [ "$8" != '*' ] && [ "${10}" != '*' ]; then
    [ "$dom_ok" -eq 1 ] || [ "$dow_ok" -eq 1 ]
  else
    [ "$dom_ok" -eq 1 ] && [ "$dow_ok" -eq 1 ]
  fi
}
