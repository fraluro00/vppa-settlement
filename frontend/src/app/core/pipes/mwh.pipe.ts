import { Pipe, PipeTransform } from '@angular/core';
import { formatDecimal } from '../format/decimal';

/** Formats an energy as "169,48 MWh" (es-ES). Pass false to omit the unit. */
@Pipe({ name: 'mwh', standalone: true, pure: true })
export class MwhPipe implements PipeTransform {
  transform(value: number | null | undefined, showUnit = true): string {
    if (value == null) return '—';
    return showUnit ? `${formatDecimal(value)} MWh` : formatDecimal(value);
  }
}
