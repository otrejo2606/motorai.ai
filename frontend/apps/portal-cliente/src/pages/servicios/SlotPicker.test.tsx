// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { SlotPicker } from './servicesUi';

// F16: la agenda de un servicio no puede quedar vacía y muda cuando falla la consulta de disponibilidad.

vi.mock('react-oidc-context', () => ({ useAuth: () => ({ isAuthenticated: false, user: null }) }));

beforeAll(async () => {
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken={undefined}>
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <SlotPicker serviceId="svc-1" value={null} onChange={() => undefined} />
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

describe('SlotPicker (agenda del aliado)', () => {
  it('si falla la disponibilidad avisa con role="alert", no dice «sin horas» y permite reintentar', async () => {
    let fail = true;
    const fetchMock = vi.fn(() =>
      Promise.resolve(
        fail
          ? json(503, { code: 'SERVICE_UNAVAILABLE', message: 'x' })
          : json(200, { date: '2026-12-24', slots: [{ startsAt: '2026-12-24T15:00:00Z', endsAt: '2026-12-24T18:00:00Z', remaining: 2 }] }),
      ),
    );
    vi.stubGlobal('fetch', fetchMock);
    show();

    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toContain('No pudimos cargar las horas disponibles');
    expect(screen.queryByText(/No hay horas libres/)).toBeNull();

    fail = false;
    fireEvent.click(within(alert).getByRole('button', { name: 'Reintentar' }));
    expect(await screen.findByRole('button', { name: /9:00/ })).toBeTruthy();
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('una agenda sin cupo se sigue anunciando como «sin horas», sin alerta de error', async () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(json(200, { date: '2026-12-24', slots: [] }))));
    show();
    expect(await screen.findByText(/No hay horas libres ese día/)).toBeTruthy();
    expect(screen.queryByRole('alert')).toBeNull();
  });
});
