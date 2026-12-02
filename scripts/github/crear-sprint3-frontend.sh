#!/usr/bin/env bash
# Crea las tareas del Sprint 3 (Frontend) como sub-issues de la épica de frontend.
# Uso: desde la raíz del repo -> bash scripts/github/crear-sprint3-frontend.sh
# Reanudable: si una issue ya existe con el mismo título, se reutiliza.
set -euo pipefail

command -v gh >/dev/null || { echo "Instala GitHub CLI: brew install gh"; exit 1; }
gh auth status >/dev/null 2>&1 || { echo "Haz login primero: gh auth login"; exit 1; }

REPO="$(gh repo view --json nameWithOwner -q .nameWithOwner)"
OWNER="${REPO%%/*}"
S3="Sprint 3 · Frontend (días 8–10)"

PROJECT_NUMBER="$(gh project list --owner "$OWNER" --limit 100 --format json --jq '.projects[] | select(.title=="PPA Settlement") | .number' | head -1)"
PROJECT_ID="$(gh project view "$PROJECT_NUMBER" --owner "$OWNER" --format json --jq .id)"
SP_FIELD_ID="$(gh project field-list "$PROJECT_NUMBER" --owner "$OWNER" --limit 100 --format json --jq '.fields[] | select(.name=="Story points") | .id' | head -1)"

num_by_title() { gh issue list --state all --limit 300 --json number,title --jq ".[] | select(.title==\"$1\") | .number" | head -1; }

issue() {
  local url item existing
  existing="$(gh issue list --state all --limit 300 --json title,url --jq ".[] | select(.title==\"$1\") | .url" | head -1)"
  if [ -n "$existing" ]; then url="$existing"
  else url="$(gh issue create --title "$1" --label "$2" --milestone "$3" --body "$5")"; fi
  item="$(gh project item-add "$PROJECT_NUMBER" --owner "$OWNER" --url "$url" --format json --jq .id)"
  gh project item-edit --id "$item" --project-id "$PROJECT_ID" --field-id "$SP_FIELD_ID" --number "$4" >/dev/null
  echo "${url##*/}"
}
sub() {
  local child_id
  child_id="$(gh api "repos/$REPO/issues/$2" --jq .id)"
  gh api -X POST "repos/$REPO/issues/$1/sub_issues" -F sub_issue_id="$child_id" >/dev/null 2>&1 || true
}
task_body() { # <descripción> <criterios> <tests> <commit> <sp>
  printf '## Descripción\n%s\n\n## Criterios de aceptación\n%s\n\n## Tests\n%s\n\n## Entrega\n- Commit: `%s`\n- En el PR: `Closes #<este número>`\n- `./mvnw test` en verde y `/revisar-cambios` sin hallazgos críticos\n\n**Story points:** %s\n' "$1" "$2" "$3" "$4" "$5"
}

E_FRONT="$(num_by_title 'Épica · Frontend Angular')"
[ -n "$E_FRONT" ] || { echo "No encuentro la épica de frontend"; exit 1; }

