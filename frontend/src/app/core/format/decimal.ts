const OPTIONS: Intl.NumberFormatOptions = {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
  // es-ES omite el separador en 4 cifras (1234,50); 'always' mantiene la columna alineada.
  useGrouping: 'always',
};

const PLAIN = new Intl.NumberFormat('es-ES', OPTIONS);
const SIGNED = new Intl.NumberFormat('es-ES', { ...OPTIONS, signDisplay: 'exceptZero' });

/** es-ES, 2 decimales y separador de miles siempre: 1.234,50. `signed` añade +/- (el cero no lleva signo). */
export function formatDecimal(value: number, signed = false): string {
  return (signed ? SIGNED : PLAIN).format(value);
}
