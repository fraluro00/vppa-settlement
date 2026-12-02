#!/usr/bin/env bash
# Crea las tareas del Sprint 2 (Kafka) como sub-issues de la épica de mensajería.
# Uso: desde la raíz del repo -> bash scripts/github/crear-sprint2-kafka.sh
# Reanudable: si una issue ya existe con el mismo título, se reutiliza.
set -euo pipefail

command -v gh >/dev/null || { echo "Instala GitHub CLI: brew install gh"; exit 1; }
gh auth status >/dev/null 2>&1 || { echo "Haz login primero: gh auth login"; exit 1; }

REPO="$(gh repo view --json nameWithOwner -q .nameWithOwner)"
OWNER="${REPO%%/*}"
S2="Sprint 2 · Kafka (días 6–7)"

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

E_KAFKA="$(num_by_title 'Épica · Mensajería con Kafka')"
[ -n "$E_KAFKA" ] || { echo "No encuentro la épica de Kafka"; exit 1; }

T12=$(issue "T12 · Infraestructura Kafka y publicadores reales" "tarea,módulo:kafka,prioridad:alta" "$S2" 5 "$(task_body \
'Sustituir los tres `Log*EventPublisher` por publicadores Kafka y dejar la base común lista para el resto del sprint.' \
'- [ ] `KafkaTopicsConfig` crea los 4 topics de `Topics` (2 particiones, máximo del plan de Aiven)
- [ ] Serialización JSON de los eventos de `shared/events` con Jackson 3; los consumidores ignoran campos desconocidos
- [ ] Productor con `acks=all` e idempotencia activada
- [ ] `KafkaPriceEventPublisher`, `KafkaContractEventPublisher` y `KafkaSettlementEventPublisher` con la clave de `kafka-conventions.md`
- [ ] Publicación **tras el commit** de la transacción (`@TransactionalEventListener(AFTER_COMMIT)` o equivalente), para no emitir eventos de cambios que hicieron rollback. Decisión documentada en un ADR (vs. outbox)
- [ ] Un `group-id` por módulo consumidor (no el `ppa-settlement` global)
- [ ] Los `Log*EventPublisher` se eliminan' \
'- Integración con Testcontainers (Kafka real): crear un contrato publica `ContractCreated` en `contracts.events` con clave `contractId`
- Rollback de la transacción → no se publica nada
- Clase base de test con el contenedor de Kafka estático y `@ServiceConnection`' \
'feat(kafka): publicadores Kafka tras commit' 5)")

T13=$(issue "T13 · Alertas reactivas a la ingesta de precios" "tarea,módulo:kafka,módulo:alertas,prioridad:alta" "$S2" 5 "$(task_body \
'Consumidor de `market.prices.ingested` en `notifications`: evalúa todas las alertas activas contra los precios del día y avisa por SSE solo al `owner` de cada alerta disparada.' \
'- [ ] `@KafkaListener` sin lógica: delega en `EvaluateAlertsUseCase` (application)
- [ ] Usa el `AlertEvaluator` del dominio (ABOVE ≥, BELOW ≤)
- [ ] Idempotente: tabla `alert_notification` con `UNIQUE(alert_id, hour)` (migración V5). Reprocesar el mismo evento o reingerir el mismo día no vuelve a avisar
- [ ] Cada aviso se envía por SSE solo a los emisores del `owner` (registro por usuario de T9)
- [ ] `GET /api/v1/alerts/notifications` paginado con los avisos del usuario autenticado' \
'- Unitario del caso de uso: precio que cruza el umbral dispara; el mismo evento dos veces deja un solo aviso
- Testcontainers: publicar `PriceIngested` → aparece la fila en `alert_notification`
- Test de controlador del GET con `jwt(VIEWER)`: solo ve sus avisos' \
'feat(alerts): alertas reactivas a la ingesta de precios' 5)")

T14=$(issue "T14 · Liquidación reactiva y aviso de liquidación" "tarea,módulo:kafka,módulo:liquidación,prioridad:media" "$S2" 3 "$(task_body \
'Al ingerir precios, re-liquidar automáticamente el mes al que pertenece el día. Cuando se calcula una liquidación, avisar por SSE a los ADMIN.' \
'- [ ] Consumidor de `market.prices.ingested` en `settlement` que llama a `RunSettlementUseCase` con el `YearMonth` del día ingerido (en hora de Madrid)
- [ ] Idempotente gracias al upsert `(contract_id, period)` de T8: reprocesar no duplica filas
- [ ] Consumidor de `settlement.calculated` en `notifications` que emite un evento SSE `settlement` solo a usuarios con rol ADMIN
- [ ] `POST /settlements/run` sigue existiendo para relanzar a mano' \
'- Testcontainers: publicar `PriceIngested` de un día → existe la liquidación de ese mes con `hoursSettled` = 24 × días con precio
- Mismo evento dos veces → una sola fila por contrato y periodo
- Unitario: el SSE de liquidación no llega a un emisor VIEWER' \
'feat(settlement): liquidación reactiva a la ingesta' 3)")

T15=$(issue "T15 · Reintentos y dead letter topic" "tarea,módulo:kafka,prioridad:alta" "$S2" 3 "$(task_body \
'Manejo de errores homogéneo para todos los consumidores, según `kafka-conventions.md`.' \
'- [ ] `DefaultErrorHandler` con 3 reintentos y backoff exponencial
- [ ] Tras agotar reintentos, `DeadLetterPublishingRecoverer` a `events.dlt` con cabeceras de error (topic, partición, offset, excepción)
- [ ] Errores no reintentables (deserialización, validación) van directos a la DLT
- [ ] Mensaje mal formado (poison pill) no bloquea la partición
- [ ] Log de cada mensaje enviado a la DLT sin datos sensibles' \
'- Testcontainers: un consumidor que falla siempre → 3 intentos y el mensaje acaba en `events.dlt` con las cabeceras
- JSON inválido en `market.prices.ingested` → directo a DLT y el siguiente mensaje se procesa' \
'feat(kafka): reintentos y dead letter topic' 3)")

for t in "$T12" "$T13" "$T14" "$T15"; do sub "$E_KAFKA" "$t"; done
echo "✓ Sprint 2: #${T12} #${T13} #${T14} #${T15} (16 SP) en la épica #${E_KAFKA}"
