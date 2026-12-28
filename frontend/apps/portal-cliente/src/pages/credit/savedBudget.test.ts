// @vitest-environment jsdom
import { beforeEach, describe, expect, it } from 'vitest';
import { SAVED_BUDGET_KEY, matchesBudget, readSavedBudget, saveBudget } from './savedBudget';

// add-que-carro-me-alcanza: el presupuesto de la pestaña para el chip «Dentro de mi presupuesto».

beforeEach(() => sessionStorage.clear());

describe('Presupuesto guardado', () => {
  it('guarda y lee el último presupuesto de la pestaña', () => {
    expect(readSavedBudget()).toBeNull();
    saveBudget({ currency: 'CRC', maxPrice: 15_000_000, downPayment: 3_000_000, termMonths: 72, monthlyPayment: 250_000 });
    expect(readSavedBudget()).toEqual({ currency: 'CRC', maxPrice: 15_000_000, downPayment: 3_000_000, termMonths: 72, monthlyPayment: 250_000 });
  });

  it('descarta lo que no es un presupuesto válido', () => {
    sessionStorage.setItem(SAVED_BUDGET_KEY, 'no es json');
    expect(readSavedBudget()).toBeNull();
    sessionStorage.setItem(SAVED_BUDGET_KEY, JSON.stringify({ currency: 'EUR', maxPrice: 10, termMonths: 72 }));
    expect(readSavedBudget()).toBeNull();
    sessionStorage.setItem(SAVED_BUDGET_KEY, JSON.stringify({ currency: 'CRC', maxPrice: 0, termMonths: 72 }));
    expect(readSavedBudget()).toBeNull();
  });

  it('la búsqueda coincide solo con la misma moneda, sin mínimo y con el tope calculado', () => {
    const budget = { currency: 'CRC' as const, maxPrice: 15_000_000 };
    expect(matchesBudget({ currency: 'CRC', minPrice: null, maxPrice: 15_000_000 }, budget)).toBe(true);
    expect(matchesBudget({ currency: 'USD', minPrice: null, maxPrice: 15_000_000 }, budget)).toBe(false);
    expect(matchesBudget({ currency: 'CRC', minPrice: 1_000_000, maxPrice: 15_000_000 }, budget)).toBe(false);
    expect(matchesBudget({ currency: 'CRC', minPrice: null, maxPrice: 14_000_000 }, budget)).toBe(false);
    expect(matchesBudget({ currency: 'CRC', minPrice: null, maxPrice: 15_000_000 }, null)).toBe(false);
  });
});
