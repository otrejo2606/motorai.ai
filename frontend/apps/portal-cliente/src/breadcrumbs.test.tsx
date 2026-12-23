// @vitest-environment jsdom
import { afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { cleanup, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import i18next from 'i18next';
import { initI18n } from '@motoria/i18n';
import { BreadcrumbProvider, useBreadcrumbs } from '@motoria/ui';
import { PortalBreadcrumbs, breadcrumbJsonLd, routeCrumbs } from './breadcrumbs';
import { listingCrumbs } from './pages/listing/listingCrumbs';
import { prettyCode, searchCrumbs } from './pages/search/searchCrumbs';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

beforeEach(() => sessionStorage.clear());
afterEach(() => {
  cleanup();
  document.head.querySelectorAll('script[type="application/ld+json"]').forEach((element) => element.remove());
});

const t = i18next.t.bind(i18next);
const labels = (path: string) => routeCrumbs(path, t)?.items.map((item) => item.label) ?? null;

function ListingWithTitle() {
  useBreadcrumbs(listingCrumbs(t, 'Toyota Corolla 2019', false));
  return null;
}

function renderAt(path: string, page: JSX.Element | null = null) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <BreadcrumbProvider>
        <PortalBreadcrumbs />
        <Routes>
          <Route path="*" element={page} />
        </Routes>
      </BreadcrumbProvider>
    </MemoryRouter>,
  );
}

const jsonLd = () =>
  document.head.querySelector<HTMLScriptElement>('script[type="application/ld+json"][data-motoria-ld="breadcrumbs"]');

describe('routeCrumbs: nombres claros por sección', () => {
  it('cubre las secciones del portal con etiquetas legibles', () => {
    expect(labels('/search')).toEqual(['Comprar', 'Buscar']);
    expect(labels('/listings/abc')).toEqual(['Comprar', 'Buscar', 'Vehículo']);
    expect(labels('/accesorios/para-su-carro')).toEqual(['Accesorios y repuestos', 'Accesorios para su carro']);
    expect(labels('/mi-garaje')).toEqual(['Mi cuenta', 'Mi Garaje']);
    expect(labels('/gama-alta')).toEqual(['Comprar', 'Gama alta y colección']);
    expect(labels('/notary/cases/9')).toEqual(['Notarios', 'Expedientes', 'Expediente']);
    expect(labels('/bank/applications/3')).toEqual(['Portal del banco', 'Solicitud de crédito']);
    expect(labels('/tienda')).toEqual(['Panel de la tienda']);
  });

  it('el inicio, /callback y las rutas desconocidas no llevan migas', () => {
    expect(labels('/')).toBeNull();
    expect(labels('/callback')).toBeNull();
    expect(labels('/no-existe')).toBeNull();
  });

  it('/accesorios/pedidos y /accesorios/carrito no se confunden con una categoría', () => {
    expect(labels('/accesorios/pedidos')).toEqual(['Mi cuenta', 'Mis pedidos']);
    expect(labels('/accesorios/carrito')).toEqual(['Accesorios y repuestos', 'Carrito']);
    expect(labels('/accesorios/llantas')).toEqual(['Accesorios y repuestos', 'Categoría']);
  });
});

