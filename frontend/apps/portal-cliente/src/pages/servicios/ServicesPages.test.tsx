// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider, useSignedIn, type ServiceCard, type ServiceListing, type ServicePack } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { ServicesPage } from './ServicesPage';
import { PackPage } from './PackPage';
import { QuoteRequestPage } from './QuotePages';
import { requestOf } from './PartnerServicesPage';
import { vehicleFromParams, vehicleSearch } from './servicesUi';

const auth = { isAuthenticated: false, user: null, signinRedirect: vi.fn() };
vi.mock('react-oidc-context', () => ({ useAuth: () => auth }));

beforeAll(async () => {
  localStorage.clear();
  window.scrollTo = vi.fn() as unknown as typeof window.scrollTo;
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  auth.isAuthenticated = false;
});

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function card(id: string, patch: Partial<ServiceCard> = {}): ServiceCard {
  return {
    id,
    category: 'DETAILING',
    mode: 'BOOK',
    status: 'ACTIVE',
    title: 'Servicio ' + id,
    summary: null,
    includes: ['Lavado a mano', 'Encerado'],
    warranty: null,
    durationMinutes: 180,
    partner: { id: 'p-' + id, name: 'Aliado ' + id, kind: 'DETAILING', province: 'HEREDIA', address: 'Heredia centro', distanceKm: 4.2, rating: 4.9, ratingCount: 12 },
    prices: [
      { size: 'SEDAN', amount: 45000 },
      { size: 'LARGE', amount: 65000 },
    ],
    priceForSize: 65000,
    fromPrice: 45000,
    mobileAvailable: false,
    mobileSurcharge: null,
    colors: [],
    finishes: [],
    installCategories: [],
    nextSlot: '2026-12-24T15:00:00Z',
    sellerPrice: null,
    ...patch,
  };
}

function listing(patch: Partial<ServiceListing> = {}): ServiceListing {
  return {
    category: 'DETAILING',
    vehicle: { source: 'MANUAL', garageCarId: null, listingId: null, title: null, size: 'LARGE', bodyType: null, photoUrl: null, color: null, drivetrain: null },
    categories: [
      { category: 'DETAILING', count: 2 },
      { category: 'BODY_PAINT', count: 3 },
      { category: 'WRAP', count: 2 },
      { category: 'TINT_PPF', count: 4 },
    ],
    services: [card('a')],
    info: { tintInfoText: null, tintInfoSource: null, quoteResponseHours: 24, sellerDiscountPct: 10 },
    sellerOffer: null,
    ...patch,
  };
}

const PACK: ServicePack = {
  id: 'k1',
  name: 'Pack Carro Nuevo',
  description: null,
  discountPct: 10,
  size: 'LARGE',
  targetBodyTypes: [],
  products: [{ offerId: 'o1', title: 'Alfombras', storeName: 'Tienda', photoUrl: null, quantity: 1, unitPrice: 30000, lineTotal: 30000, discount: 3000, available: true }],
  services: [
    { service: card('s1', { category: 'TINT_PPF', title: 'Polarizado cerámico' }), price: 90000, discount: 9000, available: true },
    { service: card('s2', { category: 'TINT_PPF', title: 'PPF frente' }), price: 250000, discount: 25000, available: true },
  ],
  listTotal: 370000,
  discount: 37000,
  total: 333000,
  available: true,
};

