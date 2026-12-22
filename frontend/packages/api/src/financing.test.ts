import { describe, expect, it } from 'vitest';
import {
  CREDIT_TERM_OPTIONS,
  canApplyOption,
  canWithdrawCredit,
  costBarPct,
  offerFlags,
  readComparisonState,
  toCurrency,
  writeComparisonState,
  creditErrorFixPath,
  creditReadiness,
  defaultDownPayment,
  parseAmount,
} from './financing';
import type { ComparisonOffer } from './types';

describe('defaultDownPayment', () => {
  it('20 % del precio, redondeado a 10 000 colones', () => {
    expect(defaultDownPayment(8_490_000, 'CRC')).toBe(1_700_000);
    expect(defaultDownPayment(12_345_678, 'CRC')).toBe(2_470_000);
  });

  it('en dolares redondea a 100', () => {
    expect(defaultDownPayment(18_750, 'USD')).toBe(3_800);
  });

  it('sin precio valido es 0', () => {
    expect(defaultDownPayment(0, 'CRC')).toBe(0);
    expect(defaultDownPayment(null, 'CRC')).toBe(0);
    expect(defaultDownPayment(Number.NaN, 'USD')).toBe(0);
  });
});

describe('parseAmount', () => {
  it('acepta separadores de miles y simbolos de moneda', () => {
    expect(parseAmount('2000000')).toBe(2_000_000);
    expect(parseAmount('2 000 000')).toBe(2_000_000);
    expect(parseAmount('₡2.000.000')).toBe(2_000_000);
    expect(parseAmount('$12,345.50')).toBe(12_345.5);
    expect(parseAmount('1500,5')).toBe(1500.5);
  });

  it('rechaza vacios, negativos y texto', () => {
    expect(parseAmount('')).toBeNull();
    expect(parseAmount('   ')).toBeNull();
    expect(parseAmount('-5')).toBeNull();
    expect(parseAmount('abc')).toBeNull();
  });
});

describe('reglas de la solicitud', () => {
  it('plazos de 12 a 96 meses de 12 en 12', () => {
    expect(CREDIT_TERM_OPTIONS).toEqual([12, 24, 36, 48, 60, 72, 84, 96]);
  });

  it('solo se solicita una opcion sin avisos', () => {
    expect(canApplyOption({ issues: [] })).toBe(true);
    expect(canApplyOption({ issues: ['DOWN_PAYMENT_TOO_LOW'] })).toBe(false);
  });

  it('se retiran solo las solicitudes abiertas', () => {
    expect(canWithdrawCredit('SENT')).toBe(true);
    expect(canWithdrawCredit('IN_REVIEW')).toBe(true);
    expect(canWithdrawCredit('PREAPPROVED')).toBe(true);
    expect(canWithdrawCredit('DECLINED')).toBe(false);
    expect(canWithdrawCredit('WITHDRAWN')).toBe(false);
  });

  it('lista de requisitos: identidad nivel 2, consentimiento y perfil', () => {
    expect(creditReadiness(undefined)).toEqual({ identity: false, consent: false, profile: false, ready: false });
    expect(creditReadiness({ profile: null, identityRank: 2, bankConsent: true })).toEqual({
      identity: true,
      consent: true,
      profile: false,
      ready: false,
    });
    const profile = {
      currency: 'CRC' as const,
      netMonthlyIncome: 900_000,
      otherMonthlyIncome: 0,
      monthlyExpenses: 400_000,
      monthlyDebtPayments: 0,
      employmentType: 'SALARIED' as const,
      employmentMonths: 24,
      totalIncome: 900_000,
      freeMonthly: 500_000,
      updatedAt: '2026-12-01T00:00:00Z',
    };
    expect(creditReadiness({ profile, identityRank: 3, bankConsent: true }).ready).toBe(true);
    expect(creditReadiness({ profile, identityRank: 1, bankConsent: true }).ready).toBe(false);
  });

  it('cada error de requisito lleva a la pagina donde se corrige', () => {
    expect(creditErrorFixPath('CREDIT_CONSENT_REQUIRED')).toBe('/consents');
    expect(creditErrorFixPath('CREDIT_IDENTITY_REQUIRED')).toBe('/identity');
    expect(creditErrorFixPath('HIGH_END_VERIFIED_BUYERS_ONLY')).toBe('/identity');
    expect(creditErrorFixPath('CREDIT_PROFILE_REQUIRED')).toBe('/credit/profile');
    expect(creditErrorFixPath('CREDIT_TERMS_NOT_MET')).toBeNull();
  });
});

