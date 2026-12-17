// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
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
});

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

const LISTING = {
  id: 'l-1',
  title: 'Toyota Corolla 2018',
  price: 8_490_000,
  currency: 'CRC',
  status: 'PUBLISHED',
  brand: 'Toyota',
  model: 'Corolla',
  modelYear: 2018,
  photos: [],
};

const OPTION = {
  productId: 'p-1',
  bankId: 'b-1',
  bankName: 'Banco Uno',
  productName: 'Vehículo usado',
  currency: 'CRC',
  annualRate: 9.75,
  rateType: 'FIXED',
  price: 8_490_000,
  downPayment: 1_700_000,
  minDownPayment: 1_698_000,
  loanAmount: 6_790_000,
  termMonths: 60,
  minTermMonths: 12,
  maxTermMonths: 96,
  monthlyPayment: 143_430,
  originationFee: 67_900,
  totalInterest: 1_815_800,
  totalPaid: 8_673_700,
  issues: [],
  capacity: null,
};

function simulation(options: unknown[]) {
  return {
    listingId: 'l-1',
    vehicleTitle: 'Toyota Corolla',
    vehicleYear: 2018,
    price: 8_490_000,
    currency: 'CRC',
    downPayment: 1_700_000,
    termMonths: 60,
    exchangeRate: 510,
    signedIn: false,
    hasProfile: false,
    options,
  };
}

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken={undefined}>
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/listings/l-1/financing']} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
          <Routes>
            <Route path="/listings/:id/financing" element={<CreditSimulatorPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

describe('CreditSimulatorPage', () => {
  it('simula con la prima del 20 % y 60 meses; sin sesion invita a entrar y no ofrece solicitar', async () => {
    const options = [OPTION, { ...OPTION, productId: 'p-2', bankName: 'Banco Dos', issues: ['DOWN_PAYMENT_TOO_LOW'] }];
    const fetchMock = vi.fn((_url: string, init?: RequestInit) =>
      Promise.resolve(init?.method === 'POST' ? jsonResponse(200, simulation(options)) : jsonResponse(200, LISTING)),
    );
    vi.stubGlobal('fetch', fetchMock);
    show();

    await screen.findByText('Banco Uno · Vehículo usado');
    const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
    expect(post?.[0]).toContain('/financing/simulations');
    expect(JSON.parse(String(post?.[1]?.body))).toEqual({ listingId: 'l-1', downPayment: 1_700_000, termMonths: 60 });

    expect(screen.getByText('Estimación no vinculante')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Iniciar sesión' })).toBeTruthy();
    expect(screen.getAllByRole('button', { name: 'Ver tabla de amortización' })).toHaveLength(2);
    expect(screen.queryByRole('button', { name: 'Solicitar precalificación' })).toBeNull();
    expect(screen.getByText('Esta opción no cumple las condiciones del banco')).toBeTruthy();
  });

  it('con sesion y perfil muestra la capacidad y solo ofrece solicitar las opciones sin avisos', async () => {
    auth.isAuthenticated = true;
    const capacity = {
      result: 'EXCEEDS',
      maxPayment: 120_000,
      debtRatioPct: 46.2,
      maxDebtRatioPct: 40,
      freeAfterPct: 8,
      maxLoan: 5_600_000,
      suggestedDownPayment: 2_900_000,
    };
    const options = [
      { ...OPTION, capacity },
      { ...OPTION, productId: 'p-2', bankName: 'Banco Dos', issues: ['TERM_OUT_OF_RANGE'], capacity },
    ];
    const body = { ...simulation(options), signedIn: true, hasProfile: true };
    vi.stubGlobal(
      'fetch',
      vi.fn((_url: string, init?: RequestInit) =>
        Promise.resolve(init?.method === 'POST' ? jsonResponse(200, body) : jsonResponse(200, LISTING)),
      ),
    );
    show();

    await screen.findByText('Banco Uno · Vehículo usado');
    // Una vez en la comparativa entre bancos y otra en la tarjeta de cada opcion.
    await waitFor(() => expect(screen.getAllByText('Supera su capacidad')).toHaveLength(4));
    expect(screen.getByRole('table', { name: 'Comparativa de financiamientos' })).toBeTruthy();
    expect(screen.getAllByRole('button', { name: 'Solicitar precalificación' })).toHaveLength(1);
    expect(screen.getByText('Este banco presta a plazos de 12 a 96 meses.')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Iniciar sesión' })).toBeNull();
    auth.isAuthenticated = false;
  });
  it('con una prima invalida o recien cambiada no deja solicitar con la simulacion anterior', async () => {
    auth.isAuthenticated = true;
    const body = { ...simulation([OPTION]), signedIn: true, hasProfile: true };
    let posts = 0;
    vi.stubGlobal(
      'fetch',
      vi.fn((_url: string, init?: RequestInit) => {
        if (init?.method !== 'POST') return Promise.resolve(jsonResponse(200, LISTING));
        posts += 1;
        // La segunda simulacion queda en curso: se ven los resultados anteriores, marcados como desactualizados.
        return posts === 1 ? Promise.resolve(jsonResponse(200, body)) : new Promise<Response>(() => undefined);
      }),
    );
    show();

    const apply = await screen.findByRole('button', { name: 'Solicitar precalificación' });
    expect((apply as HTMLButtonElement).disabled).toBe(false);

    const down = screen.getByRole('textbox', { name: /Prima/ });
    fireEvent.change(down, { target: { value: '9999999999' } });
    expect(screen.queryByText('Banco Uno · Vehículo usado')).toBeNull();
    expect(screen.queryByRole('button', { name: 'Solicitar precalificación' })).toBeNull();
    expect(screen.getByText('Corrija la prima para ver de nuevo las opciones de los bancos.')).toBeTruthy();

    fireEvent.change(down, { target: { value: '2000000' } });
    expect(screen.getByText('Estas opciones no corresponden a la prima o al plazo indicados')).toBeTruthy();
    const stale = screen.getByRole('button', { name: 'Solicitar precalificación' }) as HTMLButtonElement;
    expect(stale.disabled).toBe(true);
    await waitFor(() => expect(posts).toBe(2));
    const stillStale = screen.getByRole('button', { name: 'Solicitar precalificación' }) as HTMLButtonElement;
    expect(stillStale.disabled).toBe(true);
    auth.isAuthenticated = false;
  });
});
