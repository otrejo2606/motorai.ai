// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { Link, MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { es } from '../../../../../packages/i18n/src/locales/es';
import { SellPage } from './SellPage';

// «Datos del anuncio» lee los roles de la sesión.
vi.mock('react-oidc-context', () => ({ useAuth: () => ({ isAuthenticated: true, isLoading: false, user: { profile: {} } }) }));

// F04: salir del asistente por un enlace de la cabecera (no por el indicador de etapas) con cambios sin guardar.

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
  window.scrollTo = vi.fn() as never;
});

afterEach(() => {
  cleanup();
  sessionStorage.clear();
  vi.unstubAllGlobals();
});

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

const VEHICLE_ID = '11111111-1111-4111-8111-000000000001';
const LISTING_ID = '22222222-2222-4222-8222-000000000001';
const IDS = '&vehicleId=' + VEHICLE_ID + '&listingId=' + LISTING_ID;

const LISTING = {
  id: LISTING_ID,
  status: 'DRAFT',
  title: 'Toyota Corolla 2018 al día',
  description: 'Un solo dueño, mantenimiento de agencia.',
  category: 'CAR',
  sellerId: 's-1',
  vehicleId: VEHICLE_ID,
  price: 8500000,
  currency: 'CRC',
  modelYear: 2018,
  mileage: 85000,
  brand: 'Toyota',
  model: 'Corolla',
  fuel: 'GASOLINE',
  province: 'SAN_JOSE',
  place: { cantonCode: '101', districtCode: null },
  transmission: 'AUTOMATIC',
  negotiable: true,
  includesNotarialTransfer: false,
  transferCostPayer: null,
  vehicle: { id: VEHICLE_ID, countryCode: 'CR', status: 'REGISTRY_PENDING', attributes: [] },
  photos: [],
  publication: null,
  catalog: null,
};

type Call = { url: string; method: string; body: unknown };

function stubApi() {
  const calls: Call[] = [];
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET';
    const body = init?.body ? JSON.parse(String(init.body)) : undefined;
    calls.push({ url, method, body });
    if (url.includes('/notarial-transfer')) return Promise.resolve(jsonResponse(200, { ...LISTING, ...(body as object) }));
    if (url.includes('/availability')) {
      return Promise.resolve(
        jsonResponse(200, { listingId: LISTING_ID, windows: [], blockedDates: [], zone: 'America/Costa_Rica', slotMinutes: 30, ...(body as object) }),
      );
    }
    if (url.endsWith('/listings/' + LISTING_ID)) return Promise.resolve(jsonResponse(200, LISTING));
    if (url.includes('/me/profile')) return Promise.resolve(jsonResponse(200, { id: 'u-1', identityLevel: 'LEVEL_2' }));
    return Promise.resolve(jsonResponse(404, { code: 'NOT_FOUND', message: 'x' }));
  });
  vi.stubGlobal('fetch', fetchMock);
  return calls;
}

function show(search: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken="token">
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/sell' + search]}>
          <nav>
            <Link to="/search">Comprar</Link>
          </nav>
          <Routes>
            <Route path="/sell" element={<SellPage />} />
            <Route path="/search" element={<p>Resultados de la búsqueda</p>} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

describe('salir del asistente con cambios sin guardar (F04)', () => {
  it('«Venta y citas»: «Comprar» en la cabecera pregunta, y «Guardar y salir» guarda antes de navegar', async () => {
    const calls = stubApi();
    show('?step=sale' + IDS);
    await screen.findByRole('heading', { name: es.sell.sale.title });

    // Sin cambios, el enlace navega sin preguntar: se comprueba con cambios.
    fireEvent.click(screen.getByRole('checkbox', { name: /Incluir el traspaso/ }));
    fireEvent.click(screen.getByRole('radio', { name: es.transfers.payer.BUYER }));
    expect(screen.getByText(es.unsaved.status.dirty)).toBeTruthy();

    fireEvent.click(screen.getByRole('link', { name: 'Comprar' }));
    expect(screen.getByRole('dialog', { name: es.unsaved.dialogTitle })).toBeTruthy();
    expect(screen.queryByText('Resultados de la búsqueda')).toBeNull();
    expect(calls.some((call) => call.method === 'PUT')).toBe(false);

    fireEvent.click(screen.getByRole('button', { name: es.unsaved.save }));
    expect(await screen.findByText('Resultados de la búsqueda')).toBeTruthy();
    const put = calls.find((call) => call.method === 'PUT' && call.url.includes('/notarial-transfer'));
    expect(put?.body).toEqual({ includesNotarialTransfer: true, transferCostPayer: 'BUYER' });
  });

  it('«Venta y citas»: «Descartar cambios» sale sin escribir nada', async () => {
    const calls = stubApi();
    show('?step=sale' + IDS);
    await screen.findByRole('heading', { name: es.sell.sale.title });
    fireEvent.click(screen.getByRole('checkbox', { name: /Incluir el traspaso/ }));
    fireEvent.click(screen.getByRole('link', { name: 'Comprar' }));
    fireEvent.click(screen.getByRole('button', { name: es.unsaved.discard }));
    expect(await screen.findByText('Resultados de la búsqueda')).toBeTruthy();
    expect(calls.some((call) => call.method === 'PUT')).toBe(false);
  });

  it('«Datos del anuncio»: editar y pulsar un enlace abre el diálogo; «Seguir editando» conserva lo escrito', async () => {
    stubApi();
    show('?step=data' + IDS);
    const title = (await screen.findByLabelText(es.sell.data.listingTitle)) as HTMLInputElement;
    await waitFor(() => expect(title.value).toBe('Toyota Corolla 2018 al día'));
    fireEvent.change(title, { target: { value: 'Toyota Corolla 2018, un solo dueño' } });
    await screen.findByText(es.unsaved.status.dirty);

    fireEvent.click(screen.getByRole('link', { name: 'Comprar' }));
    expect(screen.getByRole('dialog', { name: es.unsaved.dialogTitle })).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: es.unsaved.keepEditing }));
    expect(screen.queryByText('Resultados de la búsqueda')).toBeNull();
    expect(title.value).toBe('Toyota Corolla 2018, un solo dueño');
  });

  it('el aviso del asistente no promete un guardado automático que no existe', () => {
    expect(es.sell.autosaveHint).not.toMatch(/queda guardado en cada parte/);
    expect(es.sell.autosaveHint).toMatch(/al continuar o al cambiar de etapa/);
  });
});
