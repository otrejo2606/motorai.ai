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
  requestBrowserPosition,
  roundedDistanceKm,
  sortByDistance,
  useBuyerLocation,
  type BuyerLocation,
} from '@motoria/ui';
import { es } from '../../../../../packages/i18n/src/locales/es';
import { LocationDialog } from './LocationDialog';

const ESCAZU: GeoPlace = {
  province: 'SAN_JOSE',
  cantonCode: '102',
  cantonName: 'Escazú',
  districtCode: null,
  districtName: null,
  latitude: 9.91667,
  longitude: -84.13333,
};
const HEREDIA: GeoPlace = {
  province: 'HEREDIA',
  cantonCode: '401',
  cantonName: 'Heredia',
  districtCode: null,
  districtName: null,
  latitude: 9.99839,
  longitude: -84.11712,
};
const PLACES = {
  cantons: [
    { code: '102', province: 'SAN_JOSE', name: 'Escazú', latitude: 9.91667, longitude: -84.13333, districts: [] },
    { code: '401', province: 'HEREDIA', name: 'Heredia', latitude: 9.99839, longitude: -84.11712, districts: [] },
  ],
};

function jsonResponse(status: number, body?: unknown): Response {
  return body === undefined
    ? new Response(null, { status })
    : new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

type Call = { url: string; method: string; body?: string };

function stubApi(account: GeoPlace | null = null) {
  const calls: Call[] = [];
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET';
    calls.push({ url, method, body: init?.body as string | undefined });
    if (url.includes('/geo/places')) return Promise.resolve(jsonResponse(200, PLACES));
    if (url.includes('/geo/nearest')) return Promise.resolve(jsonResponse(200, ESCAZU));
    if (url.includes('/me/location')) {
      if (method === 'GET') return Promise.resolve(account ? jsonResponse(200, account) : jsonResponse(204));
      if (method === 'PUT') return Promise.resolve(jsonResponse(200, ESCAZU));
      return Promise.resolve(jsonResponse(204));
    }
    return Promise.resolve(jsonResponse(404, { code: 'NOT_FOUND', message: 'x' }));
  });
  vi.stubGlobal('fetch', fetchMock);
  return calls;
}

function stubGeolocation(answer: { coords: { latitude: number; longitude: number } } | { code: number }) {
  const getCurrentPosition = vi.fn(
    (ok: (position: unknown) => void, fail: (error: { code: number }) => void, _options?: PositionOptions) => {
      if ('coords' in answer) ok(answer);
      else fail(answer);
    },
  );
  const watchPosition = vi.fn();
  Object.defineProperty(navigator, 'geolocation', {
    configurable: true,
    value: { getCurrentPosition, watchPosition, clearWatch: vi.fn() },
  });
  return { getCurrentPosition, watchPosition };
}

let current: ReturnType<typeof useBuyerLocation> | null = null;
function Probe() {
  current = useBuyerLocation();
  return <span data-testid="code">{current.code ?? 'none'}</span>;
}

function show(signedIn: boolean, children: React.ReactNode = <Probe />) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <ApiProvider baseUrl="/api" accessToken={signedIn ? 'token' : undefined}>
      <QueryClientProvider client={client}>
        <BuyerLocationProvider signedIn={signedIn}>
          <MemoryRouter>{children}</MemoryRouter>
        </BuyerLocationProvider>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

const STORED: BuyerLocation = { ...ESCAZU, source: 'MANUAL' };

beforeAll(async () => {
  await initI18n('es').changeLanguage('es');
});

