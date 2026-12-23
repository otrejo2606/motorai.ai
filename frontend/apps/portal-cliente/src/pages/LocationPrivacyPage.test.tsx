// @vitest-environment jsdom
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider, type GeoPlace } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import {
  BUYER_LOCATION_STORAGE_KEY,
  BuyerLocationProvider,
  readStoredLocation,
  useBuyerLocation,
  type BuyerLocation,
} from '@motoria/ui';
import { es } from '../../../../packages/i18n/src/locales/es';
import { LocationDialog } from '../components/location/LocationDialog';
import { LocationPrivacyPage } from './LocationPrivacyPage';

// F13: el borrado de ubicación anunciaba éxito aunque la cuenta respondiera 503, y los errores de guardado se callaban.

const ESCAZU: GeoPlace = {
  province: 'SAN_JOSE',
  cantonCode: '102',
  cantonName: 'Escazú',
  districtCode: null,
  districtName: null,
  latitude: 9.91667,
  longitude: -84.13333,
};
const STORED: BuyerLocation = { ...ESCAZU, source: 'MANUAL' };
const PLACES = {
  cantons: [{ code: '102', province: 'SAN_JOSE', name: 'Escazú', latitude: 9.91667, longitude: -84.13333, districts: [] }],
};

function jsonResponse(status: number, body?: unknown): Response {
  return body === undefined
    ? new Response(null, { status })
    : new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

type Call = { url: string; method: string };
const server = { deleteStatus: 204, putStatus: 200, account: null as GeoPlace | null };

function stubApi() {
  const calls: Call[] = [];
  const unavailable = () => jsonResponse(503, { code: 'SERVICE_UNAVAILABLE', message: 'x' });
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET';
    calls.push({ url, method });
    if (url.includes('/geo/places')) return Promise.resolve(jsonResponse(200, PLACES));
    if (url.includes('/me/location')) {
      if (method === 'GET') return Promise.resolve(server.account ? jsonResponse(200, server.account) : jsonResponse(204));
      if (method === 'PUT') return Promise.resolve(server.putStatus === 200 ? jsonResponse(200, ESCAZU) : unavailable());
      return Promise.resolve(server.deleteStatus === 204 ? jsonResponse(204) : unavailable());
    }
    return Promise.resolve(jsonResponse(404, { code: 'NOT_FOUND', message: 'x' }));
  });
  vi.stubGlobal('fetch', fetchMock);
  return calls;
}

let current: ReturnType<typeof useBuyerLocation> | null = null;
function Probe() {
  current = useBuyerLocation();
  return null;
}