T16=$(issue "T16 · Base del frontend: login, sesión y layout" "tarea,módulo:frontend,módulo:seguridad,prioridad:alta" "$S3" 5 "$(task_body \
'Esqueleto común sobre el que se montan el resto de pantallas: login contra `/api/v1/auth/login`, sesión con signals, interceptor del token, guards por rol, layout con navegación y gestión homogénea de errores.' \
'- [ ] Página de login (`/login`) con formulario reactivo y mensaje de error en 401
- [ ] `AuthService` con signals: `token`, `role`, `isAdmin`, `isAuthenticated`; token en `sessionStorage` y caducidad respetada (`expiresIn`)
- [ ] Interceptor HTTP que añade `Authorization: Bearer` solo a la URL de `api.config.ts`
- [ ] Un 401 de la API cierra sesión y lleva a `/login`; un 403 muestra aviso sin cerrar sesión
- [ ] `authGuard` y `adminGuard` en `app.routes.ts`; directiva o `@if` para ocultar acciones de ADMIN a VIEWER
- [ ] Layout: cabecera con usuario, rol y logout; navegación a Precios, Contratos, Liquidaciones y Alertas (rutas lazy)
- [ ] Errores `ProblemDetail` mostrados en un toast con el `detail` del backend
- [ ] **Sistema de diseño con la skill `impeccable`** antes de maquetar: `frontend/DESIGN.md` con dirección visual de herramienta interna de datos energéticos (tipografía, color, espaciado, densidad, estados) y sus tokens en `styles.scss`. Todas las pantallas posteriores parten de él
- [ ] Interacciones (botones, toasts, navegación) pulidas con `emil-design-eng`; transiciones decididas con `animate` (solo donde aportan)
- [ ] Sin librería de componentes pesada ni fotos de stock, shaders o efectos de marketing' \
'- Vitest: interceptor añade la cabecera solo a la API; 401 hace logout; guards dejan pasar o redirigen según rol
- Vitest: `AuthService` restaura la sesión de `sessionStorage` y la descarta si ha caducado
- Todos los elementos interactivos con `data-testid` para Playwright' \
'feat(frontend): login, sesión y layout' 5)")

T17=$(issue "T17 · Pantalla de precios con gráfica" "tarea,módulo:frontend,módulo:precios,prioridad:alta" "$S3" 3 "$(task_body \
'Gráfica del precio horario de REE para un rango de fechas, que será la pantalla de inicio tras el login.' \
'- [ ] `PricesService` sobre `GET /api/v1/prices?from=&to=`, con rango máximo de 31 días validado en el formulario
- [ ] Gráfica de líneas con eje en hora de Madrid (cambio de hora: días de 23 y 25 horas), una librería ligera (decisión en ADR)
- [ ] Resumen del rango: precio medio, máximo y mínimo con su hora
- [ ] Botón «Ingestar día» visible solo para ADMIN (`POST /prices/ingest`), con estado de carga y resultado
- [ ] Estados de carga, vacío (sin precios para el rango) y error
- [ ] Diseño: maquetada con `impeccable` siguiendo `frontend/DESIGN.md`; tablas y formularios probados con `break-ui` (nombres largos, importes extremos, listas vacías) y corregido lo que rompa' \
'- Vitest: cálculo de media, máximo y mínimo; el botón de ingesta no se renderiza para VIEWER
- Vitest: el formulario rechaza rangos de más de 31 días o con `from > to`' \
'feat(frontend): pantalla de precios con gráfica' 3)")

T18=$(issue "T18 · Pantalla de contratos PPA" "tarea,módulo:frontend,módulo:contratos,prioridad:alta" "$S3" 3 "$(task_body \
'Listado paginado de contratos y formulario de alta y edición para ADMIN.' \
'- [ ] Tabla paginada sobre `GET /api/v1/contracts` (contraparte, tipo, tecnología, precio fijo, potencia, vigencia)
- [ ] Formulario reactivo de alta y edición (solo ADMIN) con las mismas reglas que el backend: precio y potencia > 0 con 2 decimales, `endDate` ≥ `startDate`
- [ ] Errores de validación del backend (400 con `ProblemDetail`) mostrados junto al campo o en el toast
- [ ] VIEWER ve la tabla en modo lectura, sin botones de alta ni edición
- [ ] Importes formateados en `es-ES` (€/MWh, MW)
- [ ] Diseño: maquetada con `impeccable` siguiendo `frontend/DESIGN.md`; tablas y formularios probados con `break-ui` (nombres largos, importes extremos, listas vacías) y corregido lo que rompa' \
'- Vitest: validadores del formulario (decimales, fechas)
- Vitest: VIEWER no ve los botones de alta ni edición' \
'feat(frontend): pantalla de contratos PPA' 3)")

T19=$(issue "T19 · Pantalla de liquidaciones" "tarea,módulo:frontend,módulo:liquidación,prioridad:alta" "$S3" 3 "$(task_body \
'Consulta de liquidaciones por contrato y lanzamiento manual de la liquidación de un mes.' \
'- [ ] Selector de contrato y tabla paginada sobre `GET /api/v1/settlements?contractId=` (periodo, importe, energía, horas liquidadas/esperadas)
- [ ] Indicador de completitud: «completa» o «parcial (n de m horas)» según `hoursSettled` y `expectedHours`
- [ ] Importe formateado en euros `es-ES`; en contratos VIRTUAL, el signo se explica con una leyenda (positivo: el precio fijo superó al spot; negativo: al revés)
- [ ] Botón «Liquidar mes» solo para ADMIN (`POST /settlements/run?period=`), mostrando cuántos contratos se liquidaron y cuáles se saltaron y por qué
- [ ] Un 409 (sin precios para el mes) muestra un mensaje claro, no un error genérico
- [ ] Diseño: maquetada con `impeccable` siguiendo `frontend/DESIGN.md`; tablas y formularios probados con `break-ui` (nombres largos, importes extremos, listas vacías) y corregido lo que rompa' \
'- Vitest: indicador de completitud y formato de importe con signo
- Vitest: el resultado de `run` se muestra con liquidados y saltados' \
'feat(frontend): pantalla de liquidaciones' 3)")

T20=$(issue "T20 · Pantalla de alertas y avisos" "tarea,módulo:frontend,módulo:alertas,prioridad:media" "$S3" 3 "$(task_body \
'Gestión de las alertas propias del usuario y su historial de avisos.' \
'- [ ] Listado de mis alertas (`GET /api/v1/alerts`) con umbral, dirección (por encima / por debajo) y estado
- [ ] Alta (`POST`) y borrado (`DELETE`) disponibles para cualquier rol: cada usuario gestiona las suyas
- [ ] Historial paginado de avisos (`GET /api/v1/alerts/notifications`): hora, precio y alerta que lo disparó
- [ ] Confirmación antes de borrar una alerta (se borran también sus avisos)
- [ ] Diseño: maquetada con `impeccable` siguiendo `frontend/DESIGN.md`; tablas y formularios probados con `break-ui` (nombres largos, importes extremos, listas vacías) y corregido lo que rompa' \
'- Vitest: formulario de alta (umbral obligatorio, dirección)
- Vitest: el borrado pide confirmación' \
'feat(frontend): pantalla de alertas y avisos' 3)")

for t in "$T16" "$T17" "$T18" "$T19" "$T20"; do sub "$E_FRONT" "$t"; done
echo "✓ Sprint 3: #${T16} #${T17} #${T18} #${T19} #${T20} (17 SP) + T11 (SSE) ya existente, en la épica #${E_FRONT}"
