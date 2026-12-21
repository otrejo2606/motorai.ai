import { z } from 'zod';
import { parseAmount, type CreditDecision, type CreditDecisionRequest } from '@motoria/api';

// Condiciones de la preaprobacion del banco. Los limites son los de FinancingViews.DecisionRequest en el backend:
// tasa 0-60 % con hasta 3 decimales, plazo entero de 1 a 120 meses, monto > 0 con hasta 12 enteros y 2 decimales.
export const MAX_OFFERED_RATE = 60;
export const MIN_OFFERED_TERM = 1;
export const MAX_OFFERED_TERM = 120;
export const MAX_OFFERED_AMOUNT = 999_999_999_999.99;
export const MAX_NOTE_LENGTH = 1000;

const RATE = /^[0-9]{1,3}([.,][0-9]{1,3})?$/;
const TERM = /^[0-9]{1,3}$/;

/** Tasa escrita (acepta coma o punto decimal); null si esta vacia o no es valida. */
export function parseRate(text: string): number | null {
  const value = text.trim();
  if (!RATE.test(value)) return null;
  const rate = Number(value.replace(',', '.'));
  return rate >= 0 && rate <= MAX_OFFERED_RATE ? rate : null;
}

/** Plazo escrito en meses; null si esta vacio o no es un entero valido. */
export function parseTerm(text: string): number | null {
  const value = text.trim();
  if (!TERM.test(value)) return null;
  const term = Number(value);
  return term >= MIN_OFFERED_TERM && term <= MAX_OFFERED_TERM ? term : null;
}

/** Monto ofrecido con separadores de miles; null si no es un importe positivo con hasta 2 decimales. */
export function parseOfferedAmount(text: string): number | null {
  const value = text.trim();
  if (value === '' || value.startsWith('-')) return null;
  const amount = parseAmount(value);
  if (amount === null || amount <= 0 || amount > MAX_OFFERED_AMOUNT) return null;
  const cents = amount * 100;
  return Math.abs(cents - Math.round(cents)) < 1e-6 ? amount : null;
}

const optionalField = (parse: (text: string) => number | null, message: string) =>
  z.string().refine((value) => value.trim() === '' || parse(value) !== null, message);

export const decisionSchema = z.object({
  rate: optionalField(parseRate, 'credit.bank.validation.rate'),
  term: optionalField(parseTerm, 'credit.bank.validation.term'),
  amount: optionalField(parseOfferedAmount, 'credit.bank.validation.amount'),
  note: z.string().max(MAX_NOTE_LENGTH, 'validation.tooLong'),
});

export type DecisionValues = z.infer<typeof decisionSchema>;

/** Cuerpo de la decision con los valores ya validados; las condiciones solo viajan al preaprobar. */
export function toDecisionRequest(decision: CreditDecision, values: DecisionValues): CreditDecisionRequest {
  const body: CreditDecisionRequest = { decision };
  const note = values.note.trim();
  if (note !== '') body.note = note;
  if (decision === 'PREAPPROVED') {
    const rate = parseRate(values.rate);
    const term = parseTerm(values.term);
    const amount = parseOfferedAmount(values.amount);
    if (rate !== null) body.offeredRate = rate;
    if (term !== null) body.offeredTermMonths = term;
    if (amount !== null) body.offeredAmount = amount;
  }
  return body;
}

/** Vehicle label for the bank views; the listing title often already ends with the year. */
export function vehicleLabel(title?: string | null, year?: number | string | null): string {
  const base = (title ?? '').trim();
  if (year == null || year === '') return base;
  const y = String(year);
  return new RegExp(`\\b${y}\\b`).test(base) ? base : [base, y].filter(Boolean).join(' ');
}
