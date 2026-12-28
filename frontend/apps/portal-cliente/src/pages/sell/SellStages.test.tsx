// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { es } from '../../../../../packages/i18n/src/locales/es';
import { SellPage } from './SellPage';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
  // jsdom no implementa las URL de objeto que usa la vista previa de las fotos elegidas.
  URL.createObjectURL = vi.fn(() => 'blob:demo');
  URL.revokeObjectURL = vi.fn();
  window.scrollTo = vi.fn() as never;
});

afterEach(() => {
  cleanup();
  sessionStorage.clear();
  vi.unstubAllGlobals();
});

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

const VEHICLE_ID = '11111111-1111-4111-8111-000000000001';
const LISTING_ID = '22222222-2222-4222-8222-000000000001';
const IDS = '&vehicleId=' + VEHICLE_ID + '&listingId=' + LISTING_ID;

const PROTOCOL = [
  { code: 'FRONT', order: 1, required: true, instructionKey: 'photoProtocol.slots.FRONT.instruction' },
  { code: 'REAR', order: 2, required: true, instructionKey: 'photoProtocol.slots.REAR.instruction' },
  { code: 'LEFT', order: 3, required: true, instructionKey: 'photoProtocol.slots.LEFT.instruction' },
  { code: 'VIN', order: 4, required: false, instructionKey: 'photoProtocol.slots.VIN.instruction' },
];

function listing(overrides: Record<string, unknown> = {}) {
  return {
    id: LISTING_ID,
    status: 'DRAFT',
    title: 'Toyota Corolla 2018 al día',
    description: 'Un solo dueño, mantenimiento de agencia.',
    category: 'CAR',
    sellerId: 's-1',
    vehicleId: VEHICLE_ID,
    price: 8500000,
    currency: 'CRC',
    modelYear: 2018,
    mileage: 85000,
    brand: 'Toyota',
    model: 'Corolla',
    province: 'SAN_JOSE',
    transmission: 'AUTOMATIC',
    negotiable: true,
    vehicle: {
      id: VEHICLE_ID,
      countryCode: 'CR',
      status: 'REGISTRY_PENDING',
      transferBlocked: false,
      transferBlockedReason: null,
      registryCheckedAt: null,
      attributes: [],
    },
    photos: [{ slot: 'FRONT', mediaId: 'm-1', publicUrl: null, mustBeRepeated: false }],
    publication: null,
    catalog: null,
    ...overrides,
  };
}

