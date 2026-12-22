// @vitest-environment jsdom
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { Link, MemoryRouter, Route, Routes, useNavigate } from 'react-router-dom';
import { initI18n } from '@motoria/i18n';
import { AppShell } from './layout';
import { AdminShell, type AdminNavGroup } from './adminShell';
import {
  BreadcrumbProvider,
  Breadcrumbs,
  applyBreadcrumbOverride,
  useBreadcrumbOverride,
  useBreadcrumbs,
  type BreadcrumbOverride,
} from './navigation';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

let scrollTo: ReturnType<typeof vi.fn>;
beforeEach(() => {
  scrollTo = vi.fn();
  window.scrollTo = scrollTo as unknown as typeof window.scrollTo;
});
afterEach(() => cleanup());

function Pages() {
  const navigate = useNavigate();
  return (
    <>
      <Link to="/b">a b</Link>
      <Link to="/a?filtro=1">filtro</Link>
      <Link to="/b#detalle">ancla</Link>
      <button type="button" onClick={() => navigate(-1)}>
        atrás
      </button>
      <Routes>
        <Route path="/a" element={<p>página a</p>} />
        <Route
          path="/b"
          element={
            <div>
              <p>página b</p>
              <h2 id="detalle">Detalle</h2>
            </div>
          }
        />
      </Routes>
    </>
  );
}

function renderShell(path = '/a') {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <AppShell brand="Motoria" nav={[]}>
        <Pages />
      </AppShell>
    </MemoryRouter>,
  );
}

describe('ScrollToTopOnNavigate: cada cambio de sección empieza arriba', () => {
  it('al entrar no mueve nada; al cambiar de ruta va arriba sin animación y el foco pasa al contenido', () => {
    renderShell();
    expect(scrollTo).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('link', { name: 'a b' }));
    expect(screen.getByText('página b')).toBeTruthy();
    expect(scrollTo).toHaveBeenCalledWith({ top: 0, left: 0, behavior: 'instant' });
    expect(document.activeElement).toBe(document.getElementById('main'));
  });

  it('solo cambiar parámetros de la misma ruta (filtros, ?v=, pestañas) no salta arriba ni mueve el foco', () => {
    renderShell();
    const link = screen.getByRole('link', { name: 'filtro' });
    link.focus();
    fireEvent.click(link);
    expect(scrollTo).not.toHaveBeenCalled();
    expect(document.activeElement).toBe(link);
  });

  it('Atrás del navegador (POP) también lleva arriba', () => {
    renderShell();
    fireEvent.click(screen.getByRole('link', { name: 'a b' }));
    scrollTo.mockClear();
    fireEvent.click(screen.getByRole('button', { name: 'atrás' }));
    expect(screen.getByText('página a')).toBeTruthy();
    expect(scrollTo).toHaveBeenCalledWith({ top: 0, left: 0, behavior: 'instant' });
  });

  it('un enlace con #ancla a otra ruta va al ancla', () => {
    const scrollIntoView = vi.fn();
    Element.prototype.scrollIntoView = scrollIntoView;
    renderShell();
    fireEvent.click(screen.getByRole('link', { name: 'ancla' }));
    expect(scrollIntoView).toHaveBeenCalledWith({ block: 'start' });
  });

  it('el navegador no repone la posición por su cuenta', () => {
    // jsdom no tiene history.scrollRestoration: se simula el valor por defecto de los navegadores.
    Object.defineProperty(window.history, 'scrollRestoration', { value: 'auto', writable: true, configurable: true });
    renderShell();
    expect(window.history.scrollRestoration).toBe('manual');
  });
});

