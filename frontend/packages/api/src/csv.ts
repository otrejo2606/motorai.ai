const FORMULA_START = /^[=+\-@\t\r]/;
// Control characters other than tab, LF and CR (C0, DEL and C1).
// eslint-disable-next-line no-control-regex
const CONTROL = /[\u0000-\u0008\u000b\u000c\u000e-\u001f\u007f-\u009f]/g;

/**
 * Celda de texto de un CSV exportado (auditoría B2): quita los caracteres de control salvo tabulador, LF y CR,
 * antepone un apóstrofo si empieza por = + - @, tabulador o CR (una hoja de cálculo no la leerá como fórmula) y la
 * entrecomilla (comillas internas duplicadas) si se neutralizó o contiene el separador, comillas, CR, LF o tabulador.
 * `always` entrecomilla siempre.
 */
export function csvCell(value: string | number | null | undefined, separator = ',', always = false): string {
  let text = String(value ?? '').replace(CONTROL, '');
  const neutralized = FORMULA_START.test(text);
  if (neutralized) {
    text = "'" + text;
  }
  const quote = always || neutralized || text.includes(separator) || /["\r\n\t]/.test(text);
  return quote ? '"' + text.replace(/"/g, '""') + '"' : text;
}
