import { toCurrency, type ComparisonOffer, type LoanCurrency } from '@motoria/api';

/**
 * Lo que «¿Qué carro me alcanza?» toma del comparador de /financiamiento para no volver a pedirlo
 * (add-que-carro-me-alcanza): moneda, prima en monto, plazo y la cuota de la mejor oferta.
 */
export interface ComparatorBudget {
  currency: LoanCurrency;
  /** Prima en monto: precio escrito × prima % del comparador; 0 si todavía no hay precio. */
  downPayment: number;
  termMonths: number;
  /** Cuota más baja entre las ofertas que califican, en la moneda del comparador; null sin ofertas que califiquen. */
  suggestedPayment: number | null;
}

/**
 * Arma el presupuesto del comparador con su estado (precio, prima %, plazo, moneda) y sus ofertas. Cada oferta trae
 * sus montos en la moneda de su producto: la cuota se convierte a la moneda del comparador con su tipo de cambio antes
 * de elegir la más baja. Sin precio no hay cuota sugerida.
 */
export function comparatorBudget(
  state: { currency: LoanCurrency; price: number | null; downPct: number; termMonths: number },
  offers: readonly Pick<ComparisonOffer, 'qualifies' | 'monthlyPayment' | 'currency'>[],
  colonesPerDollar: number,
): ComparatorBudget {
  const hasPrice = state.price !== null && state.price > 0;
  const downPayment = hasPrice && state.price !== null ? Math.round((state.price * state.downPct) / 100) : 0;
  const payments = hasPrice
    ? offers
        .filter((offer) => offer.qualifies && Number.isFinite(offer.monthlyPayment) && offer.monthlyPayment > 0)
        .map((offer) => toCurrency(offer.monthlyPayment, offer.currency, state.currency, colonesPerDollar))
    : [];
  return {
    currency: state.currency,
    downPayment,
    termMonths: state.termMonths,
    suggestedPayment: payments.length > 0 ? Math.min(...payments) : null,
  };
}
