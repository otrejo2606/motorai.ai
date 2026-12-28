import { costaRicaLocalToIso } from '@motoria/ui';

/** Numero opcional de un campo de texto: vacio → null. */
export function optionalNumber(value: string): number | null {
  const trimmed = value.trim();
  if (!trimmed) return null;
  const number = Number(trimmed);
  return Number.isFinite(number) ? number : null;
}

/** Texto opcional: vacio → null. */
export function optionalText(value: string): string | null {
  const trimmed = value.trim();
  return trimmed ? trimmed : null;
}

/** Fecha y hora de un campo datetime-local en hora de Costa Rica → ISO (o null). */
export function localToIso(value: string): string | null {
  return value ? costaRicaLocalToIso(value) : null;
}
