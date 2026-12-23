// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider, type WeeklyWindow } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { SaleStep, dayProblem, slotsFrom, windowsFrom } from './SaleStep';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const LISTING_ID = '22222222-2222-4222-8222-000000000001';
const LISTING = {
  id: LISTING_ID,
  status: 'DRAFT',
  title: 'Toyota Corolla 2018',
  includesNotarialTransfer: false,
  transferCostPayer: null,
  modelYear: 2018,
  photos: [],
};
const MONDAY_SPLIT: WeeklyWindow[] = [
  { day: 'MONDAY', startsAt: '09:00', endsAt: '12:00' },
  { day: 'MONDAY', startsAt: '14:00', endsAt: '17:00' },
  { day: 'SATURDAY', startsAt: '08:00', endsAt: '11:00' },
];

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

type Call = { url: string; method: string; body: unknown };

function stubApi(options: { windows?: WeeklyWindow[]; blockedDates?: string[]; availabilityFails?: () => boolean } = {}) {
  const calls: Call[] = [];
  const availability = {
    listingId: LISTING_ID,
    windows: options.windows ?? MONDAY_SPLIT,
    blockedDates: options.blockedDates ?? ['2099-01-05'],
    zone: 'America/Costa_Rica',
    slotMinutes: 30,
  };
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET';
    const body = init?.body ? JSON.parse(String(init.body)) : undefined;
    calls.push({ url, method, body });
    if (url.includes('/availability')) {
      if (method === 'GET' && options.availabilityFails?.()) {
        return Promise.resolve(jsonResponse(503, { code: 'SERVICE_UNAVAILABLE', message: 'x' }));
      }
      return Promise.resolve(jsonResponse(200, method === 'PUT' ? { ...availability, ...(body as object) } : availability));
    }
    if (url.includes('/notarial-transfer')) return Promise.resolve(jsonResponse(200, { ...LISTING, ...(body as object) }));
    if (url.endsWith('/listings/' + LISTING_ID)) return Promise.resolve(jsonResponse(200, LISTING));
    return Promise.resolve(jsonResponse(404, { code: 'NOT_FOUND', message: 'x' }));
  });
  vi.stubGlobal('fetch', fetchMock);
  return calls;
}

const go = vi.fn();

