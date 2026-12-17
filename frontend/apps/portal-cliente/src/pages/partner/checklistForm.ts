import type { ChecklistItem, ChecklistOutcome, ChecklistResultView, ObdCodeView } from '@motoria/api';

export interface ChecklistEntry {
  result: ChecklistOutcome | '';
  notes: string;
}

export interface ObdLine {
  code: string;
  description: string;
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
  return stored.map((code) => ({ code: code.code, description: code.description ?? '' }));
}
