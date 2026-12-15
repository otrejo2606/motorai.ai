import { describe, expect, it } from 'vitest';
import {
  CREDIT_TERM_OPTIONS,
  canApplyOption,
  canWithdrawCredit,
  compareCreditOptions,
  toCurrency,
  creditErrorFixPath,
  creditReadiness,
  defaultDownPayment,
  parseAmount,
} from './financing';
import type { CreditSimulationOption } from './types';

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
    expect(creditErrorFixPath('CREDIT_PROFILE_REQUIRED')).toBe('/credit/profile');
    expect(creditErrorFixPath('CREDIT_TERMS_NOT_MET')).toBeNull();
  });
});

describe('compareCreditOptions', () => {
  const option = (over: Partial<CreditSimulationOption>): CreditSimulationOption => ({
    productId: 'p', bankId: 'b', bankName: 'Banco', productName: 'Prendario', currency: 'CRC', annualRate: 10,
    rateType: 'FIXED', price: 10_000_000, downPayment: 2_000_000, minDownPayment: 2_000_000, loanAmount: 8_000_000,
    termMonths: 60, minTermMonths: 12, maxTermMonths: 96, monthlyPayment: 170_000, originationFee: 0,
    totalInterest: 2_200_000, totalPaid: 10_200_000, issues: [], capacity: null, ...over,
  });

  it('ordena por cuota, deja al final las que no cumplen y marca la menor cuota y el menor costo', () => {
    const rows = compareCreditOptions(
      [
        option({ productId: 'a', monthlyPayment: 180_000, totalInterest: 2_000_000, originationFee: 160_000 }),
        option({ productId: 'b', monthlyPayment: 170_000, totalInterest: 2_200_000, originationFee: 0 }),
        option({ productId: 'c', monthlyPayment: 100_000, issues: ['VEHICLE_TOO_OLD'] }),
      ],
      'CRC',
      505,
    );
    expect(rows.map((row) => row.option.productId)).toEqual(['b', 'a', 'c']);
    expect(rows[0].lowestPayment).toBe(true);
    expect(rows[1].lowestCost).toBe(true);
    expect(rows[1].creditCost).toBe(2_160_000);
    expect(rows[2].lowestPayment).toBe(false);
  });

  it('lleva a la moneda del anuncio las opciones en dolares', () => {
    const rows = compareCreditOptions([option({ currency: 'USD', monthlyPayment: 400, totalInterest: 4_000, originationFee: 0 })], 'CRC', 505, 'creditCost');
    expect(rows[0].converted).toBe(true);
    expect(rows[0].monthlyPayment).toBe(202_000);
    expect(rows[0].creditCost).toBe(2_020_000);
    expect(rows[0].lowestPayment).toBe(false);
  });

  it('convierte en las dos direcciones', () => {
    expect(toCurrency(10_100_000, 'CRC', 'USD', 505)).toBe(20_000);
    expect(toCurrency(20_000, 'USD', 'CRC', 505)).toBe(10_100_000);
    expect(toCurrency(5, 'CRC', 'CRC', 505)).toBe(5);
  });
});
