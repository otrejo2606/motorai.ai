// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { es } from '../../../../../packages/i18n/src/locales/es';
import { InsuranceContactButton } from './InsuranceContactDialog';

const auth = { isAuthenticated: true, isLoading: false, signinRedirect: vi.fn() };
vi.mock('react-oidc-context', () => ({ useAuth: () => auth }));

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

const LISTING = '11111111-1111-4111-8111-000000000001';

function settings(quoteOn: boolean) {
  return {
    partnersLive: false,
    consentVersion: '2026-12',
    includedWarranty: { available: false },
    warranty: { plans: [] },
    insuranceBroker: { available: true, name: 'Corredora Demo (ficticia)', license: 'SC-DEMO-00' },
    insuranceQuote: {
      available: quoteOn,
      adapter: quoteOn ? 'simulator' : 'off',
      consentVersion: '2026-12-COT',
      platformName: 'Broker Nexus',
      advisorName: 'Corredora Demo (ficticia)',
      advisorLicense: 'SC-DEMO-00',
    },
  };
}

const OPTION = {
  id: 'o-1',
  insurer: 'Aseguradora Demo A (ficticia)',
  product: 'Auto Integral Demo',
  annualPremium: 409900,
  monthlyPremium: 35900,
  currency: 'CRC',
  coverages: ['CIVIL_LIABILITY', 'OWN_DAMAGE'],
  deductible: '15 % de la pérdida, mínimo ₡250 000',
  conditions: 'Reparación en la red de talleres.',
  validUntil: '2099-01-05T15:00:00Z',
  valid: true,
  chosen: false,
};

function quote(status: string, chosen = false) {
  return {
    id: 'q-1',
    code: 'MOT-C-ABCDE',
    status,
    origin: 'LISTING',
    listingId: LISTING,
    vehicle: { plate: 'BKL482', brand: 'Toyota', model: 'Corolla', year: 2019, type: 'CAR', use: 'PRIVATE', insuredValue: 10000000, currency: 'CRC' },
    holder: { name: 'Ana Mora', idType: 'CEDULA', idMasked: '*****0567', province: 'CARTAGO', phone: '88887777', email: 'ana@demo.cr' },
    coverages: ['CIVIL_LIABILITY', 'OWN_DAMAGE'],
    deductible: 'MEDIUM',
    requestedAt: '2026-12-21T15:00:00Z',
    quotedAt: '2026-12-21T15:00:00Z',
    validUntil: '2099-01-05T15:00:00Z',
    options: [{ ...OPTION, chosen, valid: !chosen }, { ...OPTION, id: 'o-2', insurer: 'Aseguradora Demo B (ficticia)', annualPremium: 348200 }],
    chosenOptionId: chosen ? 'o-1' : null,
    chosenAt: chosen ? '2026-12-21T15:05:00Z' : null,
    failureReason: null,
    formalization: chosen ? { requestId: 'r-1', requestCode: 'MOT-QRSTU', status: 'REQUESTED', policyInForce: false } : null,
    advisorName: 'Corredora Demo (ficticia)',
    advisorLicense: 'SC-DEMO-00',
    platformName: 'Broker Nexus',
  };
}

