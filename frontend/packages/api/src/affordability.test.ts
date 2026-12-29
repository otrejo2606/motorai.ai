import { describe, expect, it } from 'vitest';
import {
  AFFORDABLE_ROW_SIZE,
  affordabilityRequestReady,
  affordableListings,
  estimatedMonthlyPayment,
  financeableByAge,
  priceInCurrency,
} from './affordability';
import { monthlyPayment } from './partsFit';

const RESULT = {
  currency: 'CRC' as const,
  downPayment: 3_000_000,
  termMonths: 60,
  annualRate: 12,
  exchangeRate: 505,
};

describe('¿Qué carro me alcanza? (add-que-carro-me-alcanza)', () => {
  it('convierte el precio del anuncio a la moneda del presupuesto y omite el precio a consultar', () => {
    expect(priceInCurrency({ price: 18_500_000, currency: 'CRC' }, 'CRC', 505)).toBe(18_500_000);
    expect(priceInCurrency({ price: 20_000, currency: 'USD' }, 'CRC', 505)).toBe(10_100_000);
    expect(priceInCurrency({ price: 10_100_000, currency: 'CRC' }, 'USD', 505)).toBe(20_000);
    expect(priceInCurrency({ price: null as unknown as number, currency: 'CRC' }, 'CRC', 505)).toBeNull();
    expect(priceInCurrency({ price: 0, currency: 'CRC' }, 'CRC', 505)).toBeNull();
  });

  it('estima la cuota con la misma fórmula del portal, la prima y el plazo del resultado', () => {
    // ₡13 000 000 − ₡3 000 000 de prima = ₡10 000 000 al 12 % por 60 meses.
    expect(estimatedMonthlyPayment({ price: 13_000_000, currency: 'CRC' }, RESULT)).toBe(monthlyPayment(10_000_000, 12, 60));
    expect(estimatedMonthlyPayment({ price: 13_000_000, currency: 'CRC' }, RESULT)).toBe(222_444);
    // Un anuncio en dólares se convierte con el tipo de cambio del resultado.
    // $20 000 a ₡505 = ₡10 100 000; menos la prima, ₡7 100 000.
    expect(estimatedMonthlyPayment({ price: 20_000, currency: 'USD' }, RESULT)).toBe(monthlyPayment(7_100_000, 12, 60));
    // La prima cubre el precio: sin cuota.
    expect(estimatedMonthlyPayment({ price: 2_500_000, currency: 'CRC' }, RESULT)).toBe(0);
    // Sin tasa (ningún producto financia) no hay estimación.
    expect(estimatedMonthlyPayment({ price: 13_000_000, currency: 'CRC' }, { ...RESULT, annualRate: null })).toBeNull();
  });

  it('conserva el orden de la búsqueda (del más barato al tope) y quita el precio a consultar', () => {
    const items = [
      { id: 'a', price: 4_500_000 },
      { id: 'b', price: 6_000_000 },
      { id: 'c', price: null as unknown as number },
      { id: 'd', price: 9_000_000 },
      { id: 'e', price: 9_800_000 },
    ];
    expect(affordableListings(items).map((item) => item.id)).toEqual(['a', 'b', 'd', 'e']);
    expect(affordableListings(items, 2).map((item) => item.id)).toEqual(['a', 'b']);
    expect(AFFORDABLE_ROW_SIZE).toBe(12);
  });

  it('solo consulta con una cuota válida o, sin cuota, con sesión para usar el perfil', () => {
    const base = { currency: 'CRC' as const, downPayment: 3_000_000, termMonths: 72 };
    expect(affordabilityRequestReady({ ...base, monthlyPayment: 250_000 }, false)).toBe(true);
    expect(affordabilityRequestReady({ ...base, monthlyPayment: 0 }, false)).toBe(false);
    expect(affordabilityRequestReady({ ...base, monthlyPayment: null }, false)).toBe(false);
    expect(affordabilityRequestReady({ ...base, monthlyPayment: null }, true)).toBe(true);
    expect(affordabilityRequestReady({ ...base, downPayment: -1, monthlyPayment: 250_000 }, false)).toBe(false);
  });

  it('financia por antigüedad si algún producto admite el año con su plazo más corto', () => {
    // 15 años al terminar: con 12 meses, en 2026 un 2012 termina con 15 y un 2011 con 16.
    const offers = [
      { maxVehicleAgeYears: 15, minTermMonths: 12 },
      { maxVehicleAgeYears: 10, minTermMonths: 24 },
    ];
    expect(financeableByAge(offers, 2012, 2026)).toBe(true);
    expect(financeableByAge(offers, 2011, 2026)).toBe(false);
    // 13 meses cuentan como 2 años, como en el backend.
    expect(financeableByAge([{ maxVehicleAgeYears: 15, minTermMonths: 13 }], 2012, 2026)).toBe(false);
    // Un producto sin límite financia cualquier año; sin año o sin ofertas no se bloquea.
    expect(financeableByAge([...offers, { maxVehicleAgeYears: null, minTermMonths: 12 }], 1990, 2026)).toBe(true);
    expect(financeableByAge(offers, null, 2026)).toBe(true);
    expect(financeableByAge([], 1990, 2026)).toBe(true);
  });
});
