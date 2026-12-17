import { describe, expect, it } from 'vitest';
import { parseAmount } from './amounts';

describe('parseAmount', () => {
  it('reads thousands separators in groups of three', () => {
    expect(parseAmount('12 500 000', { decimals: true })).toEqual({ ok: true, value: 12500000 });
    expect(parseAmount('12.500.000', { decimals: true })).toEqual({ ok: true, value: 12500000 });
    expect(parseAmount('12,500,000', { decimals: true })).toEqual({ ok: true, value: 12500000 });
    expect(parseAmount('12\u00a0500', { decimals: false })).toEqual({ ok: true, value: 12500 });
  });

  it('reads decimals instead of gluing the digits', () => {
    expect(parseAmount('100.50', { decimals: true })).toEqual({ ok: true, value: 100.5 });
    expect(parseAmount('100,5', { decimals: true })).toEqual({ ok: true, value: 100.5 });
    expect(parseAmount('100.50', { decimals: false })).toEqual({ ok: false, error: 'decimals' });
  });

  it('rejects signs, letters and mixed separators', () => {
    expect(parseAmount('-100', { decimals: true })).toEqual({ ok: false, error: 'format' });
    expect(parseAmount('12a00', { decimals: true })).toEqual({ ok: false, error: 'format' });
    expect(parseAmount('1.250,000', { decimals: true })).toEqual({ ok: false, error: 'format' });
    expect(parseAmount('₡100', { decimals: true })).toEqual({ ok: false, error: 'format' });
  });

  it('treats an empty field as no value', () => {
    expect(parseAmount('  ', { decimals: true })).toBeNull();
  });
});