function show() {
  go.mockReset();
  const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken="token">
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <SaleStep listingId={LISTING_ID} go={go} />
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

const availabilityPuts = (calls: Call[]) => calls.filter((call) => call.method === 'PUT' && call.url.includes('/availability'));
const termsPuts = (calls: Call[]) => calls.filter((call) => call.method === 'PUT' && call.url.includes('/notarial-transfer'));
const day = (name: string) => within(screen.getByRole('group', { name: 'Horario del ' + name }));

describe('franjas por día (F02)', () => {
  it('la transformación conserva todas las franjas de un día', () => {
    expect(windowsFrom(slotsFrom(MONDAY_SPLIT))).toEqual(MONDAY_SPLIT);
  });

  it('valida inicio < fin y que las franjas del día no se traslapen', () => {
    const slots = (pairs: [string, string][]) => pairs.map(([from, to], id) => ({ id, from, to }));
    expect(dayProblem(slots([['09:00', '12:00'], ['14:00', '17:00']]))).toBeNull();
    expect(dayProblem(slots([['09:00', '12:00'], ['12:00', '17:00']]))).toBeNull();
    expect(dayProblem(slots([['12:00', '09:00']]))).toBe('RANGE');
    expect(dayProblem(slots([['14:00', '17:00'], ['09:00', '15:00']]))).toBe('OVERLAP');
  });

  it('guardar otra condición no elimina la segunda franja del lunes', async () => {
    const calls = stubApi();
    show();
    await screen.findByRole('heading', { name: 'Venta y citas' });
    expect(day('lunes').getAllByLabelText('Desde')).toHaveLength(2);

    fireEvent.click(screen.getByRole('checkbox', { name: /Incluir el traspaso/ }));
    fireEvent.click(screen.getByRole('radio', { name: /comprador/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Guardar y continuar' }));

    await waitFor(() => expect(go).toHaveBeenCalledWith('lookup'));
    expect(availabilityPuts(calls)).toHaveLength(1);
    expect(availabilityPuts(calls)[0].body).toEqual({ windows: MONDAY_SPLIT, blockedDates: ['2099-01-05'] });
  });

  it('permite agregar y quitar franjas y no guarda si se traslapan', async () => {
    const calls = stubApi({ windows: [{ day: 'MONDAY', startsAt: '09:00', endsAt: '12:00' }], blockedDates: [] });
    show();
    await screen.findByRole('heading', { name: 'Venta y citas' });

    fireEvent.click(day('lunes').getByRole('button', { name: 'Agregar otra franja el lunes' }));
    const from = day('lunes').getAllByLabelText('Desde');
    const to = day('lunes').getAllByLabelText('Hasta');
    expect(from).toHaveLength(2);
    expect(screen.getByRole('status').textContent).toBe('Cambios sin guardar');

    // Traslape: la segunda empieza antes de que termine la primera.
    fireEvent.change(from[1], { target: { value: '11:00' } });
    fireEvent.change(to[1], { target: { value: '15:00' } });
    fireEvent.click(screen.getByRole('button', { name: 'Guardar y continuar' }));
    expect(await screen.findByText('El lunes hay franjas que se traslapan.')).toBeTruthy();
    expect(go).not.toHaveBeenCalled();
    expect(availabilityPuts(calls)).toHaveLength(0);

    fireEvent.change(from[1], { target: { value: '14:00' } });
    fireEvent.change(to[1], { target: { value: '17:00' } });
    fireEvent.click(screen.getByRole('button', { name: 'Guardar y continuar' }));
    await waitFor(() => expect(go).toHaveBeenCalledWith('lookup'));
    expect(availabilityPuts(calls)[0].body).toEqual({
      windows: [
        { day: 'MONDAY', startsAt: '09:00', endsAt: '12:00' },
        { day: 'MONDAY', startsAt: '14:00', endsAt: '17:00' },
      ],
      blockedDates: [],
    });
  });

  it('quitar una franja la saca de lo que se guarda', async () => {
    const calls = stubApi();
    show();
    await screen.findByRole('heading', { name: 'Venta y citas' });
    fireEvent.click(day('lunes').getByRole('button', { name: 'Quitar la franja 2 del lunes' }));
    expect(day('lunes').getAllByLabelText('Desde')).toHaveLength(1);
    fireEvent.click(screen.getByRole('button', { name: 'Guardar y continuar' }));
    await waitFor(() => expect(go).toHaveBeenCalledWith('lookup'));
    expect((availabilityPuts(calls)[0].body as { windows: WeeklyWindow[] }).windows).toEqual([MONDAY_SPLIT[0], MONDAY_SPLIT[2]]);
    // El estado visible pasa de «Cambios sin guardar» a «Guardado» con la confirmación del servidor.
    expect(await screen.findByText('Guardado')).toBeTruthy();
    expect(screen.getByText('Condiciones de venta y horario guardados.')).toBeTruthy();
  });
});

describe('disponibilidad que no se pudo cargar (F03)', () => {
  it('no escribe la disponibilidad; guarda el resto y permite reintentar', async () => {
    let fails = true;
    const calls = stubApi({ availabilityFails: () => fails });
    show();
    await screen.findByRole('heading', { name: 'Venta y citas' });

    expect(screen.getByText('No pudimos cargar su horario y sus fechas bloqueadas.')).toBeTruthy();
    // Lo desconocido no se muestra como una semana vacía.
    expect(screen.queryByRole('checkbox', { name: 'Disponible el lunes' })).toBeNull();
    expect(screen.queryByText('Sin días marcados, los compradores no podrán agendar citas.')).toBeNull();

    fireEvent.click(screen.getByRole('checkbox', { name: /Incluir el traspaso/ }));
    fireEvent.click(screen.getByRole('radio', { name: /comprador/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Guardar y continuar' }));
    await waitFor(() => expect(go).toHaveBeenCalledWith('lookup'));
    expect(termsPuts(calls)).toHaveLength(1);
    expect(availabilityPuts(calls)).toHaveLength(0);

    fails = false;
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }));
    await waitFor(() => expect(day('lunes').getAllByLabelText('Desde')).toHaveLength(2));
    // Lo que la persona ya eligió en el resto del formulario sigue ahí.
    expect((screen.getByRole('checkbox', { name: /Incluir el traspaso/ }) as HTMLInputElement).checked).toBe(true);

    fireEvent.click(screen.getByRole('button', { name: 'Guardar y continuar' }));
    await waitFor(() => expect(availabilityPuts(calls)).toHaveLength(1));
    expect(availabilityPuts(calls)[0].body).toEqual({ windows: MONDAY_SPLIT, blockedDates: ['2099-01-05'] });
  });
});
