// @vitest-environment jsdom
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation, useNavigationType } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider, type ListingFacets, type ListingSummary } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { SearchPage } from './SearchPage';
import { saveBudget } from '../credit/savedBudget';

// F06 (página fuera de rango sin salida) y F07 («Ver N vehículos» con el conteo de los filtros anteriores).

const auth = { isAuthenticated: false, user: null, signinRedirect: vi.fn() };
vi.mock('react-oidc-context', () => ({ useAuth: () => auth }));

const PAGE_SIZE = 24;
const TOTAL = 69; // 3 páginas: 0, 1 y 2.

beforeAll(async () => {
  window.scrollTo = vi.fn() as unknown as typeof window.scrollTo;
  await initI18n('es').changeLanguage('es');
});

beforeEach(() => {
  localStorage.clear();
  sessionStorage.clear();
  // Móvil: sin panel lateral ni vista dividida; los filtros van en la hoja inferior.
  vi.stubGlobal('matchMedia', (query: string) => ({
    matches: false,
    media: query,
    addEventListener: () => undefined,
    removeEventListener: () => undefined,
  }));
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

const summary = (id: string): ListingSummary =>
  ({
    id,
    status: 'PUBLISHED',
    title: 'Vehículo ' + id,
    price: 9500000,
    currency: 'CRC',
    modelYear: 2019,
    mileage: 45000,
    brand: 'Toyota',
    model: 'Corolla',
    province: 'SAN_JOSE',
    trustLevel: 'NONE',
    coverPhotoUrl: null,
    vehicleId: null,
    fuel: 'GASOLINE',
    transmission: 'AUTOMATIC',
    drivetrain: null,
    bodyType: 'SEDAN',
    taxPaid: null,
    inspectionCurrent: null,
    acceptsTradeIn: null,
    negotiable: false,
    condition: null,
    publishedAt: '2026-12-01T12:00:00Z',
    certificationLevel: null,
    certifiedUntil: null,
  }) as ListingSummary;

const facets = (total: number): ListingFacets =>
  ({
    total,
    brands: [],
    models: [],
    provinces: [],
    fuels: [],
    transmissions: [],
    drivetrains: [],
    bodyTypes: [],
    usages: [],
    cargoBodyTypes: [],
    exteriorColors: [],
    conditions: [],
    plateLastDigits: [],
    flags: { taxPaid: 0, inspectionCurrent: 0, singleOwner: 0, acceptsTradeIn: 0, negotiable: 0, certified: 0, notarialTransfer: 0 },
    prices: [],
    year: { min: 2000, max: 2026 },
    mileage: { min: 0, max: 300000 },
    displacement: { min: null, max: null },
    certificationLevels: [],
    makes: [],
    catalogModels: [],
    versions: [],
  }) as unknown as ListingFacets;

interface Backend {
  /** Anuncios de una página (por defecto: llena si está en rango, vacía si no). */
  items?: (page: number, params: URLSearchParams) => ListingSummary[];
  total?: (params: URLSearchParams) => number;
  /** Respuesta de las facetas; por defecto el mismo total. */
  facets?: (params: URLSearchParams) => Response | Promise<Response>;
}

function stub(backend: Backend = {}) {
  const total = backend.total ?? (() => TOTAL);
  const fetchMock = vi.fn((input: string) => {
    const url = new URL(input, 'http://localhost');
    const params = url.searchParams;
    if (url.pathname.endsWith('/listings/facets')) {
      return Promise.resolve(backend.facets ? backend.facets(params) : json(200, facets(total(params))));
    }
    if (url.pathname.endsWith('/listings')) {
      const page = Number(params.get('page') ?? '0');
      const count = total(params);
      const inRange = page * PAGE_SIZE < count;
      const items = backend.items ? backend.items(page, params) : inRange ? [summary('p' + page + 'a'), summary('p' + page + 'b')] : [];
      return Promise.resolve(json(200, { items, page, size: PAGE_SIZE, total: count }));
    }
    return Promise.resolve(json(404, { code: 'NOT_FOUND', message: 'x' }));
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

const seen: { search: string; action: string }[] = [];
function Probe() {
  const location = useLocation();
  const action = useNavigationType();
  seen.push({ search: location.search, action });
  // La página lee window.location.search para conservar el carro abierto (v) al escribir la URL.
  window.history.replaceState(null, '', '/search' + location.search);
  return null;
}

function show(initial: string) {
  seen.length = 0;
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <ApiProvider baseUrl="/api" accessToken={undefined}>
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={[initial]}>
          <Probe />
          <Routes>
            <Route path="/search" element={<SearchPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

const lastSearch = () => seen[seen.length - 1]!.search;

describe('F06: página de resultados fuera de rango', () => {
  it('/search?page=999 lleva a la última página válida reemplazando la URL, con resultados y paginación', async () => {
    stub();
    show('/search?page=999');
    expect(await screen.findByText('Vehículo p2a')).toBeTruthy();
    expect(lastSearch()).toBe('?page=2');
    // Reemplaza la entrada: «Atrás» no vuelve a la página inexistente.
    expect(seen.every((entry) => entry.action !== 'PUSH')).toBe(true);
    const nav = screen.getByRole('navigation', { name: 'Paginación' });
    expect((within(nav).getByRole('button', { name: 'Anterior' }) as HTMLButtonElement).disabled).toBe(false);
    expect(nav.textContent).toContain('3');
    expect(screen.queryByText('No hay vehículos con esos filtros.')).toBeNull();
  });

  it('sin ningún resultado con esos filtros, una página > 0 vuelve a la primera', async () => {
    stub({ total: () => 0 });
    show('/search?page=4');
    expect(await screen.findByText('No hay vehículos con esos filtros.')).toBeTruthy();
    await waitFor(() => expect(lastSearch()).toBe(''));
  });

  it('si una página en rango llega vacía (hay total), ofrece «Anterior» e «Ir a la primera página»', async () => {
    stub({ items: (page) => (page === 2 ? [] : [summary('p' + page + 'a')]) });
    show('/search?page=2');
    const empty = await screen.findByText(/Esta página no tiene vehículos/);
    const box = empty.closest('.m-empty') as HTMLElement;
    expect(screen.queryByText('No hay vehículos con esos filtros.')).toBeNull();
    expect(within(box).getByRole('button', { name: 'Anterior' })).toBeTruthy();
    fireEvent.click(within(box).getByRole('button', { name: 'Ir a la primera página' }));
    expect(await screen.findByText('Vehículo p0a')).toBeTruthy();
    expect(lastSearch()).toBe('');
  });
});

describe('F07: «Ver N vehículos» en la hoja de filtros', () => {
  const openSheet = async () => {
    fireEvent.click(await screen.findByRole('button', { name: /^Filtros/ }));
    return screen.findByRole('dialog');
  };
  const submit = (dialog: HTMLElement) => dialog.querySelector('.m-sheet__submit') as HTMLButtonElement;

  it('mientras corre la espera o la consulta dice «Actualizando resultados…», nunca el total anterior', async () => {
    let releaseFacets: (() => void) | null = null;
    stub({
      total: (params) => (params.get('q') ? 5 : TOTAL),
      facets: (params) =>
        params.get('q')
          ? new Promise<Response>((resolve) => (releaseFacets = () => resolve(json(200, facets(5)))))
          : json(200, facets(TOTAL)),
    });
    show('/search');
    const dialog = await openSheet();
    await waitFor(() => expect(submit(dialog).textContent).toBe('Ver 69 vehículos'));

    // Desde el cambio, el botón no vuelve a prometer el total de los filtros anteriores.
    const labels: string[] = [];
    const observer = new MutationObserver(() => labels.push(submit(dialog).textContent ?? ''));
    observer.observe(dialog, { childList: true, subtree: true, characterData: true });
    fireEvent.change(screen.getByLabelText('Buscar por marca, modelo o palabra', { selector: 'input' }), { target: { value: 'hilux' } });
    // Dentro de la espera de 300 ms: el filtro todavía no se envió.
    expect(submit(dialog).textContent).toBe('Actualizando resultados…');
    await waitFor(() => expect(lastSearch()).toBe('?q=hilux'));
    await waitFor(() => expect(releaseFacets).not.toBeNull());
    await act(async () => releaseFacets!());
    await waitFor(() => expect(submit(dialog).textContent).toBe('Ver 5 vehículos'));
    observer.disconnect();
    expect(labels).not.toContain('Ver 69 vehículos');
  });

  it('al confirmar aplica de inmediato los filtros pendientes (sin esperar los 300 ms) y cierra la hoja', async () => {
    stub({ total: (params) => (params.get('q') ? 5 : TOTAL) });
    show('/search');
    const dialog = await openSheet();
    await waitFor(() => expect(submit(dialog).textContent).toBe('Ver 69 vehículos'));
    fireEvent.change(screen.getByLabelText('Buscar por marca, modelo o palabra', { selector: 'input' }), { target: { value: 'hilux' } });
    fireEvent.click(submit(dialog));
    // Sin temporizadores de por medio: la URL ya lleva el filtro.
    expect(lastSearch()).toBe('?q=hilux');
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('si fallan los conteos lo dice, permite reintentar y no inventa un total', async () => {
    let fail = true;
    stub({ facets: () => (fail ? json(503, { code: 'SERVICE_UNAVAILABLE', message: 'x' }) : json(200, facets(TOTAL))) });
    show('/search');
    const dialog = await openSheet();
    const alert = await within(dialog).findByRole('alert');
    expect(alert.textContent).toContain('No pudimos actualizar los conteos de los filtros');
    // Los resultados sí cargaron: el botón usa ese total, que corresponde a los filtros vigentes.
    await waitFor(() => expect(submit(dialog).textContent).toBe('Ver 69 vehículos'));
    fail = false;
    fireEvent.click(within(alert).getByRole('button', { name: 'Reintentar' }));
    await waitFor(() => expect(within(dialog).queryByRole('alert')).toBeNull());
    expect(submit(dialog).textContent).toBe('Ver 69 vehículos');
  });
});

describe('encabezado compacto de la búsqueda en móvil', () => {
  it('conteo, orden, «Filtros (n)» y ubicación comparten el encabezado de resultados; la búsqueda sigue a la vista', async () => {
    stub();
    const { container } = show('/search');
    await screen.findByText('Vehículo p0a');
    const header = container.querySelector('.m-search-results__header') as HTMLElement;
    expect(within(header).getByRole('heading', { level: 2 }).textContent).toBe('69 vehículos');
    expect(within(header).getByRole('button', { name: 'Filtros (0)' })).toBeTruthy();
    expect(within(header).getByRole('combobox', { name: 'Ordenar por' })).toBeTruthy();
    // El texto corto es solo visual: el nombre accesible sigue diciendo para qué es.
    expect(within(header).getByRole('button', { name: 'Indique su ubicación para ver los más cercanos' })).toBeTruthy();
    expect(container.querySelector('.m-search-mobile-bar')).toBeNull();
    expect(screen.getByRole('search')).toBeTruthy();
    // Sigue abriendo la hoja de filtros.
    fireEvent.click(within(header).getByRole('button', { name: 'Filtros (0)' }));
    expect(await screen.findByRole('dialog')).toBeTruthy();
  });

  it('la tarjeta muestra el veredicto guardado de precio justo: «Precio justo» y «Bajo el mercado», nada si está sobre el mercado', async () => {
    stub({
      items: () => [
        { ...summary('justo'), fairPricePosition: 'WITHIN' },
        { ...summary('bajo'), fairPricePosition: 'BELOW' },
        { ...summary('caro'), fairPricePosition: 'ABOVE' },
      ],
    });
    show('/search');
    await screen.findByText('Vehículo justo');
    const explained = screen.getAllByTitle('Según el precio justo de Motoria: anuncios parecidos y precios de referencia');
    expect(explained.map((chip) => chip.textContent)).toEqual(['Precio justo', 'Bajo el mercado']);
  });
});

describe('chip «Dentro de mi presupuesto» (add-que-carro-me-alcanza)', () => {
  it('sin un presupuesto calculado en la pestaña no aparece', async () => {
    stub();
    show('/search');
    await screen.findByText('Vehículo p0a');
    expect(screen.queryByRole('button', { name: 'Dentro de mi presupuesto' })).toBeNull();
  });

  it('con presupuesto aplica la moneda y el tope, lo nombra en el chip del precio y al pulsarlo de nuevo lo quita', async () => {
    saveBudget({ currency: 'CRC', maxPrice: 15_000_000, downPayment: 3_000_000, termMonths: 72, monthlyPayment: 250_000 });
    stub();
    show('/search');
    const chip = await screen.findByRole('button', { name: 'Dentro de mi presupuesto' });
    expect(chip.getAttribute('aria-pressed')).toBe('false');
    fireEvent.click(chip);
    await waitFor(() => expect(lastSearch()).toContain('maxPrice=15000000'));
    expect(lastSearch()).toContain('currency=CRC');
    expect(lastSearch()).not.toContain('minPrice');
    expect(screen.getByRole('button', { name: 'Dentro de mi presupuesto' }).getAttribute('aria-pressed')).toBe('true');
    expect(screen.getByText(/Dentro de mi presupuesto · hasta/)).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'Dentro de mi presupuesto' }));
    await waitFor(() => expect(lastSearch()).not.toContain('maxPrice'));
  });
});
