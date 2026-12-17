import { describe, expect, it } from 'vitest';
import type { ChecklistItem } from '@motoria/api';
import { mergeChecklistResults, mergeObdLines } from './checklistForm';

function item(code: string): ChecklistItem {
  return { code, category: 'ENGINE', required: true, order: 1, labelKey: code, failEffect: 'NONE', active: true } as unknown as ChecklistItem;
}

describe('mergeChecklistResults', () => {
  it('en la primera carga toma los resultados guardados', () => {
    const merged = mergeChecklistResults([item('A'), item('B')], [{ code: 'A', result: 'PASS', notes: 'ok' }], {}, new Set());
    expect(merged).toEqual({ A: { result: 'PASS', notes: 'ok' }, B: { result: '', notes: '' } });
  });

  it('conserva los puntos editados al refrescar la sesion', () => {
    const current = { A: { result: 'FAIL' as const, notes: 'fuga' }, B: { result: '' as const, notes: '' } };
    const merged = mergeChecklistResults(
      [item('A'), item('B')],
      [
        { code: 'A', result: 'PASS', notes: null },
        { code: 'B', result: 'PASS', notes: null },
      ],
      current,
      new Set(['A']),
    );
    expect(merged.A).toEqual({ result: 'FAIL', notes: 'fuga' });
    expect(merged.B).toEqual({ result: 'PASS', notes: '' });
  });
});

describe('mergeObdLines', () => {
  it('usa los codigos del servidor si no hay cambios pendientes', () => {
    expect(mergeObdLines([{ code: 'P0300', description: null }], [], false)).toEqual([{ code: 'P0300', description: '' }]);
  });

  it('no pisa la lista editada', () => {
    const current = [{ code: 'P0171', description: 'mezcla pobre' }];
    expect(mergeObdLines([], current, true)).toBe(current);
  });
});
