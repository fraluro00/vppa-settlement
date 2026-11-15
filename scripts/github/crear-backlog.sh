#!/usr/bin/env bash
# Crea el backlog estilo Jira en GitHub: etiquetas, sprints (milestones), épicas,
# tareas como sub-issues, y un Project con story points.
# Uso: desde la raíz del repo -> bash scripts/github/crear-backlog.sh
set -euo pipefail

command -v gh >/dev/null || { echo "Instala GitHub CLI: brew install gh"; exit 1; }
gh auth status >/dev/null 2>&1 || { echo "Haz login primero: gh auth login"; exit 1; }
if ! gh auth status 2>&1 | grep -q "project"; then
  echo "Hace falta permiso para Projects. Se abrirá el navegador para concederlo."
  gh auth refresh -s project
fi

REPO="$(gh repo view --json nameWithOwner -q .nameWithOwner)"
OWNER="${REPO%%/*}"
REPO_NAME="${REPO#*/}"
echo "Repositorio: $REPO"

# Reanudable: si algo ya existe se reutiliza, no se duplica.

# ---------- Etiquetas ----------
label() { gh label create "$1" --color "$2" --description "$3" --force >/dev/null; }
label "épica"              "5319e7" "Agrupa varias tareas (Epic en Jira)"
label "tarea"              "0e8a16" "Unidad de trabajo de un sprint"
label "bug"                "d73a4a" "Algo no funciona"
label "prioridad:alta"     "b60205" "Bloquea la demo si no está"
label "prioridad:media"    "fbca04" "Importante, pero la demo funciona sin ello"
label "prioridad:baja"     "c5def5" "Mejora si sobra tiempo"
label "módulo:precios"     "1d76db" "Ingesta y consulta de precios de REE"
label "módulo:contratos"   "1d76db" "Contratos PPA"
label "módulo:alertas"     "1d76db" "Alertas de precio"
label "módulo:liquidación" "1d76db" "Cálculo de liquidaciones"
label "módulo:seguridad"   "1d76db" "Login, JWT y roles"
label "módulo:kafka"       "1d76db" "Mensajería y eventos"
label "módulo:frontend"    "1d76db" "Angular"
label "módulo:infra"       "1d76db" "CI, despliegue y entornos"
echo "✓ Etiquetas"

# ---------- Sprints (milestones) ----------
S1="Sprint 1 · Núcleo backend (días 3–5)"
S2="Sprint 2 · Kafka (días 6–7)"
S3="Sprint 3 · Frontend (días 8–10)"
S4="Sprint 4 · Despliegue y defensa (días 11–14)"
EXISTING_MS="$(gh api "repos/$REPO/milestones?state=all&per_page=100" --jq '.[].title')"
for s in "$S1" "$S2" "$S3" "$S4"; do
  if ! printf '%s\n' "$EXISTING_MS" | grep -Fxq "$s"; then
    gh api "repos/$REPO/milestones" -f title="$s" >/dev/null
  fi
done
echo "✓ Sprints"

# ---------- Project (tablero) ----------
PROJECT_NUMBER="$(gh project list --owner "$OWNER" --limit 100 --format json --jq '.projects[] | select(.title=="PPA Settlement") | .number' | head -1)"
if [ -z "$PROJECT_NUMBER" ]; then
  PROJECT_NUMBER="$(gh project create --owner "$OWNER" --title "PPA Settlement" --format json --jq .number)"
fi
PROJECT_ID="$(gh project view "$PROJECT_NUMBER" --owner "$OWNER" --format json --jq .id)"
gh project link "$PROJECT_NUMBER" --owner "$OWNER" --repo "$REPO_NAME" >/dev/null 2>&1 || true
SP_FIELD_ID="$(gh project field-list "$PROJECT_NUMBER" --owner "$OWNER" --limit 100 --format json --jq '.fields[] | select(.name=="Story points") | .id' | head -1)"
if [ -z "$SP_FIELD_ID" ]; then
  SP_FIELD_ID="$(gh project field-create "$PROJECT_NUMBER" --owner "$OWNER" --name "Story points" --data-type NUMBER --format json --jq .id)"
fi
echo "✓ Project #${PROJECT_NUMBER}"

