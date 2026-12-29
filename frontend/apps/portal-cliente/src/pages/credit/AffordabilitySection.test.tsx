// @vitest-environment jsdom
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { AffordabilitySection } from './AffordabilitySection';
import { SAVED_BUDGET_KEY, readSavedBudget } from './savedBudget';
import type { ComparatorBudget } from './comparatorBudget';

// add-que-carro-me-alcanza: del presupuesto a los carros publicados, con y sin perfil financiero. Datos ficticios.

const auth = { isAuthenticated: false, isLoading: false, user: null, signinRedirect: vi.fn() };
vi.mock('react-oidc-context', () => ({ useAuth: () => auth }));

beforeAll(async () => {
  await initI18n('es').changeLanguage('es');
});

beforeEach(() => {
  localStorage.clear();
  sessionStorage.clear();
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  auth.isAuthenticated = false;
});

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

const RESULT = {
  currency: 'CRC',
  downPayment: 3_000_000,
  termMonths: 72,
  basis: 'PAYMENT',
  signedIn: false,
  hasProfile: false,
  maxPrice: 15_000_000,
  loanAmount: 12_000_000,
  maxMonthlyPayment: 250_000,
  monthlyPayment: 249_800,
  annualRate: 12,
  productId: 'p-1',
  bankName: 'Banco Austral',
  productName: 'Crédito Auto Usado',
  productCurrency: 'CRC',
  exchangeRate: 505,
  productCount: 3,
};

const car = (id: string, title: string, price: number | null, currency = 'CRC', fairPricePosition: string | null = null) => ({
  id,
  status: 'PUBLISHED',
  title,
  price,
  currency,
  modelYear: 2018,
  mileage: 60_000,
  brand: 'Toyota',
  model: 'RAV4',
  province: 'SAN_JOSE',
  trustLevel: 'NONE',
  coverPhotoUrl: null,
  vehicleId: null,
  fuel: 'GASOLINE',
  transmission: 'AUTOMATIC',
  drivetrain: null,
  bodyType: 'SUV',
  taxPaid: null,
  inspectionCurrent: null,
  acceptsTradeIn: null,
  negotiable: false,
  condition: null,
  publishedAt: '2026-12-01T12:00:00Z',
  certificationLevel: null,
  certifiedUntil: null,
  fairPricePosition,
});

const CARS = [
  car('c-1', 'Toyota RAV4 2018', 14_900_000),
  car('c-2', 'Hyundai Tucson 2017', 28_000, 'USD', 'BELOW'),
  car('c-3', 'Mazda CX-5 2016', null),
];

