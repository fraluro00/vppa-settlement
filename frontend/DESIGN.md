# Design System — PPA Settlement

**Dirección:** Boletín de mercado energético (estilo OMIE/ESIOS)  
**Modo:** Operate — herramienta interna de operaciones

El vocabulario visual de los portales de datos del mercado eléctrico ibérico (OMIE, ESIOS/REE) aplicado a la herramienta interna. El usuario reconoce el idioma el primer segundo; la herramienta añade lo que el portal no tiene: sus contratos PPA.

---

## Paleta

| Token | Valor | Uso |
|---|---|---|
| `--color-bg` | `#F7F9FB` | Fondo de página |
| `--color-surface` | `#FFFFFF` | Superficie de tarjetas y paneles |
| `--color-header` | `#2C3E50` | Banda de cabecera |
| `--color-primary` | `#1B7340` | Acento REE/ESIOS: nav activo, regla de sección, valores positivos |
| `--color-primary-tint` | `#E8F5E9` | Tinte verde: hover y selección de fila; fondo de liquidación positiva |
| `--color-rule` | `#D1D9E0` | Reglas, bordes de tarjeta |
| `--color-rule-strong` | `#9BAEC1` | Regla de cabecera de tabla |
| `--color-text` | `#1A2733` | Texto principal |
| `--color-text-secondary` | `#607080` | Etiquetas, metadata, texto auxiliar |
| `--color-danger` | `#C0392B` | Valores negativos, error |
| `--color-danger-tint` | `#FEF0EE` | Tinte rojo: alertas, liquidaciones negativas |
| `--color-warning` | `#9A4D00` | Alertas de precio (oscurecido para 4.5:1 con texto blanco y con --color-text) |
| `--color-warning-tint` | `#FEF9ED` | Tinte ámbar: filas de alerta |
| `--color-on-header` | `#FFFFFF` | Texto sobre cabecera oscura |
| `--color-on-header-dim` | `rgba(255,255,255,0.65)` | Texto secundario sobre cabecera |
| `--color-primary-on-dark` | `#4CAF7A` | Verde aclarado para bordes/acentos sobre `--color-header` (el `--color-primary` queda invisible ahí) |
| `--color-warning-on-dark` | `#F0B429` | Ámbar aclarado para acentos sobre `--color-header` (el `--color-warning` queda oscuro ahí); indicador «Reconectando…» |

**Regla:** el verde primario (`--color-primary`) nunca se usa como fondo de área grande. Aparece como `border-top` de sección, color de texto de valores positivos, y indicador activo en nav.

---

## Tipografía

| Token | Valor |
|---|---|
| `--font-sans` | `'Inter', system-ui, -apple-system, sans-serif` |
| `--font-mono` | `'JetBrains Mono', 'Cascadia Code', 'Fira Code', monospace` |

**Uso de mono:** exclusivamente para valores numéricos de mercado (€/MWh, MWh, €). Nunca para etiquetas o texto narrativo.

**Fuentes self-hosted:** `@fontsource/inter` (pesos 400 y 600) y `@fontsource/jetbrains-mono` (400 y 600), importadas en `styles.scss`. Sin peticiones a Google Fonts en producción.

### Escala

| Token | Rem | px | Uso |
|---|---|---|---|
| `--text-2xs` | `0.6875rem` | 11px | Badges, estado más pequeño |
| `--text-xs` | `0.6875rem` | 11px | Etiquetas uppercase de columna (tracked) |
| `--text-sm` | `0.8125rem` | 13px | Cuerpo de tabla, texto secundario |
| `--text-base` | `0.875rem` | 14px | Texto de interfaz estándar |
| `--text-md` | `1rem` | 16px | Subencabezados, nombres de contrato |
| `--text-lg` | `1.125rem` | 18px | Encabezados de sección |
| `--text-xl` | `1.375rem` | 22px | Métricas de resumen |
| `--text-2xl` | `2rem` | 32px | Métrica principal (precio actual) |

### Pesos y tracking