# ---------- Helpers ----------
# issue <título> <etiquetas> <sprint> <story points> <cuerpo>  -> imprime el número
issue() {
  local url item existing
  existing="$(gh issue list --state all --limit 200 --json number,title,url --jq ".[] | select(.title==\"$1\") | .url" | head -1)"
  if [ -n "$existing" ]; then
    url="$existing"
  else
    url="$(gh issue create --title "$1" --label "$2" --milestone "$3" --body "$5")"
  fi
  item="$(gh project item-add "$PROJECT_NUMBER" --owner "$OWNER" --url "$url" --format json --jq .id)"
  if [ "$4" != "0" ]; then
    gh project item-edit --id "$item" --project-id "$PROJECT_ID" --field-id "$SP_FIELD_ID" --number "$4" >/dev/null
  fi
  echo "${url##*/}"
}
# sub <número épica> <número tarea>
sub() {
  local child_id
  child_id="$(gh api "repos/$REPO/issues/$2" --jq .id)"
  gh api -X POST "repos/$REPO/issues/$1/sub_issues" -F sub_issue_id="$child_id" >/dev/null 2>&1 || true
}
epic_body() {
  printf '## Objetivo\n%s\n\n## Tareas\nLas tareas de esta épica aparecen como sub-issues abajo.\n\n## Definición de hecho\n- [ ] Todas las sub-issues cerradas\n- [ ] Tests en verde y CI pasando\n- [ ] Revisado con el subagente `code-reviewer`\n' "$1"
}
task_body() { # <descripción> <criterios> <tests> <commit> <sp>
  printf '## Descripción\n%s\n\n## Criterios de aceptación\n%s\n\n## Tests\n%s\n\n## Entrega\n- Commit: `%s`\n- En el PR: `Closes #<este número>`\n- `./mvnw test` en verde y `/revisar-cambios` sin hallazgos críticos\n\n**Story points:** %s\n' "$1" "$2" "$3" "$4" "$5"
}

# ---------- Épicas ----------
E1=$(issue "Épica · Precios de mercado" "épica,módulo:precios,prioridad:alta" "$S1" 0 "$(epic_body 'Ingerir a diario el precio horario de REE, guardarlo y exponerlo para la gráfica y las alertas.')")
E2=$(issue "Épica · Contratos PPA" "épica,módulo:contratos,prioridad:alta" "$S1" 0 "$(epic_body 'Alta, consulta y edición de contratos PPA con validación y errores homogéneos.')")
E3=$(issue "Épica · Alertas de precio" "épica,módulo:alertas,prioridad:media" "$S1" 0 "$(epic_body 'Que el usuario defina umbrales y sepamos qué alertas salta cada precio.')")
E4=$(issue "Épica · Liquidación de PPAs" "épica,módulo:liquidación,prioridad:alta" "$S1" 0 "$(epic_body 'Calcular la liquidación mensual de cada contrato a partir de precios y producción.')")
E5=$(issue "Épica · Seguridad" "épica,módulo:seguridad,prioridad:alta" "$S1" 0 "$(epic_body 'Login con JWT y roles ADMIN / VIEWER; cerrar la API.')")
E6=$(issue "Épica · Mensajería con Kafka" "épica,módulo:kafka,prioridad:alta" "$S2" 0 "$(epic_body 'Sustituir los publicadores de log por Kafka: topics, consumidores idempotentes, reintentos, DLT y tests con Testcontainers.')")
E7=$(issue "Épica · Frontend Angular" "épica,módulo:frontend,prioridad:alta" "$S3" 0 "$(epic_body 'Login, gráfica de precios, alertas, contratos, liquidaciones y avisos en vivo por SSE.')")
E8=$(issue "Épica · Despliegue y E2E" "épica,módulo:infra,prioridad:alta" "$S4" 0 "$(epic_body 'Demo en Vercel + Render + Aiven y tests Playwright de los flujos de la demo.')")
E9=$(issue "Épica · Preparar la defensa" "épica,prioridad:alta" "$S4" 0 "$(epic_body 'Pruebas manuales, README, ADRs y ensayo del guion de 15 minutos.')")
echo "✓ Épicas #${E1} a #${E9}"

