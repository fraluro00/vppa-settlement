import { Pipe, PipeTransform } from '@angular/core';

const FMT = new Intl.NumberFormat('es-ES', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

/** Formats a capacity as "169,48 MW" (es-ES). Pass false to omit the unit. */
@Pipe({ name: 'mw', standalone: true, pure: true })
export class MwPipe implements PipeTransform {
  transform(value: number | null | undefined, showUnit = true): string {
    if (value == null) return '—';
    return showUnit ? `${FMT.format(value)} MW` : FMT.format(value);
  }
}
