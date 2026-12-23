// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { useState } from 'react';
import { initI18n } from '@motoria/i18n';
import { normalizeCode, shortHash, stageIndex, type CaseDetail, type CaseSummary } from '@motoria/api';
import { es } from '../../../../../packages/i18n/src/locales/es';
import { cleanDiff, changeCount, deedBlocks, deedSpans, pendingMarkers } from './deedMarkdown';
import { defaultParty, filterCases, mmss, parseAmount, secondsLeft } from './caseLogic';
import { FiscalCheckNotice, OtpBoxes } from './caseParts';

const accept = vi.fn();
const requestCode = vi.fn();
const checkout = vi.fn();
let current: CaseDetail;

vi.mock('@motoria/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@motoria/api')>();
  const mutation = (fn: (...args: unknown[]) => void) => ({ mutate: fn, reset: vi.fn(), isPending: false, error: null });
  return {
    ...actual,
    usePartyCase: () => ({ data: current, isLoading: false, error: null }),
    usePartyDraftDiff: () => ({ data: undefined }),
    usePartyCaseEvents: () => ({ data: [], isLoading: false, error: null }),
    usePartyCaseLinks: () => ({ draftPdf: vi.fn(), document: vi.fn() }),
    usePartyCaseAction: () => ({
      requestCode: mutation(requestCode),
      accept: mutation(accept),
      requestChange: mutation(vi.fn()),
      upload: mutation(vi.fn()),
      checkout: mutation(checkout),
    }),
    useUploadWithProgress: () => ({ mutation: mutation(vi.fn()), progress: null }),
  };
});

const { PartyReviewPage } = await import('./PartyReviewPage');

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  accept.mockReset();
  requestCode.mockReset();
  checkout.mockReset();
  vi.restoreAllMocks();
});

function detail(overrides: Partial<CaseDetail> = {}): CaseDetail {
  const sha = 'a'.repeat(64);
  return {
    id: 't-1',
    caseNumber: 'TR-2026-0142',
    title: 'Mitsubishi Outlander 2016',
    status: 'PARTIES_REVIEW',
    stage: 'ACCEPTANCE',
    viewerRole: 'BUYER',
    createdAt: '2026-12-18T15:00:00Z',
    statusChangedAt: null,
    cancellationReason: null,
    vehicle: { plate: 'DEMO001', brand: 'Mitsubishi', style: 'Outlander GT', model: null, year: '2016', vin: null, color: null, listingPrice: 18500000, listingCurrency: 'CRC' },
    seller: { role: 'SELLER', fullName: 'Vendedor Demo', idType: null, idNumber: '•••••0001', identityVerified: true, consentInForce: true, contact: null },
    buyer: { role: 'BUYER', fullName: 'Ana Comprador', idType: null, idNumber: '•••••0002', identityVerified: true, consentInForce: true, contact: null },
    notary: { applicationId: 'n-1', fullName: 'Lic. Notaria de ejemplo', officeName: 'Notaría de ejemplo', officeProvince: null, professionalPhone: null, professionalEmail: null },
    terms: { agreedPrice: 18500000, fiscalValue: 16900000, costPayer: 'BUYER', feeOverride: null, feeOverrideReason: null, feeReviewStatus: null, feeReviewNote: null },
    checks: [],
    documents: [],
    requiredDocuments: [],
    draft: {
      latestVersion: 3,
      reviewVersion: 3,
      reviewSentAt: '2026-12-21T15:00:00Z',
      body: '# ESCRITURA\n\nPRIMERO: **DIECIOCHO MILLONES** de colones',
      bodyVersion: 3,
      pendingFields: [],
      versions: [{ version: 3, createdAt: '2026-12-21T15:00:00Z', changeNote: 'cambió la forma de pago (cláusula 2)', pdfSha256: sha, pdfSize: 1000, sent: true }],
      editable: true,
    },
    acceptance: {
      version: 3,
      pdfSha256: sha,
      parties: [
        { party: 'SELLER', state: 'ACCEPTED', at: '2026-12-18T16:41:00Z', channel: 'SMS', maskedDestination: '••• ••• 1234', pdfSha256: sha, comment: null },
        { party: 'BUYER', state: 'PENDING', at: null, channel: null, maskedDestination: null, pdfSha256: null, comment: null },
      ],
      code: null,
      channels: ['SMS', 'EMAIL'],
      options: [
        { channel: 'SMS', maskedDestination: '••• ••• 1234' },
        { channel: 'EMAIL', maskedDestination: 'c•••@motoria.demo' },
      ],
    },
    fees: {
      base: 18500000, referenceFees: 327500, notaryFees: 327500, vatPct: 13, vat: 42575, transferTaxPct: 2.5, transferTax: 462500,
      registryAndStamps: 30000, total: 862575, currency: 'CRC', payer: 'BUYER', feeOverrideReason: null, source: 'Arancel CAB',
      shares: [{ party: 'BUYER', amount: 862575, status: 'DUE', feeChargeId: null, retainedAmount: null }], myShare: 862575, paidAt: null, paidVia: null, invoiceNumber: null,
    },
    signing: { mode: 'IN_PERSON', scheduledAt: null, place: null, deedNumber: null, protocolRef: null, signedOn: null, digitalAvailable: false },
    registry: { presentationNumber: null, presentedOn: null, defects: null, defectNotedOn: null, registeredOn: null },
    changeRequests: [],
    eventCount: 23,
    actions: ['ACCEPT', 'REQUEST_CHANGE'],
    ...overrides,
  };
}

