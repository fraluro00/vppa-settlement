import { Pipe, PipeTransform } from '@angular/core';
import { formatDecimal } from '../format/decimal';

/** Formats an amount as "1.234,56 €" (es-ES). Pass true to force an explicit +/- sign. */
@Pipe({ name: 'eur', standalone: true, pure: true })
export class EurPipe implements PipeTransform {
  transform(value: number | null | undefined, signed = false): string {
    if (value == null) return '—';
    return `${formatDecimal(value, signed)} €`;
  }
}
