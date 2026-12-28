import { describe, expect, it } from 'vitest';
import { emptyTiveData, formatTiveMonth, sortTiveDefects, tiveCheckTone, tiveMonth, tiveOutcomeTone, tiveRatingTone } from './tive';

describe('tarjeta TIVE', () => {
  it('colorea las calificaciones: leve ambar, grave y muy grave rojo', () => {
    expect(tiveRatingTone('LEVE')).toBe('warning');
    expect(tiveRatingTone('GRAVE')).toBe('error');
    expect(tiveRatingTone('MUY_GRAVE')).toBe('error');
    expect(tiveRatingTone(null)).toBe('neutral');
  });

  it('colorea el resultado global y las validaciones', () => {
    expect(tiveOutcomeTone('FAVORABLE')).toBe('success');
    expect(tiveOutcomeTone('FAVORABLE_MINOR')).toBe('warning');
    expect(tiveOutcomeTone('UNFAVORABLE')).toBe('error');
    expect(tiveOutcomeTone('DANGEROUS')).toBe('error');
    expect(tiveCheckTone('ALERT')).toBe('warning');
    expect(tiveCheckTone('ERROR')).toBe('error');
  });

  it('ordena los defectos del mas grave al mas leve', () => {
    const sorted = sortTiveDefects([
      { rating: 'LEVE' as const, code: 'a' },
      { rating: null, code: 'b' },
      { rating: 'MUY_GRAVE' as const, code: 'c' },
      { rating: 'GRAVE' as const, code: 'd' },
      { rating: 'LEVE' as const, code: 'e' },
    ]);
    expect(sorted.map((defect) => defect.code)).toEqual(['c', 'd', 'a', 'e', 'b']);
  });

  it('lee «valida hasta» como mes y año', () => {
    expect(tiveMonth('2028-06')?.getMonth()).toBe(5);
    expect(tiveMonth('2028-13')).toBeNull();
    expect(tiveMonth(null)).toBeNull();
    expect(formatTiveMonth('2028-06', 'en-US')).toBe('June 2028');
    expect(formatTiveMonth(undefined, 'es-CR')).toBe('-');
  });

  it('crea una tarjeta vacia para completar a mano', () => {
    expect(emptyTiveData().defects).toEqual([]);
    expect(emptyTiveData().plate).toBeNull();
  });
});
