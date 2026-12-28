import { describe, expect, it } from 'vitest';
import type { ChecklistItem } from '@motoria/api';
import { isValidObdCode, mergeChecklistResults, mergeObdLines, obdLinesToSave } from './checklistForm';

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
    expect(mergeObdLines([{ code: 'P0300', description: null }], [], false)).toEqual([
      { code: 'P0300', description: '', status: 'ACTIVE', stored: { code: 'P0300', description: null } },
    ]);
  });

  it('no pisa la lista editada', () => {
    const current = [{ code: 'P0171', description: 'mezcla pobre', status: 'ACTIVE' as const }];
    expect(mergeObdLines([], current, true)).toBe(current);
  });
});

describe('codigos OBD de la captura (add-lectura-obd)', () => {
  it('toma la descripcion del escaner y el estado guardados', () => {
    const lines = mergeObdLines(
      [{ code: 'P0420', description: 'Catalizador', scannerDescription: 'Cat eff low', status: 'PENDING', origin: 'RULES' }],
      [],
      false,
    );
    expect(lines[0]).toMatchObject({ code: 'P0420', description: 'Cat eff low', status: 'PENDING' });
  });

  it('valida codigos OBD-II y OBD-I escritos a mano', () => {
    expect(isValidObdCode('p0-300')).toBe(true);
    expect(isValidObdCode('21')).toBe(true);
    expect(isValidObdCode('P4300')).toBe(false);
    expect(isValidObdCode('ABCDEFG')).toBe(false);
  });

  it('normaliza, quita vacias y repetidas y conserva el byte de falla del codigo importado', () => {
    const stored = { code: 'U0100', description: null, faultByte: '87', status: 'ACTIVE' as const };
    expect(
      obdLinesToSave([
        { code: ' u0100 ', description: '', status: 'ACTIVE', stored },
        { code: '', description: 'x', status: 'ACTIVE' },
        { code: 'p0-300', description: ' Falla ', status: 'UNKNOWN' },
        { code: 'P0300', description: 'otra', status: 'ACTIVE' },
      ]),
    ).toEqual([
      { code: 'U0100', description: undefined, status: 'ACTIVE', faultByte: '87' },
      { code: 'P0300', description: 'Falla', status: 'UNKNOWN', faultByte: undefined },
    ]);
  });
});
