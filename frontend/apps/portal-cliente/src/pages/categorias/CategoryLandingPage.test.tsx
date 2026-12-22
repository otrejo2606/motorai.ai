// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import i18next from 'i18next';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { BreadcrumbProvider } from '@motoria/ui';
import { PortalBreadcrumbs, routeCrumbs } from '../../breadcrumbs';
import { parseSearch } from '../search/searchState';
import { CategoryLandingPage } from './CategoryLandingPage';
import { LANDINGS, LANDING_SLUGS, landingSearchHref, type LandingSlug } from './categoryLandings';

vi.mock('react-oidc-context', () => ({ useAuth: () => ({ isAuthenticated: false, user: null, signinRedirect: vi.fn() }) }));

beforeAll(async () => {
  localStorage.clear();
  window.scrollTo = vi.fn() as unknown as typeof window.scrollTo;
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  document.head.querySelectorAll('script[type="application/ld+json"]').forEach((element) => element.remove());
});

const t = i18next.t.bind(i18next);

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

const facet = (pairs: Record<string, number>) => Object.entries(pairs).map(([value, count]) => ({ value, count }));

const FACETS = {
  total: 24,
  brands: facet({ Kawasaki: 10, Ducati: 8, Yamaha: 6, Honda: 0 }),
  models: [],
  provinces: [],
  fuels: [],
  transmissions: [],
  drivetrains: [],
  bodyTypes: facet({ SPORT_BIKE: 12, NAKED: 5, DUAL_SPORT: 3, ENDURO: 1, TOURING: 2, SCOOTER: 1 }),
  usages: [],
  cargoBodyTypes: [],
  exteriorColors: [],
  conditions: [],
  plateLastDigits: [],
  flags: { taxPaid: 0, inspectionCurrent: 0, singleOwner: 0, acceptsTradeIn: 0, negotiable: 0, certified: 24, notarialTransfer: 0 },
  prices: [],
  year: { min: null, max: null },
  mileage: { min: null, max: null },
  displacement: { min: 125, max: 1200 },
  certificationLevels: facet({ AI_INSPECTED: 8, PARTNER_INSPECTED: 3, MOTORIA_CERTIFIED: 1 }),
  makes: [
    { code: 'KAWASAKI', name: 'Kawasaki', parentCode: null, count: 10, inCatalog: true },
    { code: 'SUZUKI', name: 'Suzuki', parentCode: null, count: 0, inCatalog: true },
  ],
  catalogModels: [],
  versions: [],
};