# ---------- Tareas del Sprint 1 ----------
T1=$(issue "T1 · Persistencia de precios horarios" "tarea,módulo:precios,prioridad:alta" "$S1" 2 "$(task_body \
'Entidad JPA `HourlyPriceEntity` y repositorio en `prices/infrastructure`, mapeados a `HourlyPrice` del dominio.' \
'- [ ] Guardado idempotente: si la hora ya existe se actualiza el precio (upsert)
- [ ] El dominio no depende de JPA' \
'- `@DataJpaTest`: guardar dos veces la misma hora deja una sola fila' \
'feat(prices): persistencia de precios horarios' 2)")
T2=$(issue "T2 · Cliente de la REData API de REE" "tarea,módulo:precios,prioridad:alta" "$S1" 3 "$(task_body \
'`ReeClient.fetchDayAheadPrices(LocalDate)` llama a `mercados/precios-mercados-tiempo-real` y devuelve los precios del día en hora de Madrid.' \
'- [ ] Respuesta real guardada en `src/test/resources/ree/precios-ejemplo.json`
- [ ] Timeout, 5xx o JSON inesperado lanzan `PriceSourceUnavailableException`' \
'- `MockRestServiceServer`: mapeo correcto, día con cambio de hora (23 o 25 horas) y error de REE' \
'feat(prices): cliente de la REData API de REE' 3)")
T3=$(issue "T3 · Caso de uso de ingesta diaria" "tarea,módulo:precios,prioridad:alta" "$S1" 3 "$(task_body \
'`IngestDailyPricesUseCase` descarga, guarda y publica `PriceIngested` a través del puerto `PriceEventPublisher` (implementación temporal que escribe en el log).' \
'- [ ] `PriceIngestionJob` usa el caso de uso
- [ ] Si REE falla reintenta 3 veces y registra el error sin tumbar la app' \
'- Unitarios del caso de uso con dobles de prueba' \
'feat(prices): ingesta diaria con puerto de eventos' 3)")
T4=$(issue "T4 · API de precios" "tarea,módulo:precios,prioridad:alta" "$S1" 2 "$(task_body \
'`GET /api/v1/prices?from=&to=` para la gráfica y `POST /api/v1/prices/ingest?date=` para lanzar la ingesta en la demo.' \
'- [ ] Rango máximo de 31 días; si no, 400
- [ ] Documentado en Swagger
- [ ] La ingesta manual quedará solo para ADMIN tras T9' \
'- `@WebMvcTest` de ambos endpoints' \
'feat(prices): endpoints de consulta e ingesta manual' 2)")
T5=$(issue "T5 · CRUD de contratos PPA" "tarea,módulo:contratos,prioridad:alta" "$S1" 5 "$(task_body \
'Entidad, repositorio y casos de uso para crear, listar, consultar y actualizar contratos. `POST/GET/PUT /api/v1/contracts`.' \
'- [ ] DTOs `record` validados
- [ ] `@RestControllerAdvice` común con `ProblemDetail` (400, 404, 409)
- [ ] Publica `ContractCreated` / `ContractUpdated` vía puerto `ContractEventPublisher`' \
'- Validaciones del dominio, `@WebMvcTest` del controlador y del manejo de errores' \
'feat(contracts): CRUD de contratos PPA' 5)")
T6=$(issue "T6 · Alertas de precio por umbral" "tarea,módulo:alertas,prioridad:media" "$S1" 3 "$(task_body \
'Dominio `PriceAlert` y `AlertEvaluator` (Java puro) que decide qué alertas salta un precio. `POST/GET/DELETE /api/v1/alerts`.' \
'- [ ] Direcciones `ABOVE` y `BELOW`
- [ ] Las alertas inactivas no saltan' \
'- Unitarios del evaluador: igual al umbral, por encima, por debajo e inactiva' \
'feat(alerts): alertas de precio por umbral' 3)")
T7=$(issue "T7 · Perfil de producción sintético" "tarea,módulo:liquidación,prioridad:media" "$S1" 2 "$(task_body \
'`ProductionProfileGenerator` en `settlement/domain` genera la energía horaria (MWh) a partir de la potencia del contrato.' \
'- [ ] Solar: curva diurna y 0 de noche
- [ ] Eólica: pseudoaleatoria con semilla fija (reproducible)
- [ ] Nunca supera la potencia instalada' \
'- Unitarios de los tres criterios' \
'feat(settlement): perfil de producción sintético' 2)")
T8=$(issue "T8 · Liquidación mensual de contratos" "tarea,módulo:liquidación,prioridad:alta" "$S1" 5 "$(task_body \
'`SettleContractUseCase`: precios del mes + producción sintética + `SettlementCalculator`. `GET /api/v1/settlements?contractId=` y `POST /api/v1/settlements/run?period=YYYY-MM`.' \
'- [ ] Upsert por `(contract_id, period)`
- [ ] Publica `SettlementCalculated` vía puerto `SettlementEventPublisher`' \
'- Unitario del caso de uso e idempotencia (dos ejecuciones del mismo mes dejan una fila)' \
'feat(settlement): liquidación mensual de contratos' 5)")
T9=$(issue "T9 · Login con JWT y roles" "tarea,módulo:seguridad,prioridad:alta" "$S1" 5 "$(task_body \
'`POST /api/v1/auth/login` devuelve un JWT HS256 de 1 hora con el rol. Usuarios `admin` (ADMIN) y `viewer` (VIEWER) en memoria con contraseña BCrypt desde variables de entorno.' \
'- [ ] Quitado el `permitAll()` temporal de `SecurityConfig`
- [ ] ADMIN escribe y VIEWER solo lee
- [ ] El stream SSE requiere token
- [ ] Revisado con el subagente `security-auditor`' \
'- Login correcto e incorrecto, 401 sin token y 403 de VIEWER al escribir' \
'feat(security): login con JWT y roles' 5)")
echo "✓ Tareas #${T1} a #${T9}"

# ---------- Jerarquía épica -> tareas ----------
for t in "$T1" "$T2" "$T3" "$T4"; do sub "$E1" "$t"; done
sub "$E2" "$T5"
sub "$E3" "$T6"
sub "$E4" "$T7"; sub "$E4" "$T8"
sub "$E5" "$T9"
echo "✓ Sub-issues enlazadas"

echo
echo "Listo. Tablero: https://github.com/users/$OWNER/projects/${PROJECT_NUMBER}"
echo "Abre el Project y añade una vista Board (agrupada por Status) para tener el tablero tipo Jira."
