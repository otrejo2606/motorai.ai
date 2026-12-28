// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { CreditSimulatorPage } from './CreditSimulatorPage';

const auth = { isAuthenticated: false, isLoading: false, signinRedirect: vi.fn() };
vi.mock('react-oidc-context', () => ({ useAuth: () => auth }));

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  auth.isAuthenticated = false;
});

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

const LISTING = {
  id: 'l-1',
  title: 'Mitsubishi Outlander 2016',
  price: 18_500_000,
  currency: 'CRC',
  status: 'PUBLISHED',
  brand: 'Mitsubishi',
  model: 'Outlander',
  modelYear: 2016,
  mileage: 78_000,
  province: 'HEREDIA',
  photos: [],
};

const OFFER = {
  productId: 'p-1',
  bankId: 'b-1',
  bankName: 'Banco Austral',
  productName: 'Crédito Auto Usado',
  kind: 'LOAN',
  currency: 'CRC',
  annualRate: 9.25,
  rateType: 'FIXED',
  fixedRateYears: 3,
  referenceRate: 'TBP',
  referenceMargin: 4.5,
  referenceValue: 4.03,
  laterRate: 8.53,
  minDownPaymentPct: 20,
  minTermMonths: 12,
  maxTermMonths: 96,
  minAmount: null,
  maxAmount: null,
  maxVehicleAgeYears: 20,
  minEmploymentMonths: null,
  originationFeePct: 1.5,
  transferIncluded: true,
  insurance: 'INSURANCE_FREE_CHOICE',
  prepaymentPenaltyPct: 0,
  prepaymentPenaltyYears: null,
  purchaseOptionPct: null,
  notes: null,
  conditionsUpdatedAt: '2026-12-18T15:00:00Z',
  validUntil: null,
  price: 18_500_000,
  downPayment: 3_700_000,
  loanAmount: 14_800_000,
  termMonths: 72,
  monthlyPayment: 268_600,
  laterMonthlyPayment: 262_000,
  installmentsTotal: 19_339_200,
  totalInterest: 4_539_200,
  originationFee: 222_000,
  transferAdded: 0,
  purchaseOption: 0,
  totalCost: 19_561_200,
  qualifies: true,
  reasons: [],
  suggestion: null,
  lowestTotalCost: true,
  years: [
    { year: 1, annualRate: 9.25, monthlyPayment: 268_600, paid: 3_223_200, interest: 1_300_000, principal: 1_923_200, balance: 12_876_800, estimated: false },
  ],
  capacity: null,
};

const NORTE = {
  ...OFFER,
  productId: 'p-4',
  bankId: 'b-4',
  bankName: 'Banco Norte',
  productName: 'Auto Express',
  minDownPaymentPct: 30,
  qualifies: false,
  lowestTotalCost: false,
  reasons: ['DOWN_PAYMENT_TOO_LOW'],
  suggestion: { downPaymentPct: 30, downPayment: 5_550_000, termMonths: 72, currency: 'CRC', monthlyPayment: 238_900 },
};

function comparison(offers: unknown[], over: Record<string, unknown> = {}) {
  return {
    listingId: 'l-1',
    vehicleTitle: 'Mitsubishi Outlander 2016',
    vehicleYear: 2016,
    listingCurrency: 'CRC',
    listingDownPayment: 3_700_000,
    currency: 'CRC',
    price: 18_500_000,
    downPayment: 3_700_000,
    downPaymentPct: 20,
    loanAmount: 14_800_000,
    termMonths: 72,
    sort: 'TOTAL_COST',
    exchangeRate: 505,
    transfer: null,
    qualifyingCount: 2,
    offerCount: 3,
    transferIncludedCount: 2,
    lowestMonthlyPayment: 268_600,
    savings: 1_133_400,
    conditionsUpdatedAt: '2026-12-18T15:00:00Z',
    signedIn: false,
    hasProfile: false,
    offers,
    ...over,
  };
}

