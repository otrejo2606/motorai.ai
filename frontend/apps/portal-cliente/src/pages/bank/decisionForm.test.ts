import { describe, expect, it } from 'vitest';
import { decisionSchema, parseOfferedAmount, parseRate, parseTerm, toDecisionRequest, vehicleLabel } from './decisionForm';

const EMPTY = { rate: '', term: '', amount: '', note: '' };

describe('decisionForm', () => {
  it('interpreta tasa, plazo y monto dentro de los limites del backend', () => {
    expect(parseRate('9,75')).toBe(9.75);
    expect(parseRate('60')).toBe(60);
    expect(parseRate('60.001')).toBeNull();
    expect(parseRate('-1')).toBeNull();
    expect(parseRate('9.7512')).toBeNull();
    expect(parseTerm('60')).toBe(60);
    expect(parseTerm('0')).toBeNull();
    expect(parseTerm('121')).toBeNull();
    expect(parseTerm('12.5')).toBeNull();
    expect(parseOfferedAmount('6500000')).toBe(6_500_000);
    expect(parseOfferedAmount('6.500.000')).toBe(6_500_000);
    expect(parseOfferedAmount('100.50')).toBe(100.5);
    expect(parseOfferedAmount('-100')).toBeNull();
    expect(parseOfferedAmount('0')).toBeNull();
    expect(parseOfferedAmount('abc')).toBeNull();
  });

  it('rechaza valores invalidos en lugar de descartarlos', () => {
    const result = decisionSchema.safeParse({ rate: '75', term: '12,5', amount: '-5', note: '' });
    expect(result.success).toBe(false);
    if (!result.success) {
      expect(result.error.issues.map((issue) => issue.path[0]).sort()).toEqual(['amount', 'rate', 'term']);
    }
    expect(decisionSchema.safeParse(EMPTY).success).toBe(true);
  });

  it('solo envia las condiciones al preaprobar', () => {
    const values = { rate: '9,5', term: '72', amount: '6500000', note: '  Aprobado  ' };
    expect(toDecisionRequest('PREAPPROVED', values)).toEqual({
      decision: 'PREAPPROVED',
      note: 'Aprobado',
      offeredRate: 9.5,
      offeredTermMonths: 72,
      offeredAmount: 6_500_000,
    });
    expect(toDecisionRequest('DECLINED', values)).toEqual({ decision: 'DECLINED', note: 'Aprobado' });
    expect(toDecisionRequest('PREAPPROVED', EMPTY)).toEqual({ decision: 'PREAPPROVED' });
  });
});

describe('vehicleLabel', () => {
  it('does not repeat the year already in the title', () => {
    expect(vehicleLabel('Mitsubishi Montero Sport 2014', 2014)).toBe('Mitsubishi Montero Sport 2014');
    expect(vehicleLabel('Toyota Corolla', 2019)).toBe('Toyota Corolla 2019');
    expect(vehicleLabel('Toyota Corolla', null)).toBe('Toyota Corolla');
  });
});