function stub(quoteOn: boolean) {
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (url.includes('/coverage/public/settings')) return Promise.resolve(jsonResponse(200, settings(quoteOn)));
    if (url.includes('/insurance-quotes/prefill')) {
      return Promise.resolve(
        jsonResponse(200, {
          origin: 'LISTING',
          vehicle: { plate: 'BKL482', brand: 'Toyota', model: 'Corolla', year: 2019, type: 'CAR', use: null, insuredValue: 10000000, currency: 'CRC' },
          holder: { name: 'Ana Mora', idType: null, idMasked: null, province: null, phone: '88887777', email: 'ana@demo.cr' },
          vehicleKey: 'P:BKL482',
        }),
      );
    }
    if (url.includes('/choose')) return Promise.resolve(jsonResponse(200, quote('CHOSEN', true)));
    if (url.includes('/me/coverage/insurance-quotes/q-1')) return Promise.resolve(jsonResponse(200, quote('QUOTED')));
    if (url.includes('/me/coverage/insurance-quotes') && init?.method === 'POST') return Promise.resolve(jsonResponse(201, quote('QUOTED')));
    return Promise.resolve(jsonResponse(404, { code: 'NOT_FOUND', message: 'x' }));
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken="token">
      <QueryClientProvider client={client}>
        <MemoryRouter future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
          <InsuranceContactButton origin="LISTING" target={{ listingId: LISTING }} />
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

describe('Cotizar seguro en línea (D14)', () => {
  it('cotiza en pasos cortos con datos prellenados, consentimiento con versión, y elige una opción', async () => {
    const fetchMock = stub(true);
    show();

    fireEvent.click(await screen.findByRole('button', { name: es.coverage.quote.cta }));
    expect(screen.getAllByRole('button', { name: es.coverage.quote.contactInstead }).length).toBe(2);
    await waitFor(() => expect((screen.getByLabelText(/Placa/) as HTMLInputElement).value).toBe('BKL482'));
    expect((screen.getByLabelText(/Valor asegurado/) as HTMLInputElement).value).toBe('10000000');
    fireEvent.click(screen.getByRole('button', { name: es.coverage.quote.next }));

    await screen.findByLabelText(/Número de identificación/);
    expect((screen.getByLabelText(/Nombre completo/) as HTMLInputElement).value).toBe('Ana Mora');
    fireEvent.click(screen.getByRole('button', { name: es.coverage.quote.next }));
    expect(screen.getByText(es.coverage.quote.errors.cedula)).toBeTruthy();
    fireEvent.change(screen.getByLabelText(/Número de identificación/), { target: { value: '1-0234-0567' } });
    fireEvent.change(screen.getByLabelText(/Fecha de nacimiento/), { target: { value: '1990-05-04' } });
    fireEvent.change(screen.getByLabelText(/Provincia/), { target: { value: 'CARTAGO' } });
    fireEvent.click(screen.getByRole('button', { name: es.coverage.quote.next }));

    await screen.findByText(es.coverage.quote.coverages.intro);
    fireEvent.click(screen.getByRole('button', { name: es.coverage.quote.submit }));
    expect(screen.getByText(es.coverage.quote.consentRequired)).toBeTruthy();
    fireEvent.click(screen.getByLabelText(/Autorizo a Motoria a enviar los datos de esta cotización/));
    fireEvent.click(screen.getByRole('button', { name: es.coverage.quote.submit }));

    await screen.findByText('Aseguradora Demo B (ficticia)');
    const post = fetchMock.mock.calls.find(([url, init]) => String(url).endsWith('/me/coverage/insurance-quotes') && init?.method === 'POST');
    const body = JSON.parse(String(post?.[1]?.body));
    expect(body.consentAccepted).toBe(true);
    expect(body.consentVersion).toBe('2026-12-COT');
    expect(body.holder.idNumber).toBe('102340567');
    expect(body.listingId).toBe(LISTING);
    expect(body.coverages).toEqual(['CIVIL_LIABILITY', 'OWN_DAMAGE', 'THEFT', 'ROADSIDE']);
    expect(screen.getByText(/Una cotización no es una póliza/)).toBeTruthy();

    fireEvent.click(screen.getAllByRole('button', { name: es.coverage.quote.choose })[0]);
    await waitFor(() =>
      expect(fetchMock.mock.calls.some(([url, init]) => String(url).includes('/q-1/options/o-1/choose') && init?.method === 'POST')).toBe(true),
    );
  });

  it('con el cotizador apagado solo queda el contacto con la corredora', async () => {
    stub(false);
    show();
    expect(await screen.findByRole('button', { name: 'Solicitar contacto de Corredora Demo (ficticia)' })).toBeTruthy();
    expect(screen.queryByRole('button', { name: es.coverage.quote.cta })).toBeNull();
  });
});
