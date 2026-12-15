// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { es } from '../../../../../packages/i18n/src/locales/es';
import { AvailabilityPage } from './AvailabilityPage';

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

function show(token = 'tok-1') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken={undefined}>
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/availability/' + token]} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
          <Routes>
            <Route path="/availability/:token" element={<AvailabilityPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

const LINK = {
  listingId: 'l-1',
  title: 'Toyota Corolla 2018',
  price: 8500000,
  currency: 'CRC',
  status: 'PUBLISHED',
  action: 'CONFIRM',
  expiresAt: '2027-01-05T00:00:00Z',
};

describe('AvailabilityPage', () => {
  it('al abrir solo hace GET; confirma con un clic', async () => {
    const fetchMock = vi.fn((_url: string, init?: RequestInit) =>
      Promise.resolve(init?.method === 'POST' ? jsonResponse(200, { listingId: 'l-1', status: 'PUBLISHED' }) : jsonResponse(200, LINK)),
    );
    vi.stubGlobal('fetch', fetchMock);
    show();
    await screen.findByText('Toyota Corolla 2018');
    // Tiempo extra por si algo intentara enviar al montar.
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 30));
    });
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(fetchMock.mock.calls[0][0]).toBe('/api/listing-availability/tok-1');
    expect(fetchMock.mock.calls[0][1]?.method).toBe('GET');

    fireEvent.click(screen.getByRole('button', { name: es.market.availabilityLink.confirm }));
    await screen.findByText(es.market.availabilityLink.done.CONFIRM);
    const post = fetchMock.mock.calls.find((call) => call[1]?.method === 'POST');
    expect(post?.[0]).toBe('/api/listing-availability/tok-1');
    expect(post?.[1]?.body).toBe('{}');
  });

  it('vendido: pregunta si fue por Motoria y envia la respuesta', async () => {
    const fetchMock = vi.fn((_url: string, init?: RequestInit) =>
      Promise.resolve(
        init?.method === 'POST'
          ? jsonResponse(200, { listingId: 'l-1', status: 'SOLD' })
          : jsonResponse(200, { ...LINK, action: 'SOLD' }),
      ),
    );
    vi.stubGlobal('fetch', fetchMock);
    show();
    fireEvent.click(await screen.findByLabelText(es.soldVia.MOTORIA));
    expect(fetchMock).toHaveBeenCalledTimes(1);
    fireEvent.click(screen.getByRole('button', { name: es.market.availabilityLink.sold }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
    expect(fetchMock.mock.calls[1][1]?.body).toBe(JSON.stringify({ soldVia: 'MOTORIA' }));
  });

  it('enlace vencido o invalido: lo explica y no ofrece acciones', async () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(jsonResponse(410, { code: 'AVAILABILITY_TOKEN_EXPIRED' }))));
    show();
    await screen.findByText(es.market.availabilityLink.expiredTitle);
    expect(screen.queryByRole('button', { name: es.market.availabilityLink.confirm })).toBeNull();
    cleanup();
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(jsonResponse(404, { code: 'AVAILABILITY_TOKEN_INVALID' }))));
    show('bad');
    await screen.findByText(es.market.availabilityLink.invalidTitle);
  });
});