function showReview() {
  render(
    <MemoryRouter initialEntries={['/transfers/t-1/review']}>
      <Routes>
        <Route path="/transfers/:transferId/review" element={<PartyReviewPage />} />
      </Routes>
    </MemoryRouter>,
  );
}

describe('borrador en Markdown restringido', () => {
  it('separa bloques y marcas sin interpretar HTML', () => {
    const blocks = deedBlocks('# TITULO\n\n\nPRIMERO: <b>x</b> **negrita**\n- punto');
    expect(blocks.map((block) => block.kind)).toEqual(['HEADING', 'SPACE', 'PARAGRAPH', 'ITEM']);
    expect(deedSpans(blocks[2].text)).toEqual([
      { text: 'PRIMERO: <b>x</b> ', bold: false, italic: false },
      { text: 'negrita', bold: true, italic: false },
    ]);
    expect(pendingMarkers('Cédula [vendedor.cedula pendiente] y [vehiculo.vin pendiente]')).toEqual(['vendedor.cedula', 'vehiculo.vin']);
  });

  it('limpia las marcas en la diferencia y cuenta los cambios', () => {
    const parts = cleanDiff([
      { op: 'SAME', text: '# ESCRITURA\n**PRIMERO**: ' },
      { op: 'REMOVED', text: 'efectivo' },
      { op: 'ADDED', text: 'depósito en garantía' },
      { op: 'ADDED', text: ' ' },
    ]);
    expect(parts[0].text).toBe('ESCRITURA\nPRIMERO: ');
    expect(changeCount(parts)).toBe(2);
  });
});