function stub(result: unknown) {
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    const target = String(url);
    if (init?.method === 'POST' && target.includes('/financing/affordability')) return Promise.resolve(jsonResponse(200, result));
    if (target.includes('/listings')) return Promise.resolve(jsonResponse(200, { items: CARS, page: 0, size: 24, total: 3 }));
    return Promise.resolve(jsonResponse(200, []));
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function affordabilityPosts(fetchMock: ReturnType<typeof stub>) {
  return fetchMock.mock.calls
    .filter(([url, init]) => init?.method === 'POST' && String(url).includes('/financing/affordability'))
    .map(([, init]) => JSON.parse(String(init?.body)));
}

function listingCalls(fetchMock: ReturnType<typeof stub>) {
  return fetchMock.mock.calls.map(([url]) => String(url)).filter((url) => url.includes('/listings'));
}

// Lo que llega del comparador de arriba: sin precio escrito, prima 0 y sin cuota sugerida.
const NO_COMPARATOR: ComparatorBudget = { currency: 'CRC', downPayment: 0, termMonths: 72, suggestedPayment: null };

function show(comparator: ComparatorBudget = NO_COMPARATOR) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken={undefined}>
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/financiamiento']}>
          <AffordabilitySection signedIn={auth.isAuthenticated} authLoading={false} comparator={comparator} />
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

describe('¿Qué carro me alcanza?', () => {
  it('sin sesión ni precio arriba calcula con la cuota escrita y la prima y el plazo del comparador', async () => {
    const fetchMock = stub(RESULT);
    show({ ...NO_COMPARATOR, downPayment: 3_000_000 });
    expect(screen.getByText(/Escriba arriba el precio de un carro/)).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Iniciar sesión' })).toBeTruthy();
    // La prima y el plazo no se vuelven a pedir: salen del comparador.
    expect(screen.queryByRole('textbox', { name: 'Prima en CRC' })).toBeNull();
    expect(screen.getByText(/y plazo de 72 meses, del comparador de arriba/)).toBeTruthy();

    fireEvent.change(screen.getByRole('textbox', { name: 'Cuota mensual en CRC' }), { target: { value: '250 000' } });

    expect(await screen.findByText(/Le alcanza para carros de hasta/, undefined, { timeout: 2000 })).toBeTruthy();
    expect(affordabilityPosts(fetchMock).at(-1)).toEqual({ currency: 'CRC', downPayment: 3_000_000, termMonths: 72, monthlyPayment: 250_000 });
    expect(screen.getByText(/Banco Austral/)).toBeTruthy();

    // Carros del rango, solos, del más barato al tope (el orden de la búsqueda) y sin el de precio a consultar.
    await screen.findByRole('link', { name: 'Hyundai Tucson 2017' });
    expect(screen.getByRole('link', { name: 'Toyota RAV4 2018' })).toBeTruthy();
    expect(screen.queryByRole('link', { name: 'Mazda CX-5 2016' })).toBeNull();
    const names = screen.getAllByRole('heading', { level: 3 }).map((heading) => heading.textContent);
    expect(names.indexOf('Toyota RAV4 2018')).toBeLessThan(names.indexOf('Hyundai Tucson 2017'));
    expect(screen.getAllByText(/Cuota estimada/).length).toBe(2);
    const search = listingCalls(fetchMock)[0];
    expect(search).toContain('maxPrice=15000000');
    expect(search).toContain('currency=CRC');
    expect(search).toContain('sort=PRICE_ASC');
    // El producto no tiene antigüedad máxima: no se filtra por año.
    expect(search).not.toContain('yearFrom');

    const seeAll = screen.getByRole('link', { name: /Ver todos/ });
    expect(seeAll.getAttribute('href')).toContain('maxPrice=15000000');
    expect(seeAll.getAttribute('href')).toContain('currency=CRC');
    await waitFor(() => expect(readSavedBudget()).toMatchObject({ currency: 'CRC', maxPrice: 15_000_000, monthlyPayment: 250_000 }));
  });

  it('con un precio en el comparador no pide nada: usa la cuota de su mejor oferta y lista los carros', async () => {
    const fetchMock = stub({ ...RESULT, minModelYear: 2017 });
    show({ currency: 'CRC', downPayment: 3_000_000, termMonths: 72, suggestedPayment: 250_000 });

    expect(screen.getByText(/Usamos la cuota de la mejor oferta de arriba/)).toBeTruthy();
    expect(await screen.findByText(/Le alcanza para carros de hasta/, undefined, { timeout: 2000 })).toBeTruthy();
    expect(affordabilityPosts(fetchMock).at(-1)).toEqual({ currency: 'CRC', downPayment: 3_000_000, termMonths: 72, monthlyPayment: 250_000 });
    expect(await screen.findByRole('link', { name: 'Toyota RAV4 2018' })).toBeTruthy();
    // Solo los años que el banco financia por antigüedad, en la fila y en «Ver todos».
    expect(screen.getByText(/Solo modelos 2017 o más nuevos/)).toBeTruthy();
    expect(listingCalls(fetchMock)[0]).toContain('yearFrom=2017');
    expect(screen.getByRole('link', { name: /Ver todos/ }).getAttribute('href')).toContain('yearFrom=2017');
    // La cuota que no escribió la persona no se recuerda.
    await waitFor(() => expect(readSavedBudget()).toMatchObject({ maxPrice: 15_000_000, monthlyPayment: null }));
  });

  it('con perfil financiero calcula con su capacidad sin pedir la cuota', async () => {
    auth.isAuthenticated = true;
    const fetchMock = stub({ ...RESULT, basis: 'PROFILE', signedIn: true, hasProfile: true, maxMonthlyPayment: 300_000 });
    show();
    expect(await screen.findByText(/Según su perfil financiero puede pagar hasta/, undefined, { timeout: 2000 })).toBeTruthy();
    expect(affordabilityPosts(fetchMock)[0]).toEqual({ currency: 'CRC', downPayment: 0, termMonths: 72, monthlyPayment: null });
    expect(screen.queryByRole('textbox', { name: 'Cuota mensual en CRC' })).toBeNull();
    expect(screen.getByText(/Le alcanza para carros de hasta/)).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'Escribir otra cuota' }));
    expect(screen.getByRole('textbox', { name: 'Cuota mensual en CRC' })).toBeTruthy();
  });

  it('con sesión y sin perfil pide la cuota y ofrece completar el perfil', async () => {
    auth.isAuthenticated = true;
    stub({ ...RESULT, basis: 'NONE', signedIn: true, hasProfile: false, maxPrice: null, loanAmount: null, maxMonthlyPayment: null, monthlyPayment: null, annualRate: null, bankName: null, productName: null, productId: null, productCurrency: null, productCount: 0 });
    show();
    expect(await screen.findByRole('link', { name: 'Completar mi perfil' }, { timeout: 2000 })).toBeTruthy();
    expect(screen.getByRole('textbox', { name: 'Cuota mensual en CRC' })).toBeTruthy();
    expect(screen.queryByText(/Le alcanza para carros de hasta/)).toBeNull();
  });

  it('avisa cuando ningún banco financia con esos valores', async () => {
    stub({ ...RESULT, maxPrice: null, loanAmount: null, monthlyPayment: null, annualRate: null, bankName: null, productName: null, productId: null, productCurrency: null });
    show();
    fireEvent.change(screen.getByRole('textbox', { name: 'Cuota mensual en CRC' }), { target: { value: '5 000' } });
    expect(await screen.findByText(/ningún banco financia/, undefined, { timeout: 2000 })).toBeTruthy();
    expect(sessionStorage.getItem(SAVED_BUDGET_KEY)).toBeNull();
  });
});
