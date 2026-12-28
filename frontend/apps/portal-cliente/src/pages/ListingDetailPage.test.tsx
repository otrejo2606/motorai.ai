// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { act, cleanup, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider, type HighEndListing, type ListingDetail } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { ListingDetailPage } from './ListingDetailPage';
import { HIGH_END_WAIT_MS, mayBeCollection } from './listing/collectionGate';

// F08: la ficha no puede quedar detrás de la consulta complementaria de gama alta. Se mide con esa consulta lenta
// (no responde) y fallida (503), y se comprueba que una ficha de colección no parpadea con el diseño estándar.

const auth = { isAuthenticated: false, user: null, signinRedirect: vi.fn() };
vi.mock('react-oidc-context', () => ({ useAuth: () => auth }));

beforeAll(async () => {
  localStorage.clear();
  window.scrollTo = vi.fn() as unknown as typeof window.scrollTo;
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

const listing = (modelYear: number): ListingDetail =>
  ({
    id: 'l1',
    status: 'PUBLISHED',
    title: null,
    description: null,
    category: 'CAR',
    sellerId: 's1',
    vehicleId: null,
    price: 9500000,
    currency: 'CRC',
    recommendedPriceMin: null,
    recommendedPriceMax: null,
    modelYear,
    mileage: 45000,
    brand: 'Toyota',
    model: 'Corolla',
    fuel: 'GASOLINE',
    province: 'SAN_JOSE',
    transmission: 'AUTOMATIC',
    trustLevel: 'NONE',
    negotiable: false,
    maintenanceHistory: null,
    equipment: null,
    vehicle: null,
    photos: [],
    publishedAt: '2026-12-01T12:00:00Z',
    createdAt: '2026-12-01T12:00:00Z',
    updatedAt: '2026-12-01T12:00:00Z',
    acceptsTradeIn: null,
    condition: null,
    plateLastDigit: null,
    includesNotarialTransfer: false,
    transferCostPayer: null,
    certification: null,
    catalog: null,
  }) as unknown as ListingDetail;

const COLLECTION: HighEndListing = {
  listingId: 'l1',
  highEnd: true,
  collection: true,
  collectionStatus: null,
  priceOnRequest: false,
  verifiedBuyersOnly: false,
  reservedUntil: null,
  reservedByMe: false,
  profile: null,
  documents: [],
  appraisal: null,
  inspection: null,
  terms: { depositAmountCrc: 250000, depositAmountUsd: 500, reservationDays: 3, collectionMinAgeYears: 30, inspectionValidDays: 180, legalNote: null },
  owner: false,
} as unknown as HighEndListing;

/** `highEnd`: la respuesta de gama alta, 'never' (lenta: no llega) o un código de error. */
function stub(modelYear: number, highEnd: HighEndListing | 'never' | number, comparison?: unknown) {
  let release: (response: Response) => void = () => undefined;
  const fetchMock = vi.fn((url: string) => {
    if (comparison !== undefined && url.split('?')[0]!.endsWith('/financing/comparisons')) {
      return Promise.resolve(json(200, comparison));
    }
    if (/\/high-end\/listings\/l1$/.test(url.split('?')[0]!)) {
      if (highEnd === 'never') return new Promise<Response>((resolve) => (release = resolve));
      if (typeof highEnd === 'number') return Promise.resolve(json(highEnd, { code: 'SERVICE_UNAVAILABLE', message: 'x' }));
      return Promise.resolve(json(200, highEnd));
    }
    if (/\/listings\/l1$/.test(url.split('?')[0]!)) return Promise.resolve(json(200, listing(modelYear)));
    return Promise.resolve(json(404, { code: 'NOT_FOUND', message: 'x' }));
  });
  vi.stubGlobal('fetch', fetchMock);
  return { fetchMock, release: (body: unknown) => release(json(200, body)) };
}

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <ApiProvider baseUrl="/api" accessToken={undefined}>
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/listings/l1']}>
          <Routes>
            <Route path="/listings/:id" element={<ListingDetailPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

const RECENT = new Date().getFullYear() - 3;
const OLD = new Date().getFullYear() - 45;
const standardTitle = () => screen.queryByRole('heading', { level: 1, name: /Toyota Corolla/ });

describe('mayBeCollection', () => {
  it('descarta la colección solo cuando el año modelo no alcanza la edad mínima posible (10 años)', () => {
    const now = new Date('2026-12-23T12:00:00Z');
    expect(mayBeCollection(2022, now)).toBe(false);
    expect(mayBeCollection(2017, now)).toBe(false);
    expect(mayBeCollection(2016, now)).toBe(true);
    expect(mayBeCollection(1975, now)).toBe(true);
    // Sin año modelo no se puede descartar.
    expect(mayBeCollection(null, now)).toBe(true);
  });
});

describe('F08: la ficha no espera a la consulta de gama alta', () => {
  it('con la consulta lenta, un vehículo reciente muestra la ficha completa de inmediato', async () => {
    const { fetchMock } = stub(RECENT, 'never');
    show();
    expect(await screen.findByRole('heading', { level: 1, name: /Toyota Corolla/ })).toBeTruthy();
    expect(document.querySelector('[aria-busy="true"].m-listing-layout')).toBeNull();
    // La consulta de gama alta sigue en curso: no se esperó por ella.
    expect(fetchMock.mock.calls.some(([url]) => String(url).includes('/high-end/listings/l1'))).toBe(true);
  });

  it('con la consulta fallida (503) la ficha se muestra igual, también para un vehículo antiguo', async () => {
    stub(OLD, 503);
    show();
    expect(await screen.findByRole('heading', { level: 1, name: /Toyota Corolla/ })).toBeTruthy();
  });

  it('un vehículo que puede ser de colección espera un máximo acotado y luego muestra la ficha estándar', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    stub(OLD, 'never');
    show();
    // Con los datos esenciales ya cargados sigue el esqueleto: todavía puede ser una ficha de colección.
    await act(async () => {
      await vi.advanceTimersByTimeAsync(HIGH_END_WAIT_MS - 200);
    });
    expect(standardTitle()).toBeNull();
    expect(document.querySelector('.m-listing-layout[aria-busy="true"]')).toBeTruthy();
    await act(async () => {
      await vi.advanceTimersByTimeAsync(400);
    });
    expect(standardTitle()).toBeTruthy();
  });

  it('una ficha de colección pasa del esqueleto a su diseño propio, sin parpadeo del diseño estándar', async () => {
    const { release } = stub(OLD, 'never');
    const { container } = show();
    const seen: string[] = [];
    const observer = new MutationObserver(() => {
      if (container.querySelector('aside.m-listing-aside')) seen.push('standard');
    });
    observer.observe(container, { childList: true, subtree: true });
    await vi.waitFor(() => expect(document.querySelector('.m-listing-layout[aria-busy="true"]')).toBeTruthy());
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 50));
    });
    expect(standardTitle()).toBeNull();
    await act(async () => release(COLLECTION));
    await vi.waitFor(() => expect(container.querySelector('.m-he-classic')).toBeTruthy());
    observer.disconnect();
    expect(seen).toEqual([]);
    expect(container.querySelector('aside.m-listing-aside')).toBeNull();
  });

  // add-que-carro-me-alcanza: el financiamiento se inactiva si ningún banco financia el año del vehículo.
  const comparison = (maxVehicleAgeYears: number) => ({
    listingId: 'l1',
    currency: 'CRC',
    lowestMonthlyPayment: null,
    offers: [{ maxVehicleAgeYears, minTermMonths: 12 }],
  });

  it('inactiva «Ver opciones de financiamiento» cuando ningún banco financia el año del vehículo', async () => {
    // 20 años de antigüedad más 1 año de plazo: pasa de los 15 del único producto.
    stub(new Date().getFullYear() - 20, 404, comparison(15));
    show();
    const button = await screen.findByRole('button', { name: 'Ver opciones de financiamiento' }, { timeout: 3000 });
    expect((button as HTMLButtonElement).disabled).toBe(true);
    expect(screen.getByText(/Ningún banco de Motoria financia un modelo/)).toBeTruthy();
    expect(screen.queryByRole('link', { name: 'Ver opciones de financiamiento' })).toBeNull();
  });

  it('con un banco que financia el año, «Ver opciones de financiamiento» sigue siendo un enlace', async () => {
    stub(RECENT, 404, comparison(15));
    show();
    expect(await screen.findByRole('link', { name: 'Ver opciones de financiamiento' }, { timeout: 3000 })).toBeTruthy();
    expect(screen.queryByText(/Ningún banco de Motoria financia un modelo/)).toBeNull();
  });
});