describe('reglas del expediente', () => {
  it('agenda ordenada por fecha y honorarios desde el pago', () => {
    const base = { acceptedCount: 0, reviewVersion: null, openChangeRequests: 0, documentsToReview: 0, sellerName: null, buyerName: null, notaryName: null, statusChangedAt: null, createdAt: '2026-12-01T00:00:00Z', title: null, plate: null, caseNumber: null, status: 'SCHEDULED' } as const;
    const items: CaseSummary[] = [
      { ...base, id: 'b', stage: 'SIGNATURE', scheduledAt: '2026-12-30T15:00:00Z' },
      { ...base, id: 'a', stage: 'SIGNATURE', scheduledAt: '2026-12-29T15:00:00Z' },
      { ...base, id: 'c', stage: 'DRAFT', scheduledAt: null },
    ];
    expect(filterCases(items, 'agenda').map((item) => item.id)).toEqual(['a', 'b']);
    expect(filterCases(items, 'fees').map((item) => item.id)).toEqual(['b', 'a']);
    expect(filterCases(items, 'all')).toHaveLength(3);
  });

  it('montos, tiempos, huellas y codigos', () => {
    expect(parseAmount('18 500 000')).toBe(18500000);
    expect(parseAmount('₡18.500.000')).toBe(18500000);
    expect(parseAmount('')).toBeNull();
    expect(parseAmount('abc')).toBeNull();
    expect(secondsLeft('2026-12-22T15:10:00Z', Date.parse('2026-12-22T15:00:00Z'))).toBe(600);
    expect(secondsLeft('2026-12-22T15:00:00Z', Date.parse('2026-12-22T15:10:00Z'))).toBe(0);
    expect(mmss(65)).toBe('1:05');
    expect(shortHash('0123456789abcdef0123')).toBe('01234567…0123');
    expect(normalizeCode('482 913x7')).toBe('482913');
    expect(stageIndex('ACCEPTANCE')).toBe(3);
    expect(defaultParty('BUYER_ID')).toBe('BUYER');
    expect(defaultParty('FINES_PAYMENT_PROOF')).toBe('SELLER');
    expect(defaultParty('REGISTRY_CERTIFICATE')).toBe('NOTARY');
  });
});

describe('casillas del codigo', () => {
  function Harness() {
    const [value, setValue] = useState('');
    return (
      <>
        <OtpBoxes value={value} onChange={setValue} label="Dígito" />
        <output>{value}</output>
      </>
    );
  }

  it('acepta pegar el codigo completo y escribir digito a digito', () => {
    render(<Harness />);
    const boxes = screen.getAllByRole('textbox');
    expect(boxes).toHaveLength(6);
    fireEvent.paste(boxes[0], { clipboardData: { getData: () => '48 29 13' } });
    expect(screen.getByRole('status').textContent).toBe('482913');
    fireEvent.change(boxes[5], { target: { value: '' } });
    expect(screen.getByRole('status').textContent).toBe('48291');
    fireEvent.change(boxes[5], { target: { value: 'x' } });
    expect(screen.getByRole('status').textContent).toBe('48291');
  });
});

describe('revision del borrador por la parte', () => {
  it('muestra resumen, cambios de la version y la advertencia legal; pide el codigo', () => {
    current = detail();
    showReview();
    expect(screen.getByRole('heading', { level: 1, name: es.notaryCase.review.title })).toBeTruthy();
    expect(screen.getAllByText(/Aceptar el borrador no es firmar la escritura/).length).toBeGreaterThan(0);
    expect(screen.getByText(/cambió la forma de pago/)).toBeTruthy();
    expect(screen.getByRole('button', { name: es.notaryCase.review.askChange })).toBeTruthy();
    fireEvent.click(screen.getByRole('radio', { name: /correo/ }));
    fireEvent.click(screen.getByRole('button', { name: es.notaryCase.review.sendCode }));
    expect(requestCode).toHaveBeenCalledWith({ channel: 'EMAIL', version: 3, pdfSha256: 'a'.repeat(64) });
  });

  it('con un codigo vigente solo acepta seis digitos', () => {
    current = detail({
      acceptance: {
        ...detail().acceptance,
        code: { channel: 'SMS', maskedDestination: '••• ••• 1234', expiresAt: new Date(Date.now() + 600000).toISOString(), remainingAttempts: 5, remainingSends: 3 },
      },
    });
    showReview();
    expect(screen.getByText(/ingrese el código enviado al ••• ••• 1234/)).toBeTruthy();
    const button = screen.getByRole('button', { name: es.notaryCase.review.accept }) as HTMLButtonElement;
    expect(button.disabled).toBe(true);
    fireEvent.paste(screen.getAllByRole('textbox')[0], { clipboardData: { getData: () => '482913' } });
    expect(button.disabled).toBe(false);
    fireEvent.click(button);
    expect(accept).toHaveBeenCalledWith({ code: '482913', version: 3, pdfSha256: 'a'.repeat(64) }, expect.anything());
  });

  it('una parte que ya acepto ve su constancia y no el codigo', () => {
    const base = detail();
    current = detail({
      viewerRole: 'SELLER',
      actions: [],
    });
    showReview();
    expect(screen.getByText(es.notaryCase.review.acceptedTitle.replace('{{version}}', '3'))).toBeTruthy();
    expect(screen.queryByRole('button', { name: es.notaryCase.review.accept })).toBeNull();
    expect(base.acceptance.parties[0].state).toBe('ACCEPTED');
  });

  it('avisa al notario si el precio pactado queda muy por debajo del valor fiscal', () => {
    const { rerender } = render(
      <FiscalCheckNotice
        check={{ status: 'BELOW_EXPECTED', ratio: 0.8, expectedMedianRatio: 1.25, expectedP25Ratio: 1.05, samples: 7, scope: 'BRAND_MODEL' }}
      />,
    );
    expect(screen.getByRole('status').textContent).toContain('80 % del valor fiscal');
    expect(screen.getByRole('status').textContent).toContain('mediana 125 % en 7 casos');
    rerender(<FiscalCheckNotice check={{ status: 'OK', ratio: 1.1, expectedMedianRatio: null, expectedP25Ratio: null, samples: null, scope: null }} />);
    expect(screen.queryByRole('status')).toBeNull();
  });
});