function LocationProbe() {
  const location = useLocation();
  return <output data-testid="search">{location.search}</output>;
}

function show(path = '/listings/l-1/financing') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken={undefined}>
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={[path]}>
          <Routes>
            <Route path="/listings/:id/financing" element={<><CreditSimulatorPage /><LocationProbe /></>} />
            <Route path="/financiamiento" element={<><CreditSimulatorPage /><LocationProbe /></>} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

function stub(body: unknown) {
  const fetchMock = vi.fn((_url: string, init?: RequestInit) =>
    Promise.resolve(init?.method === 'POST' ? jsonResponse(200, body) : jsonResponse(200, LISTING)),
  );
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function posts(fetchMock: ReturnType<typeof stub>) {
  return fetchMock.mock.calls
    .filter(([, init]) => init?.method === 'POST')
    .map(([url, init]) => ({ url: String(url), body: JSON.parse(String(init?.body)) }));
}

describe('Comparador de crédito', () => {
  it('compara con el carro del anuncio, 20 % de prima y 72 meses, y muestra ahorro, etiquetas y aviso', async () => {
    const second = { ...OFFER, productId: 'p-3', bankId: 'b-3', bankName: 'Banco Cordillera', lowestTotalCost: false, transferIncluded: false, transferAdded: 450_000, insurance: 'BANK_INSURER', prepaymentPenaltyPct: 3, totalCost: 20_694_600 };
    const fetchMock = stub(comparison([OFFER, second, NORTE]));
    show();

    await screen.findByRole('heading', { name: 'Banco Austral' });
    expect(posts(fetchMock)[0]).toEqual({
      url: expect.stringContaining('/financing/comparisons'),
      body: { listingId: 'l-1', currency: 'CRC', downPaymentPct: 20, termMonths: 72, sort: 'TOTAL_COST' },
    });
    expect(screen.getByRole('link', { name: 'Mitsubishi Outlander 2016' })).toBeTruthy();
    expect(screen.getByText(/Ahorra/).textContent).toContain('1');
    expect(screen.getByText('Menor costo total')).toBeTruthy();
    expect(screen.getAllByText('Traspaso incluido').length).toBeGreaterThan(0);
    expect(screen.getByText(/Traspaso no incluido · \+/)).toBeTruthy();
    expect(screen.getByText('Seguro con la aseguradora del banco')).toBeTruthy();
    expect(screen.getByText(/Multa 3\s?% por pago anticipado/)).toBeTruthy();
    expect(screen.getByText(/No califica con su prima: requiere 30\s?%/)).toBeTruthy();
    expect(screen.getByText(/No constituye oferta/).textContent).toContain('Simular no consulta su historial crediticio');
    expect(screen.getByRole('navigation', { name: 'Pasos del financiamiento' })).toBeTruthy();
  });

  it('recalcula con la prima que pide el banco y guarda el estado en la URL', async () => {
    const fetchMock = stub(comparison([OFFER, NORTE]));
    show();
    const button = await screen.findByRole('button', { name: /Recalcular con 30\s?%/ });
    fireEvent.click(button);
    await waitFor(() => expect(screen.getByTestId('search').textContent).toBe('?prima=30'));
    await waitFor(() => expect(posts(fetchMock).some((post) => post.body.downPaymentPct === 30)).toBe(true));

    fireEvent.click(within(screen.getByRole('group', { name: 'Ordenar por' })).getByRole('button', { name: 'Cuota' }));
    await waitFor(() => expect(screen.getByTestId('search').textContent).toBe('?prima=30&orden=MONTHLY_PAYMENT'));
    fireEvent.click(within(screen.getByRole('group', { name: 'Atajos de plazo' })).getByRole('button', { name: '48' }));
    await waitFor(() => expect(screen.getByTestId('search').textContent).toContain('plazo=48'));
  });

  it('sin carro pide el precio y compara con el que la persona escribe', async () => {
    const fetchMock = stub(comparison([OFFER], { listingId: null, listingDownPayment: null }));
    show('/financiamiento');
    expect(await screen.findByText('Escriba el precio del vehículo para comparar.')).toBeTruthy();
    fireEvent.change(screen.getByRole('textbox', { name: 'Precio del vehículo en CRC' }), { target: { value: '18 500 000' } });
    await waitFor(() => expect(posts(fetchMock).length).toBe(1), { timeout: 2000 });
    expect(posts(fetchMock)[0].body).toMatchObject({ price: 18_500_000, currency: 'CRC', downPaymentPct: 20 });
    expect(screen.getByTestId('search').textContent).toBe('?precio=18500000');
  });

  it('sin carro ofrece «¿Qué carro me alcanza?» con su ancla; con carro no (add-que-carro-me-alcanza)', async () => {
    stub(comparison([OFFER], { listingId: null, listingDownPayment: null }));
    show('/financiamiento');
    expect(await screen.findByRole('heading', { name: '¿Qué carro me alcanza?' })).toBeTruthy();
    const anchor = screen.getByRole('link', { name: '¿No tiene un carro en mente? Vea qué carro le alcanza' });
    expect(anchor.getAttribute('href')).toBe('#que-me-alcanza');
    expect(document.getElementById('que-me-alcanza')).not.toBeNull();
    expect(screen.getByRole('textbox', { name: 'Cuota mensual en CRC' })).toBeTruthy();
    cleanup();

    stub(comparison([OFFER]));
    show();
    await screen.findByRole('heading', { name: 'Banco Austral' });
    expect(screen.queryByRole('heading', { name: '¿Qué carro me alcanza?' })).toBeNull();
    expect(document.getElementById('que-me-alcanza')).toBeNull();
  });

  it('el detalle muestra la tabla resumida y solicita solo al banco elegido', async () => {
    auth.isAuthenticated = true;
    stub(comparison([OFFER], { signedIn: true, hasProfile: true }));
    show('/listings/l-1/financing?producto=p-1');
    const dialog = await screen.findByRole('dialog', { name: 'Banco Austral · Crédito Auto Usado' });
    expect(within(dialog).getByText('Tabla de amortización resumida')).toBeTruthy();
    expect(within(dialog).getByText(/TBP vigente/)).toBeTruthy();
    expect(within(dialog).getByText('Usted elige el banco: la solicitud va solo a Banco Austral.')).toBeTruthy();
    expect(within(dialog).getByRole('button', { name: 'Solicitar a Banco Austral' })).toBeTruthy();
  });
});

describe('Pasos del financiamiento (F21)', () => {
  const stepItems = () =>
    within(screen.getByRole('navigation', { name: 'Pasos del financiamiento' }))
      .getAllByRole('listitem')
      .map((item) => ({ text: item.textContent ?? '', current: item.getAttribute('aria-current') === 'step' }));

  it('sin precio la simulación es el paso actual y nada figura como completado', async () => {
    stub(comparison([OFFER]));
    show('/financiamiento');
    await screen.findByText('Escriba el precio del vehículo para comparar.');
    const [simulation, compare] = stepItems();
    expect(simulation.current).toBe(true);
    expect(simulation.text).toContain('(paso actual)');
    expect(simulation.text).not.toContain('(listo)');
    expect(compare.current).toBe(false);
    expect(compare.text).not.toContain('(paso actual)');
  });

  it('con el resultado de la comparación la simulación queda completada y comparar es el paso actual', async () => {
    stub(comparison([OFFER]));
    show();
    await screen.findByRole('heading', { name: 'Banco Austral' });
    const [simulation, compare] = stepItems();
    expect(simulation.text).toContain('(listo)');
    expect(simulation.current).toBe(false);
    expect(compare.current).toBe(true);
  });
});
