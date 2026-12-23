import { afterEach, describe, expect, it, vi } from 'vitest';
import { outboxCsv, type OmniaBrainOutbound } from './omniabrain';
import { configurePaymentDestinations, resetPaymentDestinations } from './paymentDestinations';
import { isDemoDocument, safeDocumentUrl } from './payments';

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
  payload: '{"kind":"FEATURED","note":"a \\"b\\""}',
};

describe('outboxCsv', () => {
  it('exporta una fila por evento con las comillas escapadas', () => {
    const csv = outboxCsv([row]).split('\n');
    expect(csv[0]).toBe('eventId,type,version,idempotencyKey,reference,status,occurredAt,payload');
    expect(csv[1]).toContain('"usage:FEATURED:p1"');
    expect(csv[1]).toContain('"{""kind"":""FEATURED"",""note"":""a \\""b\\""""}"');
  });
});

describe('comprobantes', () => {
  const origin = 'https://motoriacr.com';
  afterEach(() => {
    resetPaymentDestinations();
    vi.restoreAllMocks();
  });

  it('acepta el mismo origen y el emisor configurado (S01); rechaza otros sitios y esquemas', () => {
    vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    // Sin configurar el origen del emisor de comprobantes, un https cualquiera no se enlaza.
    expect(safeDocumentUrl('https://omniabrain.cr/fe/1', origin)).toBeNull();
    configurePaymentDestinations({ document: ['https://omniabrain.cr'] });
    expect(safeDocumentUrl('https://omniabrain.cr/fe/1', origin)).toBe('https://omniabrain.cr/fe/1');
    expect(safeDocumentUrl('https://motoriacr.com/payments/1#comprobante-demo', origin)).toBe(
      '/payments/1#comprobante-demo',
    );
    expect(safeDocumentUrl('javascript:alert(1)', origin)).toBeNull();
    expect(safeDocumentUrl('http://otro.cr/fe', origin)).toBeNull();
  });

  it('reconoce los comprobantes de demostracion', () => {
    expect(isDemoDocument('DEMO-FE-20261220120000-ab12')).toBe(true);
    expect(isDemoDocument('50620122000310123456700100001010000000001100000001')).toBe(false);
    expect(isDemoDocument(null)).toBe(false);
  });
});