// ---------- Expediente de un trámite externo visto por la parte (add-tramite-notarial-externo) ----------

describe('expediente externo visto por una parte', () => {
  it('avisa que el vehículo no tiene sello ni certificación de Motoria', () => {
    current = detail({ origin: 'EXTERNAL' });
    showReview();
    expect(screen.getByRole('note').textContent).toContain('Vehículo sin sello ni certificación de Motoria.');
  });

  it('no muestra ese aviso en un expediente de una venta en Motoria', () => {
    current = detail();
    showReview();
    expect(screen.queryByText('Vehículo sin sello ni certificación de Motoria.')).toBeNull();
  });

  it('muestra el precio declarado en su moneda mientras no haya precio pactado', () => {
    current = detail({
      origin: 'EXTERNAL',
      terms: { agreedPrice: null, fiscalValue: null, costPayer: 'BUYER', feeOverride: null, feeOverrideReason: null, feeReviewStatus: null, feeReviewNote: null },
      vehicle: { plate: 'DEMO472', brand: 'Toyota', style: null, model: 'Hilux', year: '2020', vin: null, color: null, listingPrice: 25000, listingCurrency: 'USD' },
    });
    showReview();
    expect(screen.getByText(/(USD|\$)\s*25\D?000/)).toBeTruthy();
    expect(screen.queryByText(/₡\s*25\D?000$/)).toBeNull();
  });
});

describe('pago de honorarios por la parte (S01)', () => {
  /** El backend responde con esta página de cobro al pedir el pago. */
  function payWith(checkoutUrl: string) {
    checkout.mockImplementation((_variables: unknown, options: { onSuccess: (result: { checkoutUrl: string }) => void }) =>
      options.onSuccess({ checkoutUrl }),
    );
    current = detail({ stage: 'FEES', actions: ['PAY_FEES'] });
    showReview();
    fireEvent.click(screen.getByRole('button', { name: /^Pagar/ }));
  }

  it('no navega a una página de cobro de un sitio que no está en la lista de procesadores', () => {
    const assign = vi.fn();
    vi.spyOn(window, 'location', 'get').mockReturnValue({ ...window.location, origin: 'http://localhost:3000', assign } as Location);
    vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    payWith('https://cobros.evil.example/pagar?cargo=1');
    expect(assign).not.toHaveBeenCalled();
    expect(screen.getByText(es.hostedPayment.formError)).toBeTruthy();
  });

  it('lleva a la página de cobro del propio portal como ruta interna', () => {
    const assign = vi.fn();
    vi.spyOn(window, 'location', 'get').mockReturnValue({ ...window.location, origin: 'http://localhost:3000', assign } as Location);
    payWith('http://localhost:3000/payments/c-1');
    expect(assign).toHaveBeenCalledWith('/payments/c-1');
  });
});
