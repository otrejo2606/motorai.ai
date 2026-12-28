import { describe, expect, it } from 'vitest';
import { fxEquivalent, type CurrentExchangeRate } from './exchangeRate';

const rate = (value: number, past30: number | null, source: CurrentExchangeRate['source'] = 'BCCR'): CurrentExchangeRate => ({
  available: true,
  today: '2026-12-22',
  date: '2026-12-22',
  rate: value,
  side: 'SELL',
  buy: value - 6,
  sell: value,
  source,
  stale: false,
  variations: [
    { days: 1, past: value, change: 0, percent: 0 },
    { days: 30, past: past30, change: past30 == null ? null : value - past30, percent: null },
  ],
  series: [],
});

describe('equivalente con el tipo de cambio diario (add-tipo-cambio-bccr)', () => {
  it('un precio en dólares muestra colones y la fluctuación a 30 días solo por el tipo de cambio', () => {
    // 20 000 USD: hoy 512,50 → ₡10 250 000; hace 30 días 516,75 → ₡10 335 000: ₡85 000 menos.
    expect(fxEquivalent(20000, 'USD', rate(512.5, 516.75))).toEqual({ currency: 'CRC', amount: 10250000, change30: -85000 });
    expect(fxEquivalent(20000, 'USD', rate(512.5, 510))?.change30).toBe(50000);
  });

  it('sin historial de 30 días no hay frase de fluctuación', () => {
    expect(fxEquivalent(20000, 'USD', rate(512.5, null))).toEqual({ currency: 'CRC', amount: 10250000, change30: null });
  });

  it('un precio en colones muestra dólares sin fluctuación', () => {
    expect(fxEquivalent(10250000, 'CRC', rate(512.5, 500))).toEqual({ currency: 'USD', amount: 20000, change30: null });
  });

  it('sin tasa, sin precio o con otra moneda no muestra nada', () => {
    expect(fxEquivalent(20000, 'USD', { ...rate(512.5, 500), available: false })).toBeNull();
    expect(fxEquivalent(20000, 'USD', undefined)).toBeNull();
    expect(fxEquivalent(null, 'USD', rate(512.5, 500))).toBeNull();
    expect(fxEquivalent(20000, 'EUR', rate(512.5, 500))).toBeNull();
  });
});
