import { Pipe, PipeTransform } from '@angular/core';
import { formatDecimal } from '../format/decimal';

/** Formats a capacity as "169,48 MW" (es-ES). Pass false to omit the unit. */
@Pipe({ name: 'mw', standalone: true, pure: true })
export class MwPipe implements PipeTransform {
  transform(value: number | null | undefined, showUnit = true): string {
    if (value == null) return '—';
    return showUnit ? `${formatDecimal(value)} MW` : formatDecimal(value);
  }
}
