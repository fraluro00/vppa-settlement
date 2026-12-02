# Avisos de terceros

Este repositorio incluye, en `.claude/skills/`, *skills* de asistente de código de terceros que se usan para diseñar y revisar el frontend. Se redistribuyen bajo sus licencias originales, que son permisivas, y aquí se conservan sus avisos de copyright. El código propio del proyecto no depende de ellas: son herramientas de desarrollo.

Las versiones exactas instaladas están en [`skills-lock.json`](skills-lock.json). Para reinstalarlas o actualizarlas: `npx skills add <origen>`.

| Skill (carpeta en `.claude/skills/`) | Origen | Licencia | Copyright |
|---|---|---|---|
| `animate`, `animation-performance`, `break-ui`, `emil-design-eng`, `improve-animations`, `review-animations` | [emilkowalski/skill](https://github.com/emilkowalski/skills) | MIT | © 2026 Emil Kowalski |
| `impeccable` | [pbakaus/impeccable](https://github.com/pbakaus/impeccable) | Apache-2.0 | © 2025 Paul Bakaus |
| `impeccable/reference/ios.md` y `impeccable/reference/android.md` (dentro de `impeccable`, derivados de otra obra) | [ehmo/platform-design-skills](https://github.com/ehmo/platform-design-skills) | MIT | © 2026 (el original no indica titular) |

`design-taste-frontend` ([Leonxlnx/taste-skill](https://github.com/Leonxlnx/taste-skill), MIT, © 2026 Leonxlnx) figura en `skills-lock.json` pero **no se incluye** en el repositorio (está en `.gitignore`).

## Modificaciones

Los ficheros se instalaron con `npx skills add` el 2026-11-15 y no se han modificado en este repositorio (se añadieron en un único commit y no se han tocado después).

- Las seis skills de Emil Kowalski son idénticas, fichero a fichero, a su repositorio de origen.
- `impeccable` declara la versión 4.9.1. De sus 69 ficheros, 55 coinciden exactamente con la etiqueta `skill-v4.9.1` del original; los 14 restantes difieren en retoques puntuales de redacción y de finales de línea, probablemente porque se instaló un commit de la rama principal posterior a esa etiqueta. Además, el original ha seguido evolucionando (la versión actual es la 4.13.0).
- `ios.md` y `android.md` coinciden con los del original.

## Texto de las licencias

### MIT: emilkowalski/skill

```text
MIT License

Copyright (c) 2026 Emil Kowalski

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

### MIT: ehmo/platform-design-skills

`impeccable` incluye dos ficheros derivados de esta obra (reglas de las Human Interface Guidelines de Apple y de Material Design 3, reescritas por su autor), tal como indica su `NOTICE.md`.

```text
MIT License

Copyright (c) 2026

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

### Apache License 2.0: pbakaus/impeccable

Copyright 2025 Paul Bakaus. Licenciado bajo la Apache License, Version 2.0; el texto completo está en [`licenses/impeccable-Apache-2.0.txt`](licenses/impeccable-Apache-2.0.txt) y en <http://www.apache.org/licenses/LICENSE-2.0>.

Del `NOTICE.md` del original, lo que afecta a lo que se redistribuye aquí: los ficheros `reference/ios.md` y `reference/android.md` de `impeccable` están destilados de `platform-design-skills` de ehmo (licencia MIT, arriba). El resto de avisos de ese fichero (fuentes de la extensión de navegador y reglas de consentimiento) se refieren a código que **no** forma parte de lo incluido en este repositorio.
