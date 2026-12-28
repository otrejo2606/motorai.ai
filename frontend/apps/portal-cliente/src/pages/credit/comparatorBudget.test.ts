import { describe, expect, it } from 'vitest';
import { comparatorBudget } from './comparatorBudget';

// add-que-carro-me-alcanza: lo que la sección toma del comparador sin volver a pedirlo.
const STATE = { currency: 'CRC' as const, price: 15_000_000, downPct: 20, termMonths: 72 };

describe('comparatorBudget', () => {
  it('toma la prima en monto, el plazo y la cuota más baja de las ofertas que califican', () => {
    const budget = comparatorBudget(
      STATE,
      [
        { qualifies: true, monthlyPayment: 260_000, currency: 'CRC' },
        { qualifies: true, monthlyPayment: 240_000, currency: 'CRC' },
        { qualifies: false, monthlyPayment: 100_000, currency: 'CRC' },
      ],
      505,
    );
    expect(budget).toEqual({ currency: 'CRC', downPayment: 3_000_000, termMonths: 72, suggestedPayment: 240_000 });
  });

  it('convierte la cuota de un producto en dólares a la moneda del comparador antes de comparar', () => {
    // 500 USD × 505 = 252 500 CRC: no gana a 240 000 CRC aunque 500 sea un número menor.
    const budget = comparatorBudget(
      STATE,
      [
        { qualifies: true, monthlyPayment: 500, currency: 'USD' },
        { qualifies: true, monthlyPayment: 240_000, currency: 'CRC' },
      ],
      505,
    );
    expect(budget.suggestedPayment).toBe(240_000);
    const onlyDollars = comparatorBudget(STATE, [{ qualifies: true, monthlyPayment: 500, currency: 'USD' }], 505);
    expect(onlyDollars.suggestedPayment).toBe(252_500);
  });

  it('sin precio no hay prima ni cuota sugerida', () => {
    const budget = comparatorBudget(
      { ...STATE, price: null },
      [{ qualifies: true, monthlyPayment: 240_000, currency: 'CRC' }],
      505,
    );
    expect(budget).toEqual({ currency: 'CRC', downPayment: 0, termMonths: 72, suggestedPayment: null });
  });
});
