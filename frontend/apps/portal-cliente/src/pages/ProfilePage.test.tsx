// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { Link, MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { es } from '../../../../packages/i18n/src/locales/es';
import { ProfilePage } from './ProfilePage';

// F12: el perfil perdía la edición al navegar (cabecera o Atrás) sin advertencia.

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

const PROFILE = {
  id: 'u-1',
  fullName: 'Ana Rojas',
  idType: 'NATIONAL_ID',
  idNumberLast4: '0123',
  phone: '8888-0000',
  countryCode: 'CR',
  identityLevel: 'LEVEL_2',
};

type Call = { url: string; method: string; body: unknown };

function stubApi(putStatus: () => number = () => 200) {
  const calls: Call[] = [];
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET';
    const body = init?.body ? JSON.parse(String(init.body)) : undefined;
    calls.push({ url, method, body });
    if (url.includes('/me/profile')) {
      if (method === 'GET') return Promise.resolve(jsonResponse(200, PROFILE));
      const status = putStatus();
      return Promise.resolve(
        status === 200
          ? jsonResponse(200, { ...PROFILE, ...(body as object) })
          : jsonResponse(status, { code: 'SERVICE_UNAVAILABLE', message: 'x' }),
      );
    }
    return Promise.resolve(jsonResponse(404, { code: 'NOT_FOUND', message: 'x' }));
  });
  vi.stubGlobal('fetch', fetchMock);
  return calls;
}

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken="token">
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/profile']}>
          <nav>
            <Link to="/servicios">Servicios</Link>
          </nav>
          <Routes>
            <Route path="/profile" element={<ProfilePage />} />
            <Route path="/servicios" element={<p>Página de servicios</p>} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

async function editName(value: string) {
  const name = (await screen.findByLabelText(new RegExp(es.profile.fullName))) as HTMLInputElement;
  await waitFor(() => expect(name.value).toBe('Ana Rojas'));
  fireEvent.change(name, { target: { value } });
  return name;
}

const puts = (calls: Call[]) => calls.filter((call) => call.method !== 'GET' && call.url.includes('/me/profile'));

describe('ProfilePage: cambios sin guardar (F12)', () => {
  it('sin cambios, navegar no pregunta', async () => {
    stubApi();
    show();
    await screen.findByLabelText(new RegExp(es.profile.fullName));
    fireEvent.click(screen.getByRole('link', { name: 'Servicios' }));
    expect(screen.getByText('Página de servicios')).toBeTruthy();
  });

  it('con una edición, un enlace de la cabecera abre el diálogo y «Seguir editando» la conserva', async () => {
    const calls = stubApi();
    show();
    const name = await editName('Ana Rojas Mora');
    expect(await screen.findByText(es.unsaved.status.dirty)).toBeTruthy();

    fireEvent.click(screen.getByRole('link', { name: 'Servicios' }));
    expect(screen.getByRole('dialog', { name: es.unsaved.dialogTitle })).toBeTruthy();
    expect(screen.queryByText('Página de servicios')).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: es.unsaved.keepEditing }));
    expect(name.value).toBe('Ana Rojas Mora');
    expect(puts(calls)).toHaveLength(0);
  });

  it('«Guardar y salir» guarda en el servidor y después navega', async () => {
    const calls = stubApi();
    show();
    await editName('Ana Rojas Mora');
    fireEvent.click(screen.getByRole('link', { name: 'Servicios' }));
    fireEvent.click(screen.getByRole('button', { name: es.unsaved.save }));
    expect(await screen.findByText('Página de servicios')).toBeTruthy();
    expect(puts(calls)).toHaveLength(1);
    expect(puts(calls)[0].body).toMatchObject({ fullName: 'Ana Rojas Mora' });
  });

  it('si el guardado falla por la red, se queda en el perfil con el borrador y el error', async () => {
    const calls = stubApi(() => 503);
    show();
    const name = await editName('Ana Rojas Mora');
    fireEvent.click(screen.getByRole('link', { name: 'Servicios' }));
    fireEvent.click(screen.getByRole('button', { name: es.unsaved.save }));
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(puts(calls)).toHaveLength(1);
    expect(screen.queryByText('Página de servicios')).toBeNull();
    expect(name.value).toBe('Ana Rojas Mora');
    expect(screen.getByText(es.unsaved.status.dirty)).toBeTruthy();
  });

  it('guardar con el botón deja el estado «Guardado» y ya no pregunta al salir', async () => {
    stubApi();
    show();
    await editName('Ana Rojas Mora');
    fireEvent.click(screen.getByRole('button', { name: es.common.save }));
    expect(await screen.findByText(es.unsaved.status.saved)).toBeTruthy();
    fireEvent.click(screen.getByRole('link', { name: 'Servicios' }));
    expect(screen.getByText('Página de servicios')).toBeTruthy();
  });
});