describe('Breadcrumbs: migas accesibles', () => {
  it('nav «Ruta de navegación», lista ordenada, actual con aria-current y separadores decorativos', () => {
    const { container } = render(
      <MemoryRouter>
        <Breadcrumbs
          items={[
            { label: 'Inicio', to: '/' },
            { label: 'Comprar' },
            { label: 'Buscar', to: '/search?make=TOYOTA' },
            { label: 'Toyota Corolla 2019' },
          ]}
        />
      </MemoryRouter>,
    );
    const nav = screen.getByRole('navigation', { name: 'Ruta de navegación' });
    expect(nav.querySelector('ol')).toBeTruthy();
    expect(screen.getAllByRole('listitem')).toHaveLength(4);
    expect(screen.getByRole('link', { name: 'Inicio' }).getAttribute('href')).toBe('/');
    expect(screen.getByRole('link', { name: 'Buscar' }).getAttribute('href')).toBe('/search?make=TOYOTA');
    // «Comprar» agrupa: es texto, no enlace. La página actual tampoco es enlace.
    expect(screen.queryByRole('link', { name: 'Comprar' })).toBeNull();
    const current = screen.getByText('Toyota Corolla 2019');
    expect(current.getAttribute('aria-current')).toBe('page');
    expect(current.closest('a')).toBeNull();
    const separators = container.querySelectorAll('.m-crumbs__sep');
    expect(separators).toHaveLength(3);
    separators.forEach((separator) => expect(separator.getAttribute('aria-hidden')).toBe('true'));
    // En móvil se ve solo «‹ Buscar»: el último paso con enlace.
    expect(container.querySelector('.m-crumbs__item--parent')?.textContent).toContain('Buscar');
  });

  it('con un solo paso no muestra nada', () => {
    const { container } = render(
      <MemoryRouter>
        <Breadcrumbs items={[{ label: 'Inicio', to: '/' }]} />
      </MemoryRouter>,
    );
    expect(container.innerHTML).toBe('');
  });

  it('applyBreadcrumbOverride: `current` cambia solo el nombre final; `items` reemplaza la ruta', () => {
    const base = [{ label: 'Comprar' }, { label: 'Vehículo' }];
    expect(applyBreadcrumbOverride(base, null)).toEqual(base);
    expect(applyBreadcrumbOverride(base, { current: 'Toyota Corolla 2019' })).toEqual([
      { label: 'Comprar' },
      { label: 'Toyota Corolla 2019' },
    ]);
    expect(applyBreadcrumbOverride(base, { items: [{ label: 'Colección', to: '/x' }, { label: 'Jaguar' }] })).toEqual([
      { label: 'Colección', to: '/x' },
      { label: 'Jaguar' },
    ]);
  });
});

function Detail({ override }: { override: BreadcrumbOverride | null }) {
  useBreadcrumbs(override);
  return <p>detalle</p>;
}

function Shown() {
  const override = useBreadcrumbOverride();
  return <output>{override?.current ?? 'genérico'}</output>;
}

describe('useBreadcrumbs: la página pone su título real', () => {
  it('mientras carga queda la etiqueta genérica; al cargar, el título; al salir de la página se descarta', () => {
    const view = render(
      <MemoryRouter initialEntries={['/listings/1']}>
        <BreadcrumbProvider>
          <Shown />
          <Routes>
            <Route path="/listings/:id" element={<Detail override={null} />} />
          </Routes>
        </BreadcrumbProvider>
      </MemoryRouter>,
    );
    expect(screen.getByRole('status').textContent).toBe('genérico');
    view.rerender(
      <MemoryRouter initialEntries={['/listings/1']}>
        <BreadcrumbProvider>
          <Shown />
          <Routes>
            <Route path="/listings/:id" element={<Detail override={{ current: 'Toyota Corolla 2019' }} />} />
          </Routes>
        </BreadcrumbProvider>
      </MemoryRouter>,
    );
    expect(screen.getByRole('status').textContent).toBe('Toyota Corolla 2019');
  });

  it('sin proveedor no falla', () => {
    render(
      <MemoryRouter>
        <Detail override={{ current: 'x' }} />
      </MemoryRouter>,
    );
    expect(screen.getByText('detalle')).toBeTruthy();
  });
});

const groups: AdminNavGroup[] = [
  { id: 'ops', label: 'Operación', items: [{ to: '/listings', label: 'Anuncios', icon: 'listings' }] },
];

function AdminDetail() {
  useBreadcrumbs({ current: 'Toyota Hilux 2020' });
  return <p>revisión</p>;
}

describe('AdminShell: migas en el detalle anidado', () => {
  it('la lista muestra solo la sección; el detalle, «Anuncios › título» con enlace de vuelta', async () => {
    render(
      <MemoryRouter initialEntries={['/listings']}>
        <AdminShell brand="Motoria Backoffice" groups={groups}>
          <Routes>
            <Route path="/listings" element={<Link to="/listings/7">abrir</Link>} />
            <Route path="/listings/:id" element={<AdminDetail />} />
          </Routes>
        </AdminShell>
      </MemoryRouter>,
    );
    expect(screen.queryByRole('navigation', { name: 'Ruta de navegación' })).toBeNull();
    await act(async () => {
      fireEvent.click(screen.getByRole('link', { name: 'abrir' }));
    });
    const nav = screen.getByRole('navigation', { name: 'Ruta de navegación' });
    expect(nav.querySelector('a')?.getAttribute('href')).toBe('/listings');
    expect(screen.getByText('Toyota Hilux 2020').getAttribute('aria-current')).toBe('page');
  });
});