function stubApi(options: { listing?: unknown; identityLevel?: string } = {}) {
  const fetchMock = vi.fn((url: string) => {
    if (url.includes('/media/photo-protocol')) return Promise.resolve(jsonResponse(200, PROTOCOL));
    if (url.includes('/listings/' + LISTING_ID)) return Promise.resolve(jsonResponse(200, options.listing ?? listing()));
    if (url.includes('/me/profile') || url.endsWith('/me'))
      return Promise.resolve(jsonResponse(200, { id: 'u-1', identityLevel: options.identityLevel ?? 'LEVEL_2' }));
    return Promise.resolve(jsonResponse(404, { code: 'NOT_FOUND', message: 'x' }));
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function show(search: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken={undefined}>
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/sell' + search]}>
          <Routes>
            <Route path="/sell" element={<SellPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

function stageBar() {
  return within(screen.getByRole('navigation', { name: es.sell.stepper.label }));
}

describe('asistente «Vender» en cuatro etapas', () => {
  it('muestra cuatro etapas y, debajo, las partes de la etapa actual', () => {
    stubApi();
    show('');
    const buttons = stageBar().getAllByRole('button');
    expect(buttons.map((button) => button.textContent?.replace(/^\d/, '').replace(/Primero.*$/, ''))).toEqual([
      es.sell.stages.car,
      es.sell.stages.photos,
      es.sell.stages.details,
      es.sell.stages.verify,
    ]);
    expect(screen.getByText('Etapa 1 de 4: Su carro')).toBeTruthy();
    const parts = within(screen.getByRole('list', { name: es.sell.partsLabel }));
    expect(parts.getByRole('button', { name: es.sell.parts.plate }).getAttribute('aria-current')).toBe('step');
    // Sin placa no se abre «Datos del anuncio» ni la etapa de fotos, y se dice por qué.
    expect(parts.getByRole('button', { name: /Datos del anuncio/ }).getAttribute('aria-disabled')).toBe('true');
    expect(buttons[1].getAttribute('aria-disabled')).toBe('true');
    expect(buttons[1].getAttribute('title')).toBe(es.sell.stepper.blocked.needsVehicle);
    expect(screen.getByRole('progressbar', { name: es.sell.progressLabel }).getAttribute('aria-valuenow')).toBe('0');
  });

  it('un enlace guardado con el paso de siempre abre su etapa', async () => {
    stubApi();
    show('?step=photos' + IDS);
    expect(screen.getByText('Etapa 2 de 4: Fotos')).toBeTruthy();
    expect(await screen.findByText('1 de 3 fotos obligatorias listas')).toBeTruthy();
    expect(screen.getByRole('button', { name: es.sell.photos.session.resume })).toBeTruthy();
    // Las fotos van antes de «Detalles y precio»: con tomas pendientes no se continúa.
    expect((screen.getByRole('button', { name: es.common.continue }) as HTMLButtonElement).disabled).toBe(true);
  });

  it('varias fotos de la galería: cada una recibe un ángulo pendiente y no se repiten ángulos', async () => {
    stubApi();
    show('?step=photos' + IDS);
    await screen.findByText('1 de 3 fotos obligatorias listas');
    const input = screen.getByLabelText(es.sell.photos.batch.label) as HTMLInputElement;
    const files = [new File(['a'], 'atras.jpg', { type: 'image/jpeg' }), new File(['b'], 'lado.jpg', { type: 'image/jpeg' })];
    fireEvent.change(input, { target: { files } });
    // El ángulo es una lista con autocompletar: el campo muestra el nombre del ángulo elegido.
    const first = (await screen.findByRole('combobox', { name: 'Ángulo de atras.jpg' })) as HTMLInputElement;
    const second = screen.getByRole('combobox', { name: 'Ángulo de lado.jpg' }) as HTMLInputElement;
    // «Frente» ya está tomada: se proponen las dos pendientes, en el orden del protocolo.
    expect([first.value, second.value]).toEqual(['Trasera', 'Lateral izquierdo']);
    expect(screen.getByRole('button', { name: 'Subir 2 fotos' })).toBeTruthy();
    fireEvent.change(second, { target: { value: 'tras' } });
    fireEvent.click(screen.getByRole('option', { name: 'Trasera' }));
    expect(await screen.findByText(es.sell.photos.batch.duplicated)).toBeTruthy();
    expect((screen.getByRole('button', { name: 'Subir 2 fotos' }) as HTMLButtonElement).disabled).toBe(true);
  });

  it('«Verificar y enviar» resume el registro, muestra la vista previa y dice lo que falta de verdad', async () => {
    stubApi({ identityLevel: 'LEVEL_1' });
    show('?step=submit' + IDS);
    expect(screen.getByText(/Etapa 4 de 4: Verificar y enviar/)).toBeTruthy();
    expect(await screen.findByText(es.sell.registrySummary.pendingTitle)).toBeTruthy();
    expect(screen.getByRole('heading', { name: es.sell.preview.title })).toBeTruthy();
    expect(screen.getByRole('heading', { name: 'Toyota Corolla 2018 al día' })).toBeTruthy();
    await waitFor(() => expect(screen.getByText('Faltan 2 fotos obligatorias')).toBeTruthy());
    expect(screen.getByText(es.sell.submit.checkIdentityPending)).toBeTruthy();
    expect(screen.queryByText(es.sell.submit.checkIdentity)).toBeNull();
    expect((screen.getByRole('button', { name: es.sell.submit.button }) as HTMLButtonElement).disabled).toBe(true);
  });

  it('avisa cuando el año declarado no coincide con el registro', async () => {
    stubApi({
      listing: listing({
        modelYear: 2016,
        vehicle: {
          id: VEHICLE_ID,
          countryCode: 'CR',
          status: 'REGISTRY_VERIFIED',
          transferBlocked: false,
          transferBlockedReason: null,
          registryCheckedAt: '2026-12-01T00:00:00Z',
          attributes: [{ key: 'YEAR', value: '2018', source: 'REGISTRY_AGREEMENT', verified: true }],
        },
      }),
    });
    show('?step=submit' + IDS);
    expect(await screen.findByText(es.sell.registrySummary.differencesTitle)).toBeTruthy();
    expect(screen.getByText('Año: usted declaró 2016 y el registro dice 2018.')).toBeTruthy();
  });
});