function show(signedIn: boolean, children: React.ReactNode = <LocationPrivacyPage />) {
  // Sin reintentos del cliente de consultas; las llamadas de ubicación no pasan por él.
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <ApiProvider baseUrl="/api" accessToken={signedIn ? 'token' : undefined}>
      <QueryClientProvider client={client}>
        <BuyerLocationProvider signedIn={signedIn}>
          <MemoryRouter>
            <Probe />
            {children}
          </MemoryRouter>
        </BuyerLocationProvider>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

const deletes = (calls: Call[]) => calls.filter((call) => call.method === 'DELETE');

beforeAll(async () => {
  await initI18n('es').changeLanguage('es');
});

beforeEach(() => {
  localStorage.clear();
  localStorage.setItem(BUYER_LOCATION_STORAGE_KEY, JSON.stringify(STORED));
  server.deleteStatus = 204;
  server.putStatus = 200;
  server.account = null;
  current = null;
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe('LocationPrivacyPage: borrar la ubicación (F13)', () => {
  it('con sesión, el mensaje completo aparece solo tras la confirmación del servidor', async () => {
    let release: (response: Response) => void = () => undefined;
    const calls = stubApi();
    const answer = globalThis.fetch as (url: string, init?: RequestInit) => Promise<Response>;
    vi.stubGlobal('fetch', (url: string, init?: RequestInit) => {
      const response = answer(url, init);
      return init?.method === 'DELETE' ? new Promise<Response>((resolve) => (release = resolve)) : response;
    });
    show(true);
    await waitFor(() => expect(calls.some((call) => call.method === 'PUT')).toBe(true));

    fireEvent.click(screen.getByRole('button', { name: es.location.clear }));
    await waitFor(() => expect(deletes(calls)).toHaveLength(1));
    // El servidor todavía no respondió: del navegador ya se borró, pero no se anuncia el éxito completo.
    expect(readStoredLocation()).toBeNull();
    expect(screen.queryByText(es.location.privacy.cleared)).toBeNull();

    await act(async () => release(jsonResponse(204)));
    expect(await screen.findByText(es.location.privacy.cleared)).toBeTruthy();
  });

  it('si la cuenta responde 503 dice que se borró del navegador pero no de la cuenta, y permite reintentar', async () => {
    const calls = stubApi();
    server.deleteStatus = 503;
    show(true);
    await waitFor(() => expect(calls.some((call) => call.method === 'PUT')).toBe(true));

    fireEvent.click(screen.getByRole('button', { name: es.location.clear }));
    expect(await screen.findByText(es.location.privacy.clearedBrowserOnly)).toBeTruthy();
    expect(screen.queryByText(es.location.privacy.cleared)).toBeNull();
    expect(readStoredLocation()).toBeNull();

    server.deleteStatus = 204;
    fireEvent.click(screen.getByRole('button', { name: es.location.privacy.retryDelete }));
    expect(await screen.findByText(es.location.privacy.cleared)).toBeTruthy();
    expect(screen.queryByText(es.location.privacy.clearedBrowserOnly)).toBeNull();
    expect(deletes(calls)).toHaveLength(2);
  });

  it('un borrado pendiente sobrevive a la recarga: no se vuelve a adoptar la ubicación de la cuenta', async () => {
    const calls = stubApi();
    server.deleteStatus = 503;
    server.account = ESCAZU;
    const first = show(true);
    await waitFor(() => expect(calls.some((call) => call.method === 'PUT')).toBe(true));
    fireEvent.click(screen.getByRole('button', { name: es.location.clear }));
    await screen.findByText(es.location.privacy.clearedBrowserOnly);
    first.unmount();

    // Recarga con el servidor ya disponible: se termina el borrado en vez de traer de vuelta la ubicación.
    server.deleteStatus = 204;
    calls.length = 0;
    show(true);
    await waitFor(() => expect(deletes(calls)).toHaveLength(1));
    expect(calls.some((call) => call.method === 'GET' && call.url.includes('/me/location'))).toBe(false);
    expect(readStoredLocation()).toBeNull();
    await waitFor(() => expect(current!.pendingSync).toBeNull());
  });

  it('sin sesión solo habla del navegador', async () => {
    const calls = stubApi();
    show(false);
    fireEvent.click(screen.getByRole('button', { name: es.location.clear }));
    expect(await screen.findByText(es.location.privacy.clearedLocal)).toBeTruthy();
    expect(screen.queryByText(es.location.privacy.cleared)).toBeNull();
    expect(deletes(calls)).toHaveLength(0);
  });
});

describe('BuyerLocationProvider: las acciones devuelven el resultado de la cuenta (F13)', () => {
  it('setLocation y clearLocation devuelven promesas con synced, local o failed', async () => {
    stubApi();
    localStorage.clear();
    show(true, null);
    await waitFor(() => expect(current).not.toBeNull());

    let result: unknown;
    await act(async () => {
      result = await current!.setLocation(ESCAZU, 'MANUAL');
    });
    expect(result).toBe('synced');

    server.putStatus = 503;
    await act(async () => {
      result = await current!.setLocation(ESCAZU, 'MANUAL');
    });
    expect(result).toBe('failed');
    expect(current!.pendingSync).toBe('SAVE');
    // En el navegador sí quedó.
    expect(readStoredLocation()?.cantonCode).toBe('102');

    server.putStatus = 200;
    await act(async () => {
      result = await current!.retrySync();
    });
    expect(result).toBe('synced');
    expect(current!.pendingSync).toBeNull();

    await act(async () => {
      result = await current!.clearLocation();
    });
    expect(result).toBe('synced');
  });

  it('sin sesión el resultado es local', async () => {
    stubApi();
    show(false, null);
    let result: unknown;
    await act(async () => {
      result = await current!.clearLocation();
    });
    expect(result).toBe('local');
  });
});

describe('LocationDialog: error al guardar en la cuenta (F13)', () => {
  it('si la cuenta no guarda, el diálogo no se cierra en silencio: avisa y permite reintentar', async () => {
    // Con una ubicación ya guardada el diálogo abre con ese cantón elegido.
    const calls = stubApi();
    const onClose = vi.fn();
    show(true, <LocationDialog open onClose={onClose} />);
    await waitFor(() => expect(calls.some((call) => call.method === 'PUT')).toBe(true));
    const save = screen.getByRole('button', { name: es.location.save }) as HTMLButtonElement;
    await waitFor(() => expect(save.disabled).toBe(false));
    server.putStatus = 503;
    fireEvent.click(save);

    expect(await screen.findByText(es.location.accountSaveFailed)).toBeTruthy();
    expect(onClose).not.toHaveBeenCalled();
    expect(readStoredLocation()?.cantonCode).toBe('102');

    server.putStatus = 200;
    fireEvent.click(screen.getByRole('button', { name: es.location.retryAccount }));
    await waitFor(() => expect(onClose).toHaveBeenCalled());
  });
});