describe('PortalBreadcrumbs', () => {
  it('en el inicio no muestra nada ni datos estructurados', () => {
    const { container } = renderAt('/');
    expect(container.innerHTML).toBe('');
    expect(jsonLd()).toBeNull();
  });

  it('ficha: «Buscar» vuelve a la última búsqueda con sus filtros y el título real reemplaza «Vehículo»', () => {
    sessionStorage.setItem('motoria.searchReturn', JSON.stringify({ url: '/search?make=TOYOTA&maxPrice=9000000', scrollY: 640 }));
    renderAt('/listings/abc', <ListingWithTitle />);
    expect(screen.getByRole('link', { name: 'Inicio' }).getAttribute('href')).toBe('/');
    expect(screen.getByRole('link', { name: 'Buscar' }).getAttribute('href')).toBe('/search?make=TOYOTA&maxPrice=9000000');
    expect(screen.getByText('Toyota Corolla 2019').getAttribute('aria-current')).toBe('page');
  });

  it('sin búsqueda previa, «Buscar» lleva a la búsqueda vacía y mientras carga se ve «Vehículo»', () => {
    renderAt('/listings/abc');
    expect(screen.getByRole('link', { name: 'Buscar' }).getAttribute('href')).toBe('/search');
    expect(screen.getByText('Vehículo').getAttribute('aria-current')).toBe('page');
  });

  it('página pública indexable: BreadcrumbList con URL absolutas, sin el rótulo «Comprar»', () => {
    renderAt('/listings/abc', <ListingWithTitle />);
    const data = JSON.parse(jsonLd()?.textContent ?? '{}');
    expect(data['@type']).toBe('BreadcrumbList');
    expect(data.itemListElement.map((item: { name: string }) => item.name)).toEqual(['Inicio', 'Buscar', 'Toyota Corolla 2019']);
    expect(data.itemListElement[2]).toEqual({
      '@type': 'ListItem',
      position: 3,
      name: 'Toyota Corolla 2019',
      item: window.location.origin + '/listings/abc',
    });
  });

  it('área privada (Mi cuenta): migas visibles, sin datos estructurados', () => {
    renderAt('/favorites');
    expect(screen.getByText('Favoritos').getAttribute('aria-current')).toBe('page');
    expect(jsonLd()).toBeNull();
  });
});

describe('breadcrumbJsonLd', () => {
  it('quita los rótulos sin enlace, numera desde 1 y no deja que un texto cierre la etiqueta', () => {
    const data = breadcrumbJsonLd(
      [{ label: 'Inicio', to: '/' }, { label: 'Comprar' }, { label: 'Accesorios', to: '/accesorios#x' }, { label: 'Aro </script>' }],
      'https://motoriacr.com',
      '/accesorios/aros',
    );
    expect(data.itemListElement).toEqual([
      { '@type': 'ListItem', position: 1, name: 'Inicio', item: 'https://motoriacr.com/' },
      { '@type': 'ListItem', position: 2, name: 'Accesorios', item: 'https://motoriacr.com/accesorios' },
      { '@type': 'ListItem', position: 3, name: 'Aro </script>', item: 'https://motoriacr.com/accesorios/aros' },
    ]);
  });
});

describe('searchCrumbs: búsqueda por sección, marca, modelo o provincia', () => {
  const empty = { category: null, makes: [], catalogModels: [], provinces: [] };
  const facets = {
    makes: [{ code: 'TOYOTA', name: 'Toyota', count: 3, inCatalog: true }],
    catalogModels: [{ code: 'TOYOTA.COROLLA', name: 'Corolla', count: 2, inCatalog: true }],
  };
  const names = (override: ReturnType<typeof searchCrumbs>) => override?.items?.map((item) => [item.label, item.to ?? null]);

  it('sin acotar deja la ruta por defecto', () => {
    expect(searchCrumbs(t, empty, undefined)).toBeNull();
  });

  it('marca y modelo: Comprar › Buscar › Toyota › Corolla', () => {
    expect(names(searchCrumbs(t, { ...empty, makes: ['TOYOTA'], catalogModels: ['TOYOTA.COROLLA'] }, facets as never))).toEqual([
      ['Comprar', null],
      ['Buscar', '/search'],
      ['Toyota', '/search?make=TOYOTA'],
      ['Corolla', null],
    ]);
  });

  it('sección y provincia; sin facetas usa el código legible', () => {
    expect(names(searchCrumbs(t, { ...empty, category: 'MOTORCYCLE' as never }, undefined))).toEqual([
      ['Comprar', null],
      ['Buscar', '/search'],
      ['Motos', null],
    ]);
    expect(names(searchCrumbs(t, { ...empty, provinces: ['HEREDIA' as never] }, undefined))?.at(-1)).toEqual(['Heredia', null]);
    expect(prettyCode('LAND-ROVER')).toBe('Land Rover');
  });
});
