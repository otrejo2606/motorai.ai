import type { LoanCurrency } from '@motoria/api';

// «¿Qué carro me alcanza?» (add-que-carro-me-alcanza): el último presupuesto calculado queda en sessionStorage (solo
// esta pestaña, se borra al cerrarla) para que la búsqueda ofrezca el chip «Dentro de mi presupuesto» y el formulario
// se recupere al volver a /financiamiento. No se guarda nada del perfil financiero, solo lo que la persona escribió y
// el precio máximo.

export const SAVED_BUDGET_KEY = 'motoria.budget';

export interface SavedBudget {
  currency: LoanCurrency;
  /** Precio máximo calculado (entero), el tope de la búsqueda. */
  maxPrice: number;
  downPayment: number;
  termMonths: number;
  /** Cuota escrita; null si salió de la capacidad del perfil. */
  monthlyPayment: number | null;
}

function storage(): Storage | null {
  try {
    return typeof window === 'undefined' ? null : window.sessionStorage;
  } catch {
    return null;
  }
}

function positive(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value) && value > 0;
}

export function readSavedBudget(): SavedBudget | null {
  try {
    const raw = storage()?.getItem(SAVED_BUDGET_KEY);
    if (!raw) return null;
    const value = JSON.parse(raw) as Partial<SavedBudget>;
    if (value.currency !== 'CRC' && value.currency !== 'USD') return null;
    if (!positive(value.maxPrice) || !positive(value.termMonths)) return null;
    const downPayment = typeof value.downPayment === 'number' && value.downPayment >= 0 ? value.downPayment : 0;
    return {
      currency: value.currency,
      maxPrice: Math.floor(value.maxPrice),
      downPayment,
      termMonths: Math.round(value.termMonths),
      monthlyPayment: positive(value.monthlyPayment) ? value.monthlyPayment : null,
    };
  } catch {
    return null;
  }
}

export function saveBudget(budget: SavedBudget): void {
  try {
    storage()?.setItem(SAVED_BUDGET_KEY, JSON.stringify(budget));
  } catch {
    // Sin sessionStorage solo se pierde el chip de la búsqueda.
  }
}

/** La búsqueda está acotada exactamente al presupuesto: misma moneda, sin precio mínimo y el tope calculado. */
export function matchesBudget(
  state: { currency: string; minPrice: number | null; maxPrice: number | null },
  budget: Pick<SavedBudget, 'currency' | 'maxPrice'> | null,
): boolean {
  return budget !== null && state.currency === budget.currency && state.minPrice === null && state.maxPrice === budget.maxPrice;
}