beforeEach(() => {
  localStorage.clear();
  current = null;
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe('BuyerLocationProvider', () => {
  it('sin sesión guarda el lugar solo en el navegador y lo borra', async () => {
    const calls = stubApi();
    show(false);
    expect(screen.getByTestId('code').textContent).toBe('none');

    // Las acciones devuelven una promesa (resultado de la cuenta): se espera para no mezclar renders.
    await act(async () => void (await current!.setLocation(ESCAZU, 'MANUAL')));
    expect(screen.getByTestId('code').textContent).toBe('102');
    expect(readStoredLocation()).toMatchObject({ cantonCode: '102', source: 'MANUAL', latitude: 9.91667 });

    await act(async () => void (await current!.clearLocation()));
    expect(screen.getByTestId('code').textContent).toBe('none');
    expect(localStorage.getItem(BUYER_LOCATION_STORAGE_KEY)).toBeNull();
    expect(calls.filter((call) => call.url.includes('/me/location'))).toEqual([]);
  });

  it('ignora lo guardado que no es un lugar válido', () => {
    localStorage.setItem(BUYER_LOCATION_STORAGE_KEY, JSON.stringify({ cantonCode: 'x', latitude: 'a' }));
    expect(readStoredLocation()).toBeNull();
    localStorage.setItem(BUYER_LOCATION_STORAGE_KEY, '{no es json');
    expect(readStoredLocation()).toBeNull();
  });

  it('al iniciar sesión sube el lugar del navegador: solo cantón y distrito, nunca coordenadas', async () => {
    localStorage.setItem(BUYER_LOCATION_STORAGE_KEY, JSON.stringify(STORED));
    const calls = stubApi();
    show(true);
    await waitFor(() => expect(calls.some((call) => call.method === 'PUT')).toBe(true));
    const put = calls.find((call) => call.method === 'PUT')!;
    expect(put.url).toContain('/me/location');
    expect(JSON.parse(put.body!)).toEqual({ cantonCode: '102', districtCode: null });
  });

  it('sin lugar en el navegador adopta el de la cuenta y al borrar lo borra también de la cuenta', async () => {
    const calls = stubApi(HEREDIA);
    show(true);
    await waitFor(() => expect(screen.getByTestId('code').textContent).toBe('401'));
    expect(readStoredLocation()?.cantonName).toBe('Heredia');

    await act(async () => void (await current!.clearLocation()));
    await waitFor(() => expect(calls.some((call) => call.method === 'DELETE')).toBe(true));
    expect(screen.getByTestId('code').textContent).toBe('none');
  });

  it('sigue el cambio hecho en otra pestaña', () => {
    stubApi();
    show(false);
    act(() => {
      localStorage.setItem(BUYER_LOCATION_STORAGE_KEY, JSON.stringify({ ...HEREDIA, source: 'MANUAL' }));
      window.dispatchEvent(new StorageEvent('storage', { key: BUYER_LOCATION_STORAGE_KEY }));
    });
    expect(screen.getByTestId('code').textContent).toBe('401');
  });
});

describe('requestBrowserPosition', () => {
  it('pide la posición una sola vez, sin seguimiento, y traduce los errores', async () => {
    const { getCurrentPosition, watchPosition } = stubGeolocation({ code: 1 });
    await expect(requestBrowserPosition()).rejects.toBe('DENIED');
    expect(getCurrentPosition).toHaveBeenCalledTimes(1);
    expect(watchPosition).not.toHaveBeenCalled();
    expect(getCurrentPosition.mock.calls[0][2]).toMatchObject({ enableHighAccuracy: false });

    stubGeolocation({ code: 3 });
    await expect(requestBrowserPosition()).rejects.toBe('TIMEOUT');
    stubGeolocation({ code: 2 });
    await expect(requestBrowserPosition()).rejects.toBe('UNAVAILABLE');
    Object.defineProperty(navigator, 'geolocation', { configurable: true, value: undefined });
    await expect(requestBrowserPosition()).rejects.toBe('UNSUPPORTED');
  });
});

describe('LocationDialog', () => {
  it('con el permiso negado explica qué pasó y deja la elección manual', async () => {
    const calls = stubApi();
    stubGeolocation({ code: 1 });
    show(false, <LocationDialog open onClose={() => undefined} />);

    expect(screen.getByText(es.location.useCurrentExplain)).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: es.location.useCurrent }));
    expect(await screen.findByText(es.location.errors.DENIED)).toBeTruthy();
    expect(screen.getByLabelText(es.location.province)).toBeTruthy();
    expect(calls.some((call) => call.url.includes('/geo/nearest'))).toBe(false);
    expect(readStoredLocation()).toBeNull();
  });

  it('con permiso manda el punto redondeado a ~1 km y guarda el cantón más cercano', async () => {
    const calls = stubApi();
    stubGeolocation({ coords: { latitude: 9.918765, longitude: -84.136543 } });
    const onClose = vi.fn();
    show(false, <LocationDialog open onClose={onClose} />);

    fireEvent.click(screen.getByRole('button', { name: es.location.useCurrent }));
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    const nearest = calls.find((call) => call.url.includes('/geo/nearest'))!;
    expect(nearest.url).toContain('lat=9.92');
    expect(nearest.url).toContain('lng=-84.14');
    expect(nearest.url).not.toContain('9.918765');
    expect(readStoredLocation()).toMatchObject({ cantonCode: '102', source: 'BROWSER', latitude: 9.91667 });
  });
});

describe('geoMath', () => {
  it('ordena por distancia y deja al final lo que no tiene punto', () => {
    const items = [
      { id: 'heredia', point: { latitude: 9.99839, longitude: -84.11712 } },
      { id: 'none', point: null },
      { id: 'escazu', point: { latitude: 9.91667, longitude: -84.13333 } },
    ];
    expect(sortByDistance(items, ESCAZU, (item) => item.point).map((item) => item.id)).toEqual([
      'escazu',
      'heredia',
      'none',
    ]);
    expect(sortByDistance(items, null, (item) => item.point)).toEqual(items);
    expect(roundedDistanceKm(ESCAZU, HEREDIA)).toBe(9);
  });
});