```css
/* Etiquetas (--text-xs con tracking ancho): */
font-size: var(--text-xs);
font-weight: 600;
letter-spacing: 0.05em;
text-transform: uppercase;

/* Cuerpo de tabla: */
font-size: var(--text-sm);
font-weight: 400;
letter-spacing: 0;

/* Valores numéricos: */
font-family: var(--font-mono);
font-variant-numeric: tabular-nums;
```

**Límite de tracking:** mínimo `−0.03em`, máximo `0.06em`. Nunca `−0.04em` o más ajustado.

---

## Espaciado

| Token | Valor | px |
|---|---|---|
| `--space-1` | `0.25rem` | 4 |
| `--space-2` | `0.5rem` | 8 |
| `--space-3` | `0.75rem` | 12 |
| `--space-4` | `1rem` | 16 |
| `--space-5` | `1.25rem` | 20 |
| `--space-6` | `1.5rem` | 24 |
| `--space-8` | `2rem` | 32 |

---

## Elevación

Regla: **borde o sombra, nunca los dos.**

- Tarjetas y paneles en área de trabajo: `border: 1px solid var(--color-rule)` — sin sombra.
- Dropdowns y tooltips: `box-shadow: 0 4px 12px rgba(0,0,0,0.12)` — sin borde.
- Cabecera: sin borde, sin sombra (la diferencia de color es suficiente).

**Prohibido:** `border-left > 1px` en tarjetas, fichas, alertas y callouts. Los estados positivo/negativo en fichas de liquidación se codifican con tinte de fondo (`--color-primary-tint` / `--color-danger-tint`) y color de valor, no con borde lateral.

---

## Radio

| Token | Valor | Uso |
|---|---|---|
| `--radius-sm` | `2px` | Badges, pills, botones pequeños |
| `--radius-md` | `4px` | Tarjetas, inputs, selects |
| `--radius-lg` | `8px` | Modales, paneles flotantes |

---

## Componentes

### Cabecera (`AppShell header`)

```
background: var(--color-header);
height: 44px;
color: var(--color-on-header);
nav a.active → border-bottom: 2px solid var(--color-primary);
```

### Tarjeta de métrica de resumen

```
background: var(--color-surface);
border: 1px solid var(--color-rule);
padding: var(--space-4) var(--space-5);
label: --text-xs, --color-text-secondary, tracking 0.05em, uppercase
value: --text-xl, --font-mono si es número, tabular-nums
```

Sin `border-left`. El tipo de métrica se distingue por color de valor (verde = positivo, ámbar = alerta, rojo = negativo, pizarra = neutral).

### Tabla de datos

```css
/* Cabecera de tabla */
background: var(--color-primary-tint);
border-top: 2px solid var(--color-primary);  /* firma: regla verde superior */
border-bottom: 1px solid var(--color-rule-strong);
font-size: var(--text-xs); font-weight: 600; letter-spacing: 0.05em; text-transform: uppercase;

/* Filas normales */
border-bottom: 1px solid var(--color-rule);
padding: var(--space-2) var(--space-3);

/* Filas alternas (zebra) — tono neutro, el tinte verde queda solo para hover */
background: var(--color-bg);

/* Fila de alerta */
background: var(--color-warning-tint);

/* Hover */
background: var(--color-primary-tint);
```

### Ficha de liquidación

```css
background: var(--color-surface);
border: 1px solid var(--color-rule);
/* Estado: solo tinte de fondo, sin border-left */
/* Positivo: */ background: var(--color-primary-tint); /* muy suave */
/* Negativo: */ background: var(--color-danger-tint);
/* Pendiente/parcial: */ background: var(--color-surface); /* texto en --color-text-secondary + badge "PARCIAL" */
```

### Toast de error/aviso

```css
/* Error */ background: var(--color-danger); color: white;
/* Warning */ background: var(--color-warning); color: white;
/* Info/success */ background: var(--color-header); color: var(--color-on-header);
/* Siempre */ aria-live; dismiss manual para error; auto-dismiss 4s para info
```

### Indicador de conexión en vivo (cabecera)

