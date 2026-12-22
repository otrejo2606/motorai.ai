import { describe, expect, it } from 'vitest';
import { csvCell } from './csv';
import { outboxCsv, type OmniaBrainOutbound } from './omniabrain';

const row: OmniaBrainOutbound = {
  id: '6b1f7a3e-0000-4000-8000-000000000001',
  eventType: 'usage.reported',
  version: 1,
  idempotencyKey: 'usage:FEATURED:p1',
  reference: 'p1',
  status: 'MANUAL',
  adapter: 'manual',
  attempts: 0,
  nextAttemptAt: '2026-12-20T12:00:00Z',
  lastError: null,
  externalRef: null,
  occurredAt: '2026-12-20T12:00:00Z',
  sentAt: null,
  confirmedAt: null,
  payload: '{}',
};

describe('csvCell (auditoría B2)', () => {
  it('antepone un apóstrofo a = + - @, tabulador y CR', () => {
    expect(csvCell('=1+1')).toBe(`"'=1+1"`);
    expect(csvCell('+1')).toBe(`"'+1"`);
    expect(csvCell('-1')).toBe(`"'-1"`);
    expect(csvCell('@x')).toBe(`"'@x"`);
    expect(csvCell('\t=1')).toBe(`"'\t=1"`);
    expect(csvCell('\r=1')).toBe(`"'\r=1"`);
  });

  it('entrecomilla separador, comillas y saltos, y quita otros controles', () => {
    expect(csvCell('a,b')).toBe('"a,b"');
    expect(csvCell('a;b', ';')).toBe('"a;b"');
    expect(csvCell('a\rb')).toBe('"a\rb"');
    expect(csvCell('a\tb')).toBe('"a\tb"');
    expect(csvCell('di "hola"')).toBe('"di ""hola"""');
    expect(csvCell('To\u0000yo\u007fta')).toBe('Toyota');
    expect(csvCell('\u0001=1')).toBe(`"'=1"`);
    expect(csvCell(null)).toBe('');
    expect(csvCell('Toyota')).toBe('Toyota');
  });
});

describe('outboxCsv (auditoría B2)', () => {
  it('neutraliza fórmulas y caracteres de control', () => {
    const csv = outboxCsv([{ ...row, reference: '=HYPERLINK("http://x")', idempotencyKey: '\t@SUM(A1)\u0001' }]);
    expect(csv).toContain(`"'=HYPERLINK(""http://x"")"`);
    expect(csv).toContain(`"'\t@SUM(A1)"`);
    expect(csv).not.toContain('\u0001');
  });
});
