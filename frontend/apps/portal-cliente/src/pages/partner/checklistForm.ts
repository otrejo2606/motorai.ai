import { DTC_CODE_PATTERN, normalizeDtcCode, type ChecklistItem, type ChecklistOutcome, type ChecklistResultView, type ObdCodeStatus, type ObdCodeView } from '@motoria/api';

export interface ChecklistEntry {
  result: ChecklistOutcome | '';
  notes: string;
}

export interface ObdLine {
  code: string;
  /** Texto del escaner o del taller. */
  description: string;
  status: ObdCodeStatus;
  /** Como quedo guardado (catalogo, gravedad, origen); no viene en una linea nueva. */
  stored?: ObdCodeView;
}

/**
 * Estado del formulario de la revision mecanica a partir de la sesion del servidor. Los puntos que el aliado ya
 * modifico (dirty) conservan el valor en pantalla: refrescar la sesion (p. ej. al subir una foto) no pisa cambios
 * pendientes de guardar.
 */
export function mergeChecklistResults(
  items: ChecklistItem[],
  stored: ChecklistResultView[],
  current: Record<string, ChecklistEntry>,
  dirty: ReadonlySet<string>,
): Record<string, ChecklistEntry> {
  const merged: Record<string, ChecklistEntry> = {};
  for (const item of items) {
    const pending = current[item.code];
    if (dirty.has(item.code) && pending) {
      merged[item.code] = pending;
      continue;
    }
    const saved = stored.find((result) => result.code === item.code);
    merged[item.code] = { result: saved ? saved.result : '', notes: saved?.notes ?? '' };
  }
  return merged;
}

/** Codigos OBD: si el aliado ya edito la lista se conserva la de pantalla; si no, se toma la del servidor. */
export function mergeObdLines(stored: ObdCodeView[], current: ObdLine[], dirty: boolean): ObdLine[] {
  if (dirty) return current;
  return stored.map((code) => ({
    code: code.code,
    description: code.scannerDescription ?? '',
    status: code.status ?? 'ACTIVE',
    stored: code,
  }));
}

/** Codigo escrito a mano valido: OBD-II (P0300) u OBD-I de 2 a 4 digitos; admite minusculas, espacios y guiones. */
export function isValidObdCode(value: string): boolean {
  return DTC_CODE_PATTERN.test(normalizeDtcCode(value));
}

/** Lineas para guardar: sin vacias, normalizadas y sin repetir el codigo. */
export function obdLinesToSave(lines: ObdLine[]): { code: string; description?: string; status: ObdCodeStatus; faultByte?: string }[] {
  const seen = new Set<string>();
  const result: { code: string; description?: string; status: ObdCodeStatus; faultByte?: string }[] = [];
  for (const line of lines) {
    const code = normalizeDtcCode(line.code);
    if (code === '' || seen.has(code)) continue;
    seen.add(code);
    const faultByte = line.stored && line.stored.code === code ? line.stored.faultByte ?? undefined : undefined;
    result.push({ code, description: line.description.trim() || undefined, status: line.status, faultByte });
  }
  return result;
}
