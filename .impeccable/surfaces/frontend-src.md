---
version: 1
slug: "frontend-src"
primary_target: "frontend/src"
related_targets: []
---

## Direction contract

THESIS: La herramienta que habla el idioma del mercado que supervisa. El portal OMIE/ESIOS — que el usuario ya consulta a diario — reimaginado como consola de operaciones con sus contratos PPA integrados. Rehúsa el dashboard SaaS genérico (azul saturado, tarjetas flotantes, gradientes).

OWN-WORLD: Fondo gris-azulado muy suave (#F7F9FB). Superficie blanca (#FFFFFF) para el contenido. Cabecera pizarra oscura (#2C3E50). Verde REE/ESIOS (#1B7340) como acento primario: activo en nav, top-rule de la hoja de contenido, y color de los valores positivos. Rojo sobrio (#C0392B) para valores negativos y alertas. Inter grotesca variable en todos los pesos; JetBrains Mono para valores numéricos. Densidad media-alta: líneas de tabla a 8px de padding, cabeceras de sección con `border-top: 2px solid var(--color-primary)`, cero decoración.

STORY: El analista abre la herramienta antes de la reunión de las 9h. Ve de un vistazo el precio actual, el promedio del día y su posición neta del mes. Baja a la tabla horaria — mismo léxico que la web de OMIE — y lee cuándo saltó la alerta. A la derecha, las fichas de liquidación. Sin aprender nada nuevo.

FIRST VIEWPORT: Banda de cabecera pizarra (44 px) con nombre del producto + nav (tab activo con indicador verde inferior) + usuario. Franja de 4 tarjetas de resumen en blanco sobre la cabecera, separadas por reglas 1px; valor en 22px, etiqueta en 10px tracked. Área de trabajo en dos columnas: izquierda (2/3) = box de sparkline línea fina + tabla de precios con cabecera verde top-rule y zebra en tint verde; derecha (1/3) = fichas de liquidación apiladas (bg tint verde/rojo suave según signo). Sin border-left en tarjetas ni fichas.

FORM: Posición 4 de mi lista ordenada por resonancia (boletín de mercado energético OMIE/MIBEL), en el registro safer por petición explícita del usuario. seed:6d9d119c6bdccb9d.

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance.