function stub(items: unknown[] = []) {
  const fetchMock = vi.fn((url: string) => {
    if (url.includes('/listings/facets')) return Promise.resolve(json(200, FACETS));
    if (url.includes('/listings')) return Promise.resolve(json(200, { items, total: items.length, page: 0, size: 4 }));
    return Promise.resolve(json(404, { code: 'NOT_FOUND', message: 'x' }));
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function Where() {
  const location = useLocation();
  return <output data-testid="where">{location.pathname + location.search}</output>;
}

function show(slug: LandingSlug) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken={undefined}>
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/' + slug]}>
          <BreadcrumbProvider>
            <PortalBreadcrumbs />
            <Routes>
              <Route path={'/' + slug} element={<CategoryLandingPage slug={slug} />} />
              <Route path="*" element={<Where />} />
            </Routes>
          </BreadcrumbProvider>
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

/** Filtros de un enlace a /search, leídos con el mismo lector que la página de búsqueda. */
function searchOf(href: string) {
  const [path, query = ''] = href.split('?');
  expect(path).toBe('/search');
  return parseSearch(new URLSearchParams(query), 'CRC');
}

describe('Portadas por categoría', () => {
  it('cada enlace de cada portada lleva a /search con los filtros de la categoría', () => {
    for (const slug of LANDING_SLUGS) {
      const landing = LANDINGS[slug];
      const base = searchOf(landingSearchHref(landing, {}, 'CRC'));
      for (const [key, value] of Object.entries(landing.base)) {
        expect(base[key as keyof typeof base]).toEqual(value);
      }
      for (const entry of [...landing.subtypes, ...landing.chips]) {
        const state = searchOf(landingSearchHref(landing, entry.patch, 'CRC'));
        for (const [key, value] of Object.entries({ ...landing.base, ...entry.patch })) {
          expect(state[key as keyof typeof state]).toEqual(value);
        }
      }
    }
  });

  it('usa filtros reales de la búsqueda: sección, carrocería, combustible, tracción y cilindrada', () => {
    expect(landingSearchHref(LANDINGS.motos, {}, 'CRC')).toBe('/search?category=MOTORCYCLE');
    expect(landingSearchHref(LANDINGS.cuadraciclos, {}, 'CRC')).toBe('/search?category=ATV');
    expect(landingSearchHref(LANDINGS['casas-rodantes'], {}, 'CRC')).toBe('/search?category=RV');
    expect(landingSearchHref(LANDINGS.comerciales, {}, 'CRC')).toBe('/search?bodyType=TRUCK&bodyType=MICROBUS&bodyType=VAN&bodyType=PICKUP');
    expect(landingSearchHref(LANDINGS.electricos, {}, 'CRC')).toBe('/search?fuel=ELECTRIC&fuel=PLUG_IN_HYBRID&fuel=HYBRID');
    expect(landingSearchHref(LANDINGS['suv-4x4'], { drivetrains: ['FOUR_WD'] }, 'CRC')).toBe('/search?drivetrain=FOUR_WD&bodyType=SUV');
    expect(landingSearchHref(LANDINGS.motos, LANDINGS.motos.chips[0].patch, 'CRC')).toBe(
      '/search?category=MOTORCYCLE&bodyType=SPORT_BIKE&minDisplacement=1000',
    );
  });

  it('migas Inicio › Comprar › Motos en cada portada', () => {
    expect(routeCrumbs('/motos', t)?.items.map((item) => item.label)).toEqual(['Comprar', 'Motos']);
    expect(routeCrumbs('/suv-4x4', t)?.items.map((item) => item.label)).toEqual(['Comprar', 'SUV y 4x4']);
    expect(routeCrumbs('/casas-rodantes', t)?.seo).toBe(true);
  });

  it('muestra el hero, las cifras reales de las facetas, los subtipos y las demás portadas', async () => {
    stub();
    show('motos');
    const nav = screen.getByRole('navigation', { name: /migas|breadcrumb|ruta/i });
    expect(within(nav).getByText('Inicio')).toBeTruthy();
    expect(within(nav).getByText('Comprar')).toBeTruthy();
    expect(within(nav).getByText('Motos')).toBeTruthy();
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Más caballos. Cero sorpresas.');
    const stats = screen.getByLabelText('Cifras de Motos en Motoria');
    await waitFor(() => expect(within(stats).getByText('24')).toBeTruthy());
    expect(within(stats).getByText('8')).toBeTruthy();
    expect(within(stats).getByText('3')).toBeTruthy();
    const types = screen.getByRole('list', { name: 'Tipos de Motos' });
    expect(within(types).getByText(/Supersport y superbike · 12 en venta/)).toBeTruthy();
    expect(within(types).getByText(/Calle, lastre y enduro · 4 en venta/)).toBeTruthy();
    expect(within(types).getByRole('link', { name: /Naked/ }).getAttribute('href')).toBe('/search?category=MOTORCYCLE&bodyType=NAKED');
    expect(screen.getByRole('link', { name: 'Superbike 1000 cc+' }).getAttribute('href')).toBe(
      '/search?category=MOTORCYCLE&bodyType=SPORT_BIKE&minDisplacement=1000',
    );
    const others = screen.getByRole('heading', { name: 'Explore otras categorías' }).closest('section') as HTMLElement;
    const hrefs = within(others).getAllByRole('link').map((link) => link.getAttribute('href'));
    expect(hrefs).toContain('/comerciales');
    expect(hrefs).toContain('/gama-alta');
    expect(hrefs).not.toContain('/motos');
    expect(screen.getByText('Todavía no hay anuncios publicados en esta categoría.')).toBeTruthy();
    expect(document.title).toContain('Motos en venta en Costa Rica');
    const credit = screen.getAllByRole('link', { name: /Foto: Steffen Prößdorf · Wikimedia Commons · CC BY-SA 4.0/ })[0];
    expect(credit.getAttribute('href')).toContain('commons.wikimedia.org/wiki/File:');
  });

  it('el buscador de la portada lleva a /search con la categoría, el tipo, la cilindrada y el precio', async () => {
    stub();
    show('motos');
    const form = screen.getByRole('search', { name: 'Buscar en Motos' });
    fireEvent.change(within(form).getByLabelText('Tipo'), { target: { value: 'sport' } });
    fireEvent.change(within(form).getByLabelText('Cilindrada'), { target: { value: '600' } });
    fireEvent.change(within(form).getByLabelText('Precio hasta'), { target: { value: '10000000' } });
    fireEvent.click(within(form).getByRole('button', { name: /Buscar/ }));
    const where = await screen.findByTestId('where');
    const state = searchOf(where.textContent ?? '');
    expect(state.category).toBe('MOTORCYCLE');
    expect(state.bodyTypes).toEqual(['SPORT_BIKE']);
    expect(state.minDisplacement).toBe(600);
    expect(state.maxPrice).toBe(10000000);
  });

  it('la marca del buscador sale de las facetas con anuncios', async () => {
    stub();
    show('electricos');
    const form = screen.getByRole('search', { name: 'Buscar en Eléctricos e híbridos' });
    const select = within(form).getByLabelText('Marca') as HTMLSelectElement;
    await waitFor(() => expect(select.options.length).toBe(2));
    fireEvent.change(select, { target: { value: 'KAWASAKI' } });
    fireEvent.click(within(form).getByRole('button', { name: /Buscar/ }));
    const state = searchOf((await screen.findByTestId('where')).textContent ?? '');
    expect(state.fuels).toEqual(['ELECTRIC', 'PLUG_IN_HYBRID', 'HYBRID']);
    expect(state.makes).toEqual(['KAWASAKI']);
  });
});