Junto al usuario, en `--text-xs` y `--color-on-header-dim`: punto de 8 px + texto. «En vivo» con el punto en `--color-primary-on-dark`; «Conectando…» y «Reconectando…» con el punto en `--color-warning-on-dark`; «Abierto en otra pestaña» (el usuario tiene ya 3 streams y el servidor cerró este) con el punto neutro `--color-on-header-dim`, no ámbar porque no es un fallo, y a su lado un botón «Reconectar aquí» (borde fino sobre la cabecera, sin relleno) que reabre el stream en esta pestaña; sin nada cuando el stream está cerrado. El contenedor es una región `aria-live="polite"` que siempre está en el DOM, para que los cambios de estado se anuncien. El estado nunca depende solo del color: el texto lo dice.

### Botón primario

```css
background: var(--color-primary);
color: white;
border-radius: var(--radius-sm);
font-size: var(--text-base); font-weight: 600;
padding: var(--space-2) var(--space-4);
/* Hover: */ filter: brightness(1.1);
/* Disabled: */ opacity: 0.45;
```

### Botón destructivo

```css
/* .btn.btn--danger */
background: var(--color-danger);
color: white;
/* Hover: */ filter: brightness(1.1);
/* Disabled: */ opacity: 0.45;
```

Solo para el paso de confirmación de una acción destructiva (p. ej. «Borrar» en la confirmación inline de una alerta). El botón que abre esa confirmación es `.btn--ghost`; la confirmación lleva además un `.btn--ghost` «Cancelar» que recibe el foco al abrirse, y la fila afectada se tiñe con `row--error`.

### Campo de formulario (`.field`)

Clase global (`styles.scss`): una etiqueta `.field__label` (`--text-xs`, 600, mayúsculas, `--color-text-secondary`) sobre el control, en columna con `--space-1` de separación y `min-width: 0` para que no desborde en filas flex o rejillas. Las pantallas no la redefinen: solo añaden lo suyo (p. ej. `margin-bottom` en el formulario de acceso o `.field--wide` en la rejilla de contratos). El error va debajo con `.field-error`.

### Texto solo para lectores de pantalla (`.visually-hidden`)

Clase global (`styles.scss`) que oculta el texto a la vista pero lo deja en el árbol de accesibilidad: cabeceras de columnas de acciones (`<th><span class="visually-hidden">Acciones</span></th>`) o etiquetas de controles de solo icono. Es `position: absolute`, así que el contenedor con scroll horizontal necesita `position: relative` (como `.table-wrapper` en alertas) para que no escape de él.

---

## Estados obligatorios

| Estado | Realización |
|---|---|
| Hover en fila de tabla | `background: var(--color-primary-tint)` |
| Focus ring | `box-shadow: 0 0 0 2px rgba(27,115,64,0.3)` |
| Disabled | `opacity: 0.45; pointer-events: none` |
| Loading | Skeleton con `background: var(--color-rule)` animado (pulse) |
| Error en campo | `border-color: var(--color-danger)` + mensaje bajo el campo |
| Empty state | Texto centrado en `--color-text-secondary`, sin ilustración |

---

## Iconos

Lucide Icons (consistent stroke 1.5px, 20×20). Nunca Unicode ni emoji en la UI.

---

## Movimiento

Una transición autorizada por componente:
- Toast: `transform: translateY(8px) → translateY(0)` + `opacity: 0 → 1`, 200ms ease-out.
- Nav active: `border-bottom-width` 150ms ease.
- Nada más por defecto. `prefers-reduced-motion` suprime todo excepto los estados de foco.

---

## Accesibilidad

- Contraste texto/fondo mínimo 4.5:1 (texto base sobre `--color-bg` y `--color-surface`).
- `--color-text-secondary` (#607080) sobre `--color-surface` (#FFF): ratio ~4.6:1 ✓
- `--color-primary` (#1B7340) sobre `--color-surface`: ratio ~6.2:1 ✓
- `--color-on-header-dim` sobre `--color-header`: verificar en implementación.
- Regiones `aria-live="polite"` para toasts de info/success, `aria-live="assertive"` para error.
- Focus ring visible en todos los elementos interactivos.