describe('comparador de credito', () => {
  const offer = (over: Partial<ComparisonOffer>): ComparisonOffer => ({
    productId: 'p', bankId: 'b', bankName: 'Banco Austral', productName: 'Auto', kind: 'LOAN', currency: 'CRC',
    annualRate: 9.25, rateType: 'FIXED', fixedRateYears: 3, referenceRate: 'TBP', referenceMargin: 4.5,
    referenceValue: 4.03, laterRate: 8.53, minDownPaymentPct: 20, minTermMonths: 12, maxTermMonths: 96,
    minAmount: null, maxAmount: null, maxVehicleAgeYears: null, minEmploymentMonths: null, originationFeePct: 1.5,
    transferIncluded: true, insurance: 'INSURANCE_FREE_CHOICE', prepaymentPenaltyPct: 0, prepaymentPenaltyYears: null,
    purchaseOptionPct: null, notes: null, conditionsUpdatedAt: '2026-12-18T10:00:00Z', validUntil: null,
    price: 18_500_000, downPayment: 3_700_000, loanAmount: 14_800_000, termMonths: 72, monthlyPayment: 268_600,
    laterMonthlyPayment: 262_000, installmentsTotal: 19_339_200, totalInterest: 4_539_200, originationFee: 222_000,
    transferAdded: 0, purchaseOption: 0, totalCost: 19_561_200, qualifies: true, reasons: [], suggestion: null,
    lowestTotalCost: true, years: [], capacity: null, ...over,
  });

  it('lee y escribe el estado de la URL con valores por defecto', () => {
    const state = readComparisonState(new URLSearchParams('precio=18500000&prima=30&plazo=60&moneda=USD&orden=RATE&producto=x'));
    expect(state).toEqual({ price: 18_500_000, downPct: 30, term: 60, currency: 'USD', sort: 'RATE', product: 'x' });
    expect(writeComparisonState(state).toString()).toBe('precio=18500000&prima=30&plazo=60&moneda=USD&orden=RATE&producto=x');
    const defaults = readComparisonState(new URLSearchParams('prima=200&orden=X&plazo=abc'));
    expect(defaults).toMatchObject({ price: null, downPct: 20, term: 72, currency: 'CRC', sort: 'TOTAL_COST' });
    expect(writeComparisonState(defaults).toString()).toBe('');
  });

  it('arma las etiquetas verdes y ambar de cada oferta', () => {
    expect(offerFlags(offer({})).map((flag) => flag.key)).toEqual([
      'transferIncluded',
      'meets',
      'insurance.INSURANCE_FREE_CHOICE',
      'noPenalty',
    ]);
    const leasing = offerFlags(
      offer({ kind: 'LEASING', rateType: 'VARIABLE', transferIncluded: false, transferAdded: 450_000, purchaseOptionPct: 1, insurance: null, prepaymentPenaltyPct: null }),
    );
    expect(leasing).toEqual([
      { key: 'transferAdded', tone: 'warn', values: { amount: 450_000 } },
      { key: 'meets', tone: 'ok' },
      { key: 'variableFromStart', tone: 'warn' },
      { key: 'purchaseOption', tone: 'info', values: { pct: 1 } },
    ]);
    const penalty = offerFlags(offer({ prepaymentPenaltyPct: 3, prepaymentPenaltyYears: 2 }));
    expect(penalty.find((flag) => flag.key === 'penaltyYears')?.values).toEqual({ pct: 3, years: 2 });
  });

  it('explica por que no califica con lo que pide el banco', () => {
    const flags = offerFlags(offer({ qualifies: false, reasons: ['DOWN_PAYMENT_TOO_LOW'], minDownPaymentPct: 30, maxVehicleAgeYears: 8 }));
    expect(flags[0]).toMatchObject({ key: 'reason.DOWN_PAYMENT_TOO_LOW', tone: 'warn', values: { pct: 30, amount: 5_550_000 } });
    expect(flags.some((flag) => flag.key === 'meets')).toBe(false);
    expect(flags.find((flag) => flag.key === 'maxAge')?.values).toEqual({ years: 8 });
  });

  it('mide la barra de costo frente a la oferta mas cara que califica', () => {
    const cheap = offer({ totalCost: 19_561_200 });
    const expensive = offer({ productId: 'q', totalCost: 20_694_600 });
    expect(costBarPct(expensive, [cheap, expensive])).toBe(100);
    expect(costBarPct(cheap, [cheap, expensive])).toBe(94.5);
  });

  it('convierte en las dos direcciones', () => {
    expect(toCurrency(10_100_000, 'CRC', 'USD', 505)).toBe(20_000);
    expect(toCurrency(20_000, 'USD', 'CRC', 505)).toBe(10_100_000);
    expect(toCurrency(5, 'CRC', 'CRC', 505)).toBe(5);
  });
});
