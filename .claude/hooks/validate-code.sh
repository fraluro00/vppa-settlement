#!/usr/bin/env bash
# Hook PostToolUse: se ejecuta tras cada Edit/Write de Claude.
# Salir con código 2 devuelve el mensaje a Claude para que corrija.
set -euo pipefail

input="$(cat)"
file="$(printf '%s' "$input" | python3 -c 'import json,sys; print(json.load(sys.stdin).get("tool_input",{}).get("file_path",""))')"
[ -z "$file" ] || [ ! -f "$file" ] && exit 0

# 1. Nunca secretos en el código.
if grep -nEi '(jwt[-_]?secret|password|api[-_]?key)[[:space:]]*[:=][[:space:]]*"?[A-Za-z0-9_\-]{12,}' "$file" \
   | grep -vE '\$\{|dev-secret|example|changeme' >/dev/null; then
  echo "Posible secreto en $file. Muévelo a una variable de entorno y documéntalo en .env.example." >&2
  exit 2
fi

# 2. El dominio no puede depender de Spring.
if [[ "$file" == */domain/*.java ]] && grep -nE '^import org\.springframework|^import jakarta\.persistence' "$file" >/dev/null; then
  echo "$file está en domain/ y no puede importar Spring ni JPA (ver .claude/rules/backend-style.md)." >&2
  exit 2
fi

# 3. Formatear frontend con Prettier.
if [[ "$file" == */frontend/src/*.ts || "$file" == */frontend/src/*.html || "$file" == */frontend/src/*.scss ]]; then
  (cd "$CLAUDE_PROJECT_DIR/frontend" && npx --no-install prettier --write "$file" >/dev/null 2>&1) || true
fi

exit 0
