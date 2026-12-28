// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider, readCart, removeFromCart, type ForVehicle, type PartsOffer } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { es } from '../../../../../packages/i18n/src/locales/es';
import { ForVehiclePage, vehicleFromParams } from './ForVehiclePage';
import { ListingAccessories } from './ListingAccessories';

const auth = { isAuthenticated: false, user: null };
vi.mock('react-oidc-context', () => ({ useAuth: () => auth }));

beforeAll(async () => {
  localStorage.clear();
  window.scrollTo = vi.fn() as unknown as typeof window.scrollTo;
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function offer(id: string, patch: Partial<PartsOffer>): PartsOffer {
  return {
    id,
    category: 'off-road',
    categoryName: '4x4 y off-road',
    status: 'ACTIVE',
    condition: 'NEW',
    brandId: null,
    brandName: 'Marca Ficticia',
    brandSlug: null,
    brandLogoUrl: null,
    line: id,
    title: 'Producto ' + id,
    sku: null,
    tireSize: null,
    tireSizeLabel: null,
    loadIndex: null,
    speedIndex: null,
    usage: null,
    dotYear: null,
    attributes: {},
    universal: false,
    compat: [],
    compatible: null,
    photos: [],
    warrantyMonths: null,
    price: 100000,
    currency: 'CRC',
    stock: 5,
    installAtStore: true,
    installable: true,
    pickup: true,
    shipping: false,
    installPrice: 0,
    alignmentPrice: 0,
    shippingPrice: null,
    setPrice: null,
    setPriceMode: null,
    storeId: 's1',
    storeName: 'Tienda 4x4 de ejemplo',
    storePayInStore: false,
    province: 'SAN_JOSE',
    canton: 'Escazú',
    description: null,
    sponsored: false,
    bestSeller: false,
    moderationNote: null,
    sponsoredFrom: null,
    sponsoredUntil: null,
    updatedAt: '2026-12-01T00:00:00Z',
    requiredDrive: null,
    bodyTypes: [],
    fitNote: null,
    ...patch,
  };
}

const SNORKEL = offer('snorkel', { title: 'Snorkel de ejemplo', price: 189000, requiredDrive: 'FOUR_BY_FOUR' });
const LED = offer('led', { title: 'Barra LED 32"', price: 24000, fitNote: 'Uso fuera de carretera' });
const AT = offer('at', { category: 'llantas', categoryName: 'Llantas', title: 'Llanta A/T 265/65R17', price: 112500, tireSize: '265/65R17', tireSizeLabel: '265/65 R17' });
const ARO_OK = offer('aro-ok', { category: 'aros', categoryName: 'Aros', title: 'Aro 17x8 6x139,7', price: 96000 });
const ARO_NO = offer('aro-no', { category: 'aros', categoryName: 'Aros', title: 'Aro 18x9 5x114,3', price: 88000 });

const PROFILE = {
  source: 'LISTING' as const,
  title: 'Mitsubishi Montero Sport 2014',
  makeCode: 'MITSUBISHI',
  makeName: 'Mitsubishi',
  modelCode: 'MITSUBISHI.MONTERO-SPORT',
  modelName: 'Montero Sport',
  year: 2014,
  drivetrain: 'FOUR_WD' as const,
  bodyType: 'SUV',
  tireSize: '265/65R17',
  tireSizeLabel: '265/65 R17',
  boltPattern: '6x139.7',
  centerBoreMm: 67.1,
  photoUrl: null,
  sources: { model: 'LISTING' as const, drivetrain: 'LISTING' as const, body: 'LISTING' as const, tire: 'SPEC' as const, wheel: 'SPEC' as const },
};

const DATA: ForVehicle = {
  profile: PROFILE,
  total: 4,
  sections: [
    {
      code: 'offroad',
      count: 2,
      total: 2,
      page: 0,
      size: 8,
      items: [
        { offer: SNORKEL, status: 'FITS', reasons: [{ code: 'DRIVE_OK', values: ['FOUR_BY_FOUR'] }] },
        { offer: LED, status: 'FITS_WITH_NOTE', reasons: [{ code: 'STORE_NOTE', values: ['Uso fuera de carretera'] }] },
      ],
      noFit: [],
    },
    {
      code: 'llantas',
      count: 1,
      total: 1,
      page: 0,
      size: 8,
      items: [{ offer: AT, status: 'FITS', reasons: [{ code: 'SAME_TIRE_SIZE', values: ['265/65 R17'] }] }],
      noFit: [],
    },
    {
      code: 'aros',
      count: 1,
      total: 1,
      page: 0,
      size: 8,
      items: [{ offer: ARO_OK, status: 'FITS', reasons: [{ code: 'BOLT_PATTERN_OK', values: ['6x139.7'] }] }],
      noFit: [{ offer: ARO_NO, status: 'NO_FIT', reasons: [{ code: 'BOLT_PATTERN', values: ['5x114.3', '6x139.7'] }] }],
    },
  ],
  kits: [
    {
      id: 'kit-1',
      name: 'Kit Aventura 4x4',
      description: null,
      discountPct: 10,
      items: [
        { offer: SNORKEL, quantity: 1, status: 'FITS', reasons: [], lineTotal: 189000, discount: 18900 },
        { offer: AT, quantity: 4, status: 'FITS', reasons: [], lineTotal: 450000, discount: 45000 },
      ],
      listTotal: 639000,
      discount: 63900,
      total: 575100,
      stores: 1,
    },
  ],
};

function stub(data: ForVehicle = DATA) {
  const fetchMock = vi.fn((url: string) => {
    if (url.includes('/parts/for-vehicle')) return Promise.resolve(json(200, data));
    if (url.includes('/parts/context')) return Promise.resolve(json(200, { cars: [], listing: null }));
    if (url.includes('/catalog/makes')) return Promise.resolve(json(200, []));
    if (url.includes('/financing/products')) {
      return Promise.resolve(json(200, [{ currency: 'CRC', annualRate: 12, active: true }, { currency: 'USD', annualRate: 8, active: true }]));
    }
    return Promise.resolve(json(404, { code: 'NOT_FOUND', message: 'x' }));
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function show(entry: string, element: React.ReactNode, path = '/accesorios/para-su-carro') {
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

describe('Accesorios para su carro', () => {
  it('lee el vehículo de la dirección sin placa', () => {
    expect(vehicleFromParams(new URLSearchParams('carro=c1&traccion=FOUR_WD'))).toEqual({ kind: 'garage', carId: 'c1', drivetrain: 'FOUR_WD' });
    expect(vehicleFromParams(new URLSearchParams('anuncio=l1'))).toEqual({ kind: 'listing', listingId: 'l1' });
    expect(vehicleFromParams(new URLSearchParams('marca=MITSUBISHI&anio=2014&medida=265/65R17&traccion=XX'))).toMatchObject({
      kind: 'manual',
      make: 'MITSUBISHI',
      year: 2014,
      drivetrain: null,
      tireSize: '265/65R17',
    });
    expect(vehicleFromParams(new URLSearchParams(''))).toBeNull();
  });

  it('muestra el carro con sus chips, el kit y las etiquetas verde, ámbar y roja', async () => {
    stub();
    show('/accesorios/para-su-carro?anuncio=l1', <ForVehiclePage />);
    expect(await screen.findByRole('heading', { name: 'Mitsubishi Montero Sport 2014' })).toBeTruthy();
    expect(screen.getByText('4×4 con baja')).toBeTruthy();
    expect(screen.getByText('Llanta 265/65 R17')).toBeTruthy();
    expect(screen.getByText('Pernos 6×139,7')).toBeTruthy();
    expect(screen.getByText('Kit Aventura 4x4')).toBeTruthy();
    expect(screen.getByText(/Ahorra/)).toBeTruthy();
    expect(screen.getAllByText('Calza en su Montero Sport 2014').length).toBeGreaterThan(0);
    expect(screen.getByText('Uso fuera de carretera')).toBeTruthy();
    expect(screen.getByText('No calza: su carro usa 6×139,7')).toBeTruthy();
    expect(screen.getByRole('heading', { name: es.parts.fit.know.title })).toBeTruthy();
    expect(screen.getByText(es.parts.fit.know.guarantee)).toBeTruthy();
    // Las pestañas llevan los conteos de lo que calza.
    const tabs = screen.getByRole('navigation', { name: es.parts.fit.tabsLabel });
    expect(within(tabs).getByRole('button', { name: /Todo para su carro 4/ })).toBeTruthy();
    expect(within(tabs).getByRole('button', { name: /4x4 y off-road 2/ })).toBeTruthy();
  });

  it('«Ver aros 6×139,7» abre la sección de aros y «Armar mi kit» llena el carrito con el kit', async () => {
    const fetchMock = stub();
    show('/accesorios/para-su-carro?anuncio=l1', <ForVehiclePage />);
    fireEvent.click(await screen.findByRole('button', { name: 'Ver aros 6×139,7' }));
    await waitFor(() => expect(fetchMock.mock.calls.some(([url]) => String(url).includes('section=aros'))).toBe(true));

    fireEvent.click(screen.getByRole('button', { name: es.parts.fit.kit.build }));
    expect(readCart().map((entry) => [entry.offerId, entry.quantity, entry.kitId])).toEqual([
      ['snorkel', 1, 'kit-1'],
      ['at', 4, 'kit-1'],
    ]);
    expect(await screen.findByRole('link', { name: es.parts.fit.kit.inCart })).toBeTruthy();
    removeFromCart(['snorkel', 'at']);
  });
});

describe('Póngale su toque a este carro', () => {
  it('sugiere el kit, las llantas y los aros y estima la cuota extra del crédito', async () => {
    stub();
    show('/autos/l1', <ListingAccessories listingId="l1" />, '/autos/:id');
    expect(await screen.findByRole('heading', { name: 'Póngale su toque a este Montero Sport' })).toBeTruthy();
    expect(screen.getByText('Kit Aventura 4x4')).toBeTruthy();
    expect(screen.getByText(es.parts.fit.teaser.tires)).toBeTruthy();
    expect(screen.getByText(es.parts.fit.teaser.wheels)).toBeTruthy();
    // 575 100 a 12 % anual (la tasa más baja en colones), 60 meses.
    expect(await screen.findByText(/Súmelo al crédito del carro: \+₡\s?12[\s.,]?793\/mes/)).toBeTruthy();
  });

  it('no aparece si nada calza', async () => {
    stub({ ...DATA, total: 0, sections: [], kits: [] });
    show('/autos/l1', <ListingAccessories listingId="l1" />, '/autos/:id');
    await waitFor(() => expect(screen.queryByRole('heading')).toBeNull());
  });
});