function stub(data: ServiceListing = listing()) {
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (url.includes('/services/packs/k1')) return Promise.resolve(json(200, PACK));
    if (url.includes('/services/packs')) return Promise.resolve(json(200, [PACK]));
    if (url.includes('/services/info')) return Promise.resolve(json(200, data.info));
    if (url.includes('/services/vehicle')) return Promise.resolve(json(200, data.vehicle));
    if (url.includes('/availability')) {
      return Promise.resolve(json(200, { serviceId: 'x', date: '2026-12-22', slots: [{ startsAt: '2026-12-24T15:00:00Z', endsAt: '2026-12-24T16:00:00Z', remaining: 2 }] }));
    }
    if (url.includes('/me/services/purchases') && init?.method === 'POST') {
      return Promise.resolve(json(201, { purchaseId: 'p', bookings: [], servicesTotal: 0, productsTotal: 0, discount: 0, total: 0, checkoutUrl: null }));
    }
    if (url.includes('/services?') || url.endsWith('/services')) {
      const category = new URL(url, 'http://x').searchParams.get('category');
      return Promise.resolve(json(200, { ...data, category: category ?? data.category }));
    }
    if (url.includes('/geo/places')) return Promise.resolve(json(200, { provinces: [], cantons: [{ code: '101', name: 'San José', province: 'SAN_JOSE' }], districts: [] }));
    return Promise.resolve(json(404, { code: 'NOT_FOUND', message: 'x' }));
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function show(entry: string, element: React.ReactNode, path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken={undefined}>
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={[entry]}>
          <Routes>
            <Route path={path} element={element} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

describe('Servicios para su carro', () => {
  it('lee y arma el vehículo de la dirección con el tamaño en palabras', () => {
    expect(vehicleFromParams(new URLSearchParams('tamano=suv-grande'))).toEqual({ garageCarId: null, listingId: null, size: 'LARGE' });
    expect(vehicleFromParams(new URLSearchParams('carro=c1'))).toEqual({ garageCarId: 'c1', listingId: null, size: null });
    expect(vehicleFromParams(new URLSearchParams('tamano=enorme'))).toBeNull();
    expect(vehicleSearch({ listingId: 'l1', size: 'SEDAN' })).toBe('?anuncio=l1&tamano=sedan');
  });

  it('muestra las pestañas con conteos, el precio para el tamaño y la tabla de los demás', async () => {
    stub();
    show('/servicios?tamano=suv-grande', <ServicesPage />, '/servicios');
    expect(await screen.findByRole('heading', { name: 'Servicio a' })).toBeTruthy();
    expect(screen.getByRole('link', { name: /Latonería y pintura\s*3/ })).toBeTruthy();
    expect(screen.getByText(/Precio para SUV grande/i)).toBeTruthy();
    expect(screen.getAllByText(/65\s?000/).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/45\s?000/).length).toBeGreaterThan(0);
    expect(screen.getByRole('link', { name: 'Reservar' }).getAttribute('href')).toBe('/servicios/servicio/a?tamano=suv-grande');
    // Sin texto cargado por el ADMIN no se muestra ningún límite del polarizado.
    expect(screen.getByText(/Motoria no indica niveles de oscurecimiento permitidos/)).toBeTruthy();
  });

  it('en wrap pide cotización y muestra la nota del Registro sin asesoría legal', async () => {
    stub(
      listing({
        category: 'WRAP',
        services: [card('w', { category: 'WRAP', mode: 'QUOTE', colors: [{ hex: '#0A3D62', name: 'Azul profundo' }], finishes: ['GLOSS', 'MATTE'] })],
      }),
    );
    show('/servicios/wrap-y-vinil', <ServicesPage />, '/servicios/:category');
    expect(await screen.findByRole('link', { name: 'Pedir cotización' })).toBeTruthy();
    expect(screen.getByRole('img', { name: 'Azul profundo' })).toBeTruthy();
    expect(screen.getByText(/No damos asesoría legal en la plataforma/)).toBeTruthy();
  });

  it('muestra el texto del polarizado solo con su fuente', async () => {
    stub(listing({ info: { tintInfoText: 'Texto de prueba', tintInfoSource: 'Fuente oficial de prueba', quoteResponseHours: 24, sellerDiscountPct: 10 } }));
    show('/servicios', <ServicesPage />, '/servicios');
    expect(await screen.findByText(/Texto de prueba/)).toBeTruthy();
    expect(screen.getByText(/Fuente oficial de prueba/)).toBeTruthy();
  });

  it('el pack mixto se paga solo con la cita de cada servicio elegida', async () => {
    auth.isAuthenticated = true;
    const fetchMock = stub();
    show('/servicios/pack/k1?tamano=suv-grande', <PackPage />, '/servicios/pack/:id');
    const buy = await screen.findByRole('button', { name: 'Comprar el pack y pagar' });
    expect((buy as HTMLButtonElement).disabled).toBe(true);
    // Cada servicio del pack carga sus horas por separado: se espera a que estén las dos listas.
    await waitFor(() => expect(screen.getAllByRole('button', { pressed: false, name: /9:00|09:00/ }).length).toBe(2));
    const times = screen.getAllByRole('button', { pressed: false, name: /9:00|09:00/ });
    fireEvent.click(times[0]!);
    expect((buy as HTMLButtonElement).disabled).toBe(true);
    fireEvent.click(times[1]!);
    await waitFor(() => expect((buy as HTMLButtonElement).disabled).toBe(false));
    fireEvent.click(buy);
    await waitFor(() => expect(fetchMock.mock.calls.some(([url, init]) => String(url).includes('/me/services/purchases') && init?.method === 'POST')).toBe(true));
    const call = fetchMock.mock.calls.find(([url]) => String(url).includes('/me/services/purchases'))!;
    const body = JSON.parse(String(call[1]!.body));
    expect(body.kitId).toBe('k1');
    expect(body.services).toHaveLength(2);
  });

  it('la cotización con fotos pide iniciar sesión y no se envía sin las fotos', async () => {
    stub();
    show('/servicios/cotizar', <QuoteRequestPage />, '/servicios/cotizar');
    expect(await screen.findByRole('button', { name: 'Ingrese para pedir cotizaciones' })).toBeTruthy();
    cleanup();
    auth.isAuthenticated = true;
    stub();
    show('/servicios/cotizar', <QuoteRequestPage />, '/servicios/cotizar');
    const send = await screen.findByRole('button', { name: 'Enviar a los talleres' });
    expect((send as HTMLButtonElement).disabled).toBe(true);
  });

  it('el aliado arma el servicio con precios por tamaño y colores del wrap', () => {
    const request = requestOf({
      id: null,
      partnerId: 'p1',
      category: 'WRAP',
      title: ' Wrap completo ',
      summary: '',
      includes: 'Desarmado\n\nInstalación ',
      warranty: '3 años',
      durationMinutes: '2880',
      prices: { SEDAN: '1200000', LARGE: '1600000', VAN: '' },
      mobileAvailable: false,
      mobileSurcharge: '5000',
      colors: '#0a3d62 Azul profundo\nrojo sin hex',
      finishes: ['GLOSS'],
      installs: 'off-road',
      sortOrder: '1',
    });
    expect(request).toMatchObject({
      title: 'Wrap completo',
      includes: ['Desarmado', 'Instalación'],
      prices: { SEDAN: 1200000, LARGE: 1600000 },
      mobileSurcharge: null,
      colors: [{ hex: '#0A3D62', name: 'Azul profundo' }],
      finishes: ['GLOSS'],
      installCategories: [],
    });
  });

  it('repite la consulta del carro de Mi Garaje cuando llega el token', async () => {
    const fetchMock = stub();
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    function Probe() {
      return <span>{useSignedIn() ? 'con sesión' : 'sin sesión'}</span>;
    }
    const tree = (token: string | undefined) => (
      <ApiProvider baseUrl="/api" accessToken={token}>
        <QueryClientProvider client={client}>
          <MemoryRouter initialEntries={['/servicios/pack/k1?carro=c1']}>
            <Probe />
            <Routes>
              <Route path="/servicios/pack/:id" element={<PackPage />} />
            </Routes>
          </MemoryRouter>
        </QueryClientProvider>
      </ApiProvider>
    );
    const view = render(tree(undefined));
    expect(await screen.findByText('sin sesión')).toBeTruthy();
    await waitFor(() => expect(fetchMock.mock.calls.filter(([url]) => String(url).includes('/services/packs/k1')).length).toBe(1));
    view.rerender(tree('token'));
    expect(await screen.findByText('con sesión')).toBeTruthy();
    await waitFor(() => expect(fetchMock.mock.calls.filter(([url]) => String(url).includes('/services/packs/k1')).length).toBe(2));
  });
});
