import { describe, expect, it } from 'vitest';
import {
  agreementProblems,
  creditLeadActions,
  defaultAgreementRequest,
  previousPeriod,
  settlementCsvFilename,
} from './financing';
import type { BankAgreementDefaults, CreditApplication, CreditLead } from './types';

const DEFAULTS: BankAgreementDefaults = {
  requestFeeOpening: 30,
  requestFeeTarget: 25,
  requestFeeFloor: 20,
  disbursementPct: 0.85,
  leasingPct: 1,
  minFee: 100,
  maxFee: 500,
  attributionDays: 30,
  priorContactDays: 7,
  exchangeRate: 510,
};

function lead(overrides: Partial<CreditLead> = {}): CreditLead {
  return {
    motCode: 'MOT-AB2CD',
    productKind: 'LOAN',
    qualified: true,
    reasons: [],
    leadStatus: 'PENDING',
    leadNote: null,
    leadDecidedAt: null,
    attributionUntil: '2026-12-31T12:00:00Z',
    priorContactNote: null,
    priorContactEvidence: null,
    priorContactAt: null,
    priorContactDeadline: '2026-12-08T12:00:00Z',
    ...overrides,
  };
}

function application(status: CreditApplication['status'], creditLead: CreditLead | null): CreditApplication {
  return { status, lead: creditLead } as CreditApplication;
}

describe('creditLeadActions', () => {
  const now = new Date('2026-12-05T12:00:00Z');

  it('una solicitud calificada por aceptar admite aceptar, rechazar y contacto previo dentro del plazo', () => {
    expect(creditLeadActions(application('SENT', lead()), now)).toEqual({
      accept: true,
      reject: true,
      priorContact: true,
      formalize: true,
      cancel: true,
    });
  });

  it('pasado el plazo ya no admite contacto previo', () => {
    const actions = creditLeadActions(application('IN_REVIEW', lead()), new Date('2026-12-09T00:00:00Z'));
    expect(actions.priorContact).toBe(false);
    expect(actions.accept).toBe(true);
  });

  it('aceptada: ya no se decide, pero se puede formalizar o cancelar', () => {
    const actions = creditLeadActions(application('PREAPPROVED', lead({ leadStatus: 'ACCEPTED' })), now);
    expect(actions).toMatchObject({ accept: false, reject: false, priorContact: false, formalize: true, cancel: true });
  });

  it('formalizada, cancelada o retirada: nada mas que reportar', () => {
    for (const status of ['FORMALIZED', 'CANCELLED', 'WITHDRAWN', 'DECLINED'] as const) {
      const actions = creditLeadActions(application(status, lead({ leadStatus: 'ACCEPTED' })), now);
      expect(actions.formalize || actions.cancel || actions.accept).toBe(false);
    }
  });

  it('sin datos de prospecto no se acepta ni se rechaza', () => {
    const actions = creditLeadActions(application('SENT', null), now);
    expect(actions.accept).toBe(false);
    expect(actions.priorContact).toBe(false);
  });
});

describe('previousPeriod', () => {
  it('el mes anterior, cruzando el año en enero', () => {
    expect(previousPeriod(new Date(2026, 11, 21))).toBe('2026-11');
    expect(previousPeriod(new Date(2027, 0, 1))).toBe('2026-12');
  });
});

describe('settlementCsvFilename', () => {
  it('sin tildes ni espacios', () => {
    expect(settlementCsvFilename({ bankName: 'Banco Cordillera Demo', period: '2026-11' })).toBe(
      'liquidacion-banco-cordillera-demo-2026-11.csv',
    );
    expect(settlementCsvFilename({ bankName: 'Crédito Ñandú', period: '2026-10' })).toBe(
      'liquidacion-credito-nandu-2026-10.csv',
    );
    expect(settlementCsvFilename({ bankName: null, period: '2026-10' })).toBe('liquidacion-banco-2026-10.csv');
  });
});

describe('convenio de remuneracion', () => {
  it('el convenio nuevo parte de la tarifa objetivo y los valores de referencia', () => {
    const request = defaultAgreementRequest(DEFAULTS, '2026-12-01');
    expect(request).toMatchObject({
      mode: 'PER_REQUEST',
      requestFee: 25,
      disbursementPct: 0.85,
      leasingPct: 1,
      minFee: 100,
      maxFee: 500,
      attributionDays: 30,
      validFrom: '2026-12-01',
      signedAt: null,
    });
    expect(agreementProblems(request, DEFAULTS.requestFeeFloor)).toEqual([]);
  });

  it('la tarifa pactada puede quedar en el piso, pero no debajo', () => {
    const base = defaultAgreementRequest(DEFAULTS, '2026-12-01');
    expect(agreementProblems({ ...base, requestFee: 20 }, 20)).toEqual([]);
    expect(agreementProblems({ ...base, requestFee: 19.99 }, 20)).toEqual(['requestFeeBelowFloor']);
  });

  it('el leasing va de 0,75 % a 1 % y el maximo no baja del minimo', () => {
    const base = defaultAgreementRequest(DEFAULTS, '2026-12-01');
    expect(agreementProblems({ ...base, leasingPct: 0.75 }, 20)).toEqual([]);
    expect(agreementProblems({ ...base, leasingPct: 1.01 }, 20)).toEqual(['leasingPct']);
    expect(agreementProblems({ ...base, minFee: 300, maxFee: 200 }, 20)).toEqual(['bounds']);
    expect(agreementProblems({ ...base, disbursementPct: 0 }, 20)).toEqual(['disbursementPct']);
  });

  it('fechas y dias invalidos', () => {
    const base = defaultAgreementRequest(DEFAULTS, '2026-12-01');
    expect(agreementProblems({ ...base, validUntil: '2026-11-30' }, 20)).toEqual(['validity']);
    expect(agreementProblems({ ...base, validFrom: '' }, 20)).toEqual(['validFrom']);
    expect(agreementProblems({ ...base, attributionDays: 0, priorContactDays: 91 }, 20)).toEqual([
      'attributionDays',
      'priorContactDays',
    ]);
  });
});
