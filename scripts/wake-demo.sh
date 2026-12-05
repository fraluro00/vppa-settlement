#!/usr/bin/env bash
# Despierta el backend de Render y espera a que esté listo para la demo.
# Uso: scripts/wake-demo.sh https://<url-del-backend> [segundos-máximos]    (por defecto 480 s = 8 min)
# Solo HTTPS: rechaza cualquier otra URL y curl tampoco sigue redirecciones a otros protocolos.
#
# Render duerme el servicio tras 15 min sin tráfico y, al despertarlo, la JVM arranca de cero con 0,1 CPU:
# en local se han medido unos 5-7 min. El script pregunta primero a /actuator/health/liveness (¿ha arrancado
# el proceso?) y después a /actuator/health/readiness (¿llega a PostgreSQL y a Kafka?). Si la instancia está
# viva pero no lista, lo más probable es que Aiven tenga apagado uno de los servicios (README, «Rutina de la demo»).
set -uo pipefail

URL="${1:-}"
MAX="${2:-480}"
if [ -z "$URL" ] || [ "$URL" = "-h" ] || [ "$URL" = "--help" ]; then
  sed -n '2,4p' "$0" | sed 's/^# \{0,1\}//'
  exit 2
fi
# Solo https:// (en minúsculas). Una «URL» que empezara por «-» se leería como una opción de curl; no pasa este filtro.
case "$URL" in
  https://?*) ;;
  *) echo "La URL debe empezar por https:// (recibida: $URL)." >&2; exit 2;;
esac
URL="${URL%/}"
case "$MAX" in ''|*[!0-9]*) echo "El tiempo máximo debe ser un número de segundos." >&2; exit 2;; esac

# Código HTTP y si el cuerpo dice «UP»; ambos hacen falta (Render sirve una página propia mientras despierta).
sondear() { # $1 = ruta → imprime «up» o «down:<código>»
  local cuerpo codigo
  # --proto y --proto-redir: solo HTTPS, también al seguir redirecciones; «--» marca el fin de las opciones.
  cuerpo="$(curl -s --proto '=https' --proto-redir '=https' --max-time 10 -w '\n%{http_code}' -- "$URL$1" 2>/dev/null)" || { echo "down:sin-respuesta"; return; }
  codigo="${cuerpo##*$'\n'}"
  if [ "$codigo" = "200" ] && printf '%s' "$cuerpo" | grep -q '"status":"UP"'; then echo "up"; else echo "down:$codigo"; fi
}

inicio=$(date +%s)
viva_desde=""
estado_anterior=""
while :; do
  ahora=$(date +%s); t=$((ahora - inicio))
  if [ "$t" -ge "$MAX" ]; then
    echo "✗ No está listo tras $((MAX / 60)) min $((MAX % 60)) s."
    if [ -n "$viva_desde" ]; then
      echo "  La instancia arrancó, pero readiness no pasa: comprueba en la consola de Aiven que PostgreSQL y Kafka están en Running."
    else
      echo "  La instancia no ha arrancado: mira el log del despliegue en Render."
    fi
    exit 1
  fi
  if [ -z "$viva_desde" ]; then
    r="$(sondear /actuator/health/liveness)"
    if [ "$r" = "up" ]; then
      viva_desde=$t; echo "[$(printf '%3d' "$t") s] ✓ La instancia ha arrancado (liveness UP). Esperando a PostgreSQL y Kafka…"
      continue
    fi
    estado="esperando a que arranque la instancia ($r)"
  else
    r="$(sondear /actuator/health/readiness)"
    if [ "$r" = "up" ]; then echo "[$(printf '%3d' "$t") s] ✓ Listo (readiness UP: base de datos y Kafka alcanzables)."; exit 0; fi
    estado="instancia viva, readiness aún no ($r)"
  fi
  # Se informa al cambiar de estado y, si no cambia, cada 30 s.
  if [ "$estado" != "$estado_anterior" ] || [ $((t % 30)) -lt 10 ]; then
    echo "[$(printf '%3d' "$t") s] … $estado"
    estado_anterior="$estado"
  fi
  sleep 10
done
