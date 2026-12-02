#!/usr/bin/env bash
# Crea las tareas del Sprint 4 (despliegue y defensa) como sub-issues de sus épicas.
# Uso: desde la raíz del repo -> bash scripts/github/crear-sprint4-despliegue.sh
# Reanudable: si una issue ya existe con el mismo título, se reutiliza.
set -euo pipefail

command -v gh >/dev/null || { echo "Instala GitHub CLI: brew install gh"; exit 1; }
gh auth status >/dev/null 2>&1 || { echo "Haz login primero: gh auth login"; exit 1; }

REPO="$(gh repo view --json nameWithOwner -q .nameWithOwner)"
OWNER="${REPO%%/*}"
S4="Sprint 4 · Despliegue y defensa (días 11–14)"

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

E_DEPLOY="$(num_by_title 'Épica · Despliegue y E2E')"
E_DEF="$(num_by_title 'Épica · Preparar la defensa')"
[ -n "$E_DEPLOY" ] && [ -n "$E_DEF" ] || { echo "No encuentro las épicas del sprint 4"; exit 1; }

T21=$(issue "T21 · Backend en Render con Kafka y PostgreSQL de Aiven" "tarea,módulo:infra,prioridad:alta" "$S4" 5 "$(task_body \
'Desplegar el backend con el perfil `demo` en Render (Docker) contra Kafka y PostgreSQL de Aiven, siguiendo la skill `desplegar-demo`. Claude no despliega: prepara configuración y pasos, y yo ejecuto.' \
'- [ ] Antes de desplegar: agente `security-auditor` sobre `main`; ningún hallazgo crítico o alto abierto
- [ ] `backend/Dockerfile` multi-stage, imagen mínima, usuario no root, `-Xmx350m` (plan gratuito)
- [ ] Perfil `demo`: Kafka y PostgreSQL de Aiven por SSL (truststore/keystore como *Secret Files*), sin valores por defecto para secretos (`JWT_SECRET`, hashes, credenciales): la app no arranca si faltan
- [ ] Topics creados en Aiven (máx. 5, 2 particiones) y Flyway aplicado al arrancar
- [ ] `/actuator/health` en `UP` con Kafka y base de datos; Render usa ese endpoint como health check
- [ ] Arranque en frío documentado (Render duerme tras 15 min): cómo despertarlo antes de la demo
- [ ] `.env.example` completo y README con las variables de Render' \
'- `DemoProfileConfigTest` sigue en verde
- Humo manual: login, ingesta (stub o REE) y liquidación contra el despliegue' \
'chore(infra): despliegue del backend en Render' 5)")

T22=$(issue "T22 · Frontend en Vercel conectado al backend" "tarea,módulo:infra,módulo:frontend,prioridad:alta" "$S4" 3 "$(task_body \
'Publicar el frontend en Vercel apuntando al backend de Render.' \
'- [ ] Proyecto de Vercel con raíz `frontend/` y `environment.ts` de producción con la URL de Render
- [ ] `vercel.json` con rewrites de SPA (recargar `/alertas` no da 404) y cabeceras de seguridad básicas
- [ ] `CORS_ORIGINS` en Render con el dominio de Vercel (sin `*`)
- [ ] El stream SSE funciona a través de Vercel → Render: indicador «En vivo» y latido visibles
- [ ] Humo completo en producción: login ADMIN y VIEWER, precios, contratos, liquidar mes, alerta en vivo' \
'- `ng build` de producción sin avisos
- Checklist de humo en el README, marcada tras el despliegue' \
'chore(infra): despliegue del frontend en Vercel' 3)")

T23=$(issue "T23 · Tests e2e de los flujos de la demo" "tarea,módulo:infra,prioridad:alta" "$S4" 5 "$(task_body \
'Cubrir con Playwright los flujos que se enseñarán en la defensa, contra el stack local con el stub de REE, y ejecutarlos en CI.' \
'- [ ] Flujos: login por rol y permisos (VIEWER sin acciones de ADMIN), precios (consulta e ingesta), alta y edición de contrato, liquidar mes (incluido 409 sin precios), alerta en vivo (ya existe)
- [ ] Cada test crea y limpia sus datos; ninguno depende de lo que haya en la base
- [ ] Page objects por pantalla y selectores solo por `data-testid`
- [ ] Job de CI `e2e`: levanta docker compose, backend con el stub de REE y frontend, y ejecuta Playwright; guarda traza y capturas si falla
- [ ] `/break-ui` no necesario aquí: ya hecho por pantalla' \
'- Toda la suite en verde en local y en CI, dos ejecuciones seguidas (sin tests intermitentes)' \
'test(e2e): flujos de la demo' 5)")

T24=$(issue "T24 · Datos de demo reproducibles" "tarea,módulo:infra,prioridad:media" "$S4" 2 "$(task_body \
'Un script que deje el entorno (local o desplegado) con datos coherentes para la demo y otro para limpiarlo.' \
'- [ ] `scripts/demo/seed`: contratos variados (VIRTUAL y PAY_AS_PRODUCED, solar y eólica, uno con fin de vigencia), precios de un mes completo (incluido un día con cambio de hora) y liquidación de ese mes, todo vía API
- [ ] Alerta de ejemplo del viewer que se dispare en directo con la siguiente ingesta
- [ ] `scripts/demo/reset`: deja la base como recién desplegada (sin tocar usuarios)
- [ ] Funciona contra local y contra Render (URL y credenciales por variables de entorno)' \
'- Ejecutar seed dos veces seguidas no duplica datos (idempotente)' \
'chore(demo): scripts de datos de demo' 2)")

T25=$(issue "T25 · Documentación final y guion de la defensa" "tarea,prioridad:alta" "$S4" 3 "$(task_body \
'Dejar el repositorio listo para que el tribunal lo entienda sin mí, y el guion de 15 minutos.' \
'- [ ] README final: qué es, captura, arquitectura (diagrama de módulos y flujo Kafka), cómo ejecutarlo en local, enlaces a la demo, credenciales de demo, limitaciones conocidas
- [ ] Índice de ADR (0001–0006) con una línea por decisión; revisar que ninguno haya quedado desactualizado
- [ ] `docs/defensa.md`: guion de 15 min (problema de negocio → demo en vivo → arquitectura → decisiones → calidad y seguridad → qué haría con más tiempo)
- [ ] Preguntas probables con respuesta corta (por qué Kafka, AFTER_COMMIT vs outbox, cambio de hora, idempotencia, seguridad, por qué monolito modular)
- [ ] Métricas: número de tests por tipo, cobertura si está disponible, informes del security-auditor' \
'- Revisión: alguien que no conoce el proyecto arranca el stack en local solo con el README' \
'docs: documentación final y guion de la defensa' 3)")

T26=$(issue "T26 · Pruebas manuales y ensayo de la demo" "tarea,prioridad:alta" "$S4" 2 "$(task_body \
'Checklist manual sobre el entorno desplegado y ensayo cronometrado.' \
'- [ ] `docs/pruebas-manuales.md` con casos por pantalla y rol, marcados sobre producción
- [ ] Prueba en Chrome, Firefox y Safari, y a 1280 px y móvil
- [ ] Plan B ensayado: REE caído (stub), Render dormido (despertar antes), sin conexión (vídeo o capturas de respaldo)
- [ ] Dos ensayos cronometrados del guion (≤ 15 min) y ajustes tras cada uno' \
'- Checklist completa sin fallos abiertos de prioridad alta' \
'docs: pruebas manuales y ensayo' 2)")

for t in "$T21" "$T22" "$T23" "$T24"; do sub "$E_DEPLOY" "$t"; done
for t in "$T25" "$T26"; do sub "$E_DEF" "$t"; done
echo "✓ Sprint 4: #${T21} #${T22} #${T23} #${T24} (despliegue) y #${T25} #${T26} (defensa) — 20 SP + T10 hardening ya existente"
