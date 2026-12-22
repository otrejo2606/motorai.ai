// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { initI18n } from '@motoria/i18n';
import { AppShell, Wordmark, type NavItem } from './layout';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => cleanup());

const nav: NavItem[] = [
  {
    to: '/search',
    label: 'Comprar',
    children: [
      { to: '/search', label: 'Todos los vehículos', end: true },
      { to: '/search?category=MOTORCYCLE', label: 'Motos' },
    ],
  },
  { to: '/sell', label: 'Vender' },
];

function renderShell(path = '/') {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <AppShell brand="motoria" nav={nav} accountNav={[{ to: '/favorites', label: 'Favoritos', group: 'Compras' }]}>
        <p>contenido</p>
      </AppShell>
    </MemoryRouter>,
  );
}

describe('AppShell: menú principal de una línea', () => {
  it('«Comprar» abre su submenú con aria-expanded y Esc lo cierra devolviendo el foco', () => {
    renderShell();
    const buy = screen.getByRole('button', { name: 'Comprar' });
    expect(buy.getAttribute('aria-expanded')).toBe('false');
    fireEvent.click(buy);
    expect(buy.getAttribute('aria-expanded')).toBe('true');
    expect(screen.getByRole('link', { name: 'Motos' })).toBeTruthy();
    fireEvent.keyDown(document, { key: 'Escape' });
    expect(buy.getAttribute('aria-expanded')).toBe('false');
    expect(document.activeElement).toBe(buy);
  });

  it('el hijo más específico queda activo: /search?category=MOTORCYCLE marca Motos, no Todos', () => {
    renderShell('/search?category=MOTORCYCLE');
    fireEvent.click(screen.getByRole('button', { name: 'Comprar' }));
    expect(screen.getByRole('link', { name: 'Motos' }).getAttribute('aria-current')).toBe('page');
    expect(screen.getByRole('link', { name: 'Todos los vehículos' }).getAttribute('aria-current')).toBeNull();
  });

  it('el menú de la cuenta se abre con el botón y se cierra con Esc y con un clic fuera', () => {
    renderShell();
    const account = screen.getByRole('button', { name: 'Mi cuenta' });
    fireEvent.click(account);
    expect(account.getAttribute('aria-expanded')).toBe('true');
    fireEvent.keyDown(document, { key: 'Escape' });
    expect(account.getAttribute('aria-expanded')).toBe('false');
    fireEvent.click(account);
    fireEvent.pointerDown(screen.getByText('contenido'));
    expect(account.getAttribute('aria-expanded')).toBe('false');
  });
});

describe('Wordmark: «motor» + «ia» destacado', () => {
  it('la cabecera dibuja «ia» aparte y el enlace se sigue leyendo «Motoria»', () => {
    render(
      <MemoryRouter>
        <AppShell brand="Motoria" nav={nav}>
          <p>contenido</p>
        </AppShell>
      </MemoryRouter>,
    );
    const brand = document.querySelector('.m-header__brand') as HTMLElement;
    expect(brand.textContent).toBe('Motoria');
    expect(brand.querySelector('.m-wordmark__ia')?.textContent).toBe('ia');
  });

  it('con sufijo («Motoria Backoffice») destaca solo «ia»; otro nombre queda igual', () => {
    const { container, rerender } = render(<Wordmark name="Motoria Backoffice" />);
    expect(container.textContent).toBe('Motoria Backoffice');
    expect(container.querySelector('.m-wordmark__ia')?.textContent).toBe('ia');
    rerender(<Wordmark name="Otra marca" />);
    expect(container.querySelector('.m-wordmark__ia')).toBeNull();
  });
});
