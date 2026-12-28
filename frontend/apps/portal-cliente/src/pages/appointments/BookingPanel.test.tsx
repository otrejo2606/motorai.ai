// @vitest-environment jsdom
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider, type ListingDetail } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { es } from '../../../../../packages/i18n/src/locales/es';
import { BookingPanel } from './BookingPanel';

// add-disponibilidad-publica-precio-tarjeta: el bloque de citas se ve de una vez, tambien sin sesion.
const auth = {
  isAuthenticated: false,
  user: null as null | { access_token: string; profile: { sub: string } },
  signinRedirect: vi.fn(() => Promise.resolve()),
};
vi.mock('react-oidc-context', () => ({ useAuth: () => auth }));

const LISTING = { id: 'listing-1', sellerId: 'seller-1' } as unknown as ListingDetail;
const PENDING_KEY = 'motoria.booking.listing-1';
const SLOT = '2026-12-30T15:00:00Z';

const POINTS = [
  { id: 'point-1', name: 'Punto Escazú', province: 'SAN_JOSE', canton: 'Escazú', address: 'Frente al parque', openingHours: [], active: true, updatedAt: null },
  { id: 'point-2', name: 'Punto Heredia', province: 'HEREDIA', canton: 'Heredia', address: 'Centro', openingHours: [], active: true, updatedAt: null },
];

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function stub(slots: { startsAt: string; endsAt: string }[] = [{ startsAt: SLOT, endsAt: '2026-12-30T15:30:00Z' }]) {
  const fetchMock = vi.fn((url: string) => {
    if (url.includes('/safe-points')) return Promise.resolve(json(200, POINTS));
    if (url.includes('/appointments/listings/listing-1/slots')) {
      const pointId = url.includes('point-2') ? 'point-2' : 'point-1';
      return Promise.resolve(
        json(200, {
          listingId: 'listing-1',
          safePointId: pointId,
          zone: 'America/Costa_Rica',
          slotMinutes: 30,
          slots,
        }),
      );
    }
    return Promise.resolve(json(404, { code: 'NOT_FOUND', message: 'x' }));
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <ApiProvider baseUrl="/api" accessToken={auth.user?.access_token}>
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/listings/listing-1']}>
          <BookingPanel listing={LISTING} />
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

function radio(container: HTMLElement, value: string): HTMLInputElement {
  const input = container.querySelector<HTMLInputElement>('input[value="' + value + '"]');
  if (!input) throw new Error('No radio ' + value);
  return input;
}

beforeAll(async () => {
  await initI18n('es').changeLanguage('es');
});

beforeEach(() => {
  sessionStorage.clear();
  auth.isAuthenticated = false;
  auth.user = null;
  auth.signinRedirect.mockClear();
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe('BookingPanel', () => {
  it('muestra el bloque sin sesion, con el primer punto elegido y sus horas libres', async () => {
    const fetchMock = stub();
    const { container } = show();

    expect(screen.getByRole('heading', { name: es.appointments.booking.title })).toBeTruthy();
    await waitFor(() => expect(radio(container, 'point-1').checked).toBe(true));
    await waitFor(() => expect(radio(container, SLOT)).toBeTruthy());
    expect(radio(container, 'point-2').checked).toBe(false);
    // Las lecturas publicas van sin token.
    for (const call of fetchMock.mock.calls) {
      const init = (call as unknown[])[1] as RequestInit | undefined;
      const headers = (init?.headers ?? {}) as Record<string, string>;
      expect(headers['Authorization']).toBeUndefined();
    }
  });

  it('sin sesion guarda el punto y la hora y pide iniciar sesion para confirmar', async () => {
    stub();
    const { container } = show();
    await waitFor(() => expect(radio(container, SLOT)).toBeTruthy());

    const submit = screen.getByRole('button', { name: es.appointments.booking.signInToConfirm });
    expect((submit as HTMLButtonElement).disabled).toBe(true);
    fireEvent.click(radio(container, SLOT));
    expect((submit as HTMLButtonElement).disabled).toBe(false);
    fireEvent.click(submit);

    expect(auth.signinRedirect).toHaveBeenCalledTimes(1);
    expect(JSON.parse(sessionStorage.getItem(PENDING_KEY) ?? 'null')).toEqual({ pointId: 'point-1', startsAt: SLOT });
  });

  it('con sesion restaura la eleccion guardada y la borra', async () => {
    auth.isAuthenticated = true;
    auth.user = { access_token: 'token', profile: { sub: 'buyer-1' } };
    sessionStorage.setItem(PENDING_KEY, JSON.stringify({ pointId: 'point-2', startsAt: SLOT }));
    stub();
    const { container } = show();

    await waitFor(() => expect(radio(container, 'point-2').checked).toBe(true));
    await waitFor(() => expect(radio(container, SLOT).checked).toBe(true));
    expect(sessionStorage.getItem(PENDING_KEY)).toBeNull();
    expect(screen.getByRole('button', { name: es.appointments.booking.submit })).toBeTruthy();
  });

  it('elige el dia en la tira y muestra solo las horas de ese dia, por parte del dia', async () => {
    // 15:00 UTC = 9:00 en Costa Rica (mañana); 21:00 UTC del dia siguiente = 15:00 (tarde).
    const NEXT_DAY = '2026-12-31T21:00:00Z';
    stub([
      { startsAt: SLOT, endsAt: '2026-12-30T15:30:00Z' },
      { startsAt: NEXT_DAY, endsAt: '2026-12-31T21:30:00Z' },
    ]);
    const { container } = show();

    await waitFor(() => expect(radio(container, '2026-12-30').checked).toBe(true));
    expect(radio(container, SLOT)).toBeTruthy();
    expect(container.querySelector('input[value="' + NEXT_DAY + '"]')).toBeNull();
    expect(screen.getByText(es.appointments.booking.period.morning)).toBeTruthy();

    fireEvent.click(radio(container, '2026-12-31'));

    expect(radio(container, '2026-12-31').checked).toBe(true);
    expect(radio(container, NEXT_DAY)).toBeTruthy();
    expect(container.querySelector('input[value="' + SLOT + '"]')).toBeNull();
    expect(screen.getByText(es.appointments.booking.period.afternoon)).toBeTruthy();
    expect(screen.queryByText(es.appointments.booking.period.morning)).toBeNull();
  });

  it('el anuncio propio no muestra el bloque', () => {
    auth.isAuthenticated = true;
    auth.user = { access_token: 'token', profile: { sub: 'seller-1' } };
    stub();
    show();
    expect(screen.getByText(es.appointments.booking.ownListing)).toBeTruthy();
    expect(screen.queryByRole('heading', { name: es.appointments.booking.title })).toBeNull();
  });
});
