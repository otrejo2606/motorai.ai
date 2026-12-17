/**
 * Lectura estricta de importes y enteros escritos a mano en el backoffice. Nunca se quitan caracteres en silencio:
 * lo que no calza con un formato conocido es un error, y el valor interpretado se muestra antes de guardar.
 *
 * Formatos aceptados:
 * - miles con punto, coma o espacio, en grupos de tres: «12 500 000», «12.500.000», «12,500,000»;
 * - decimales con punto o coma y hasta dos cifras: «100.50», «100,5» (solo si se permiten decimales);
 * - sin separadores: «12500000».
 * Un signo menos, letras u otros simbolos son error.
 */
export type ParseResult = { ok: true; value: number } | { ok: false; error: 'format' | 'decimals' };

const THOUSANDS = /^\d{1,3}(?:([ .,])\d{3})(?:\1\d{3})*$/;
const DECIMAL = /^\d+(?:[.,](\d{1,2}))?$/;

export function parseAmount(text: string, options: { decimals: boolean }): ParseResult | null {
  const clean = text.replace(/[\u00a0\u202f]/g, ' ').trim();
  if (clean === '') return null;
  if (THOUSANDS.test(clean)) {
    return { ok: true, value: Number(clean.replace(/[ .,]/g, '')) };
  }
  const decimal = DECIMAL.exec(clean);
  if (decimal) {
    if (decimal[1] !== undefined && !options.decimals) return { ok: false, error: 'decimals' };
    return { ok: true, value: Number(clean.replace(',', '.')) };
  }
  return { ok: false, error: 'format' };
}

/** Formats an amount exactly as it will be saved, cents included when present. */
export function formatExactAmount(value: number, currency: string, language: string): string {
  const locale = language === 'en' ? 'en-US' : 'es-CR';
  const cents = !Number.isInteger(value);
  const digits = { minimumFractionDigits: cents ? 2 : 0, maximumFractionDigits: 2 };
  try {
    return new Intl.NumberFormat(locale, { style: 'currency', currency, ...digits }).format(value);
  } catch {
    return new Intl.NumberFormat(locale, digits).format(value);
  }
}
