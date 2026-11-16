#!/usr/bin/env bash
# Crea las issues que salen del informe del security-auditor de T9.
# Uso: desde la raíz del repo -> bash scripts/github/crear-issues-seguridad.sh
set -euo pipefail

command -v gh >/dev/null || { echo "Instala GitHub CLI: brew install gh"; exit 1; }
gh auth status >/dev/null 2>&1 || { echo "Haz login primero: gh auth login"; exit 1; }

REPO="$(gh repo view --json nameWithOwner -q .nameWithOwner)"
OWNER="${REPO%%/*}"
S3="Sprint 3 · Frontend (días 8–10)"
S4="Sprint 4 · Despliegue y defensa (días 11–14)"

PROJECT_NUMBER="$(gh project list --owner "$OWNER" --limit 100 --format json --jq '.projects[] | select(.title=="PPA Settlement") | .number' | head -1)"
PROJECT_ID="$(gh project view "$PROJECT_NUMBER" --owner "$OWNER" --format json --jq .id)"
SP_FIELD_ID="$(gh project field-list "$PROJECT_NUMBER" --owner "$OWNER" --limit 100 --format json --jq '.fields[] | select(.name=="Story points") | .id' | head -1)"

num_by_title() { gh issue list --state all --limit 200 --json number,title --jq ".[] | select(.title==\"$1\") | .number" | head -1; }

# issue <título> <etiquetas> <sprint> <story points> <cuerpo>  -> imprime el número (no duplica)
issue() {
  local url item existing
  existing="$(gh issue list --state all --limit 200 --json title,url --jq ".[] | select(.title==\"$1\") | .url" | head -1)"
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

E_FRONT="$(num_by_title 'Épica · Frontend Angular')"
E_SEG="$(num_by_title 'Épica · Seguridad')"

BODY_SSE='## Descripción
El stream SSE `/api/v1/notifications/stream` acepta hoy el JWT en `?access_token=` porque `EventSource` no envía cabeceras. Eso deja el token en logs, historial y `Referer` (hallazgo C-1 del security-auditor en T9, aceptado de forma temporal).

Al hacer el frontend, consumir el stream con `fetch` + `ReadableStream` (o `@microsoft/fetch-event-source`) enviando `Authorization: Bearer`, y eliminar el parámetro de la URL.

## Criterios de aceptación
- [ ] El frontend abre el stream con cabecera `Authorization`, no con query param
- [ ] Se elimina el `BearerTokenResolver` con `setAllowUriQueryParameter(true)`: todas las rutas solo aceptan cabecera
- [ ] Reconexión automática si se corta el stream
- [ ] Al caducar el token, el stream se cierra y se vuelve al login

## Tests
- `SecurityRulesTest`: `?access_token=` en `/notifications/stream` → 401
- Playwright: el aviso de alerta llega en vivo tras iniciar sesión

## Entrega
- Commit: `feat(frontend): SSE autenticado con cabecera`
- En el PR: `Closes #<este número>`

**Story points:** 3'

BODY_HARD='## Descripción
Hallazgos de nivel medio y bajo del informe del security-auditor de T9 que no bloquean la demo.

## Criterios de aceptación
- [ ] `@Size` en los campos de texto de los DTOs de entrada (login, contratos, alertas)
- [ ] `Cache-Control: no-store` en las respuestas 401/403 y en `/auth/login`
- [ ] JWT con `iss` y `jti`; el decoder valida el `iss`
- [ ] Cabeceras de seguridad: `X-Content-Type-Options`, `Referrer-Policy`, `Content-Security-Policy` básica
- [ ] Limitar intentos de login (p. ej. 5 por minuto e IP) para frenar fuerza bruta
- [ ] Revisar dependencias con el BOM de Spring y `mvn dependency-check` (o Dependabot)
- [ ] Decidir y documentar en un ADR: Swagger público en el perfil demo (decisión consciente para la defensa)

## Tests
- Test por cada cabecera y límite añadido
- Volver a pasar el agente `security-auditor` y adjuntar el informe

## Entrega
- Commit: `chore(security): hardening tras auditoría`
- En el PR: `Closes #<este número>`

**Story points:** 3'

N1=$(issue "T11 · SSE autenticado con cabecera (quitar ?access_token=)" "tarea,módulo:frontend,módulo:seguridad,prioridad:alta" "$S3" 3 "$BODY_SSE")
N2=$(issue "T10 · Hardening de seguridad tras auditoría" "tarea,módulo:seguridad,prioridad:baja" "$S4" 3 "$BODY_HARD")

[ -n "$E_FRONT" ] && sub "$E_FRONT" "$N1"
[ -n "$E_SEG" ] && sub "$E_SEG" "$N2"

echo "✓ Issues #${N1} (Sprint 3) y #${N2} (Sprint 4)"
