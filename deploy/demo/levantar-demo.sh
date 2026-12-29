#!/usr/bin/env bash
# Construye las imágenes del demo con el código de esta carpeta, lo levanta y espera a que esté listo.
# Conserva los datos: nunca borra volúmenes. No cambia de rama ni modifica los archivos de esta carpeta.
#
#   ./levantar-demo.sh                 todo, con el generador de videos (su imagen pesa unos 4 GB)
#   ./levantar-demo.sh --sin-videos    sin el generador de videos (si ya está corriendo, no lo detiene)
#   ./levantar-demo.sh --sin-construir levanta con las imágenes que ya existen
set -euo pipefail

usage() { sed -n '2,7p' "$0" | sed 's/^# *//'; }

wait_docker() {
  if docker info >/dev/null 2>&1; then
    return 0
  fi
  local app="/c/Program Files/Docker/Docker/Docker Desktop.exe"
  if [[ ! -f "$app" ]]; then
    echo "Docker no responde. Ábralo y vuelva a correr este script." >&2
    return 1
  fi
  echo "Docker está apagado: abriendo Docker Desktop..."
  "$app" >/dev/null 2>&1 &
  local try
  for try in $(seq 1 60); do
    if docker info >/dev/null 2>&1; then
      return 0
    fi
    sleep 5
  done
  echo "Docker Desktop no respondió en 5 minutos." >&2
  return 1
}

wait_url() {
  local name="$1" url="$2" try
  for try in $(seq 1 60); do
    if curl --silent --fail --max-time 5 --output /dev/null "$url"; then
      echo "  OK  $name  $url"
      return 0
    fi
    sleep 5
  done
  echo "  NO RESPONDE  $name  $url" >&2
  return 1
}

main() {
  local videos=1 build=1 arg
  for arg in "$@"; do
    case "$arg" in
      --sin-videos) videos=0 ;;
      --sin-construir) build=0 ;;
      -h|--help) usage; exit 0 ;;
      *) echo "Opción desconocida: $arg" >&2; usage >&2; exit 2 ;;
    esac
  done
  cd "$(dirname "$0")"

  local compose=(docker compose)
  if [[ "$videos" == 1 ]]; then
    compose+=(--profile videos)
  fi

  # El código que se construye es el de esta carpeta: avisa si no es el mismo de master en GitHub.
  local warning=""
  if ! git fetch --quiet origin master; then
    warning="AVISO: no se pudo consultar GitHub; no se sabe si este código es el de master."
  elif ! git diff --quiet FETCH_HEAD; then
    warning="AVISO: el código de esta carpeta es distinto al de master en GitHub."
  elif [[ -n "$(git ls-files --others --exclude-standard -- ../../backend ../../frontend ../../marketing/tiktok)" ]]; then
    warning="AVISO: hay archivos nuevos sin agregar a git que entrarán en las imágenes."
  fi
  echo "Rama: $(git branch --show-current) · commit: $(git log -1 --format='%h %s')"
  if [[ -n "$warning" ]]; then
    echo "$warning"
  fi

  wait_docker

  if [[ "$build" == 1 ]]; then
    echo "Construyendo las imágenes (la primera vez tarda varios minutos)..."
    "${compose[@]}" build
  fi

  echo "Levantando el demo..."
  # El backend puede reiniciarse una vez si arranca antes que RabbitMQ; un segundo intento lo resuelve.
  if ! "${compose[@]}" up --detach --no-build; then
    echo "El primer intento no terminó; reintento en 20 s..."
    sleep 20
    if ! "${compose[@]}" up --detach --no-build; then
      "${compose[@]}" ps --all
      echo "El demo no levantó. Últimas líneas del backend y de la carga de datos:" >&2
      "${compose[@]}" logs --tail 40 backend seed >&2
      exit 1
    fi
  fi

  local service code
  for service in seed seed-local; do
    code="$(docker wait "$("${compose[@]}" ps --all --quiet "$service")")"
    if [[ "$code" != 0 ]]; then
      echo "Falló la carga de datos ($service):" >&2
      "${compose[@]}" logs --tail 40 "$service" >&2
      exit 1
    fi
  done

  echo "Comprobando los servicios:"
  local failed=0
  wait_url "Portal    " http://localhost:5173/ || failed=1
  wait_url "Backoffice" http://localhost:5174/ || failed=1
  wait_url "Ingreso   " http://localhost:8180/realms/motoria || failed=1

  if [[ -f docker-compose.override.yml ]] && grep -q "TOKEN: PEGUE_AQUI_EL_TOKEN" docker-compose.override.yml; then
    echo "AVISO: falta el token de Credid en docker-compose.override.yml; las consultas de placa y cédula van a fallar."
  fi
  if [[ -n "$warning" ]]; then
    echo "$warning"
  fi
  if [[ "$failed" == 1 ]]; then
    "${compose[@]}" ps --all
    exit 1
  fi
  echo "Demo arriba. Si el navegador muestra la versión anterior, recargue con Ctrl+F5."
}

main "$@"
