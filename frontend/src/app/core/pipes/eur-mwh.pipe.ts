import { Pipe, PipeTransform } from '@angular/core';

const FMT = new Intl.NumberFormat('es-ES', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

/** Formats a price as "169,48 €/MWh" (es-ES). Pass false to omit the unit. */
@Pipe({ name: 'eurMwh', standalone: true, pure: true })
export class EurMwhPipe implements PipeTransform {
  transform(value: number | null | undefined, showUnit = true): string {
    if (value == null) return '—';
    return showUnit ? `${FMT.format(value)} €/MWh` : FMT.format(value);
  }
}
