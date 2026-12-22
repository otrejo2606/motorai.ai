// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { es } from '../../../../../packages/i18n/src/locales/es';
import { MyGaragePage } from './MyGaragePage';
import { OTHER, garageCarRequest, validateGarageCar, type GarageCarDraft } from './GarageCarDialog';
import { prefilledPlate } from '../sell/PlateStep';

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

const CONSENT = { granted: false, textVersion: null, acceptedAt: null, withdrawnAt: null, currentVersion: '2026-12' };
const CAR_ID = '88888888-8888-4888-8888-000000000001';
const ORDER_ID = '0b6f2a8e-4c1d-4a2b-9f3e-1a2b3c4d5e6f';

const CAR = {
  id: CAR_ID,
  plate: 'BKL482',
  makeCode: 'TOYOTA',
  modelCode: 'TOYOTA.COROLLA',
  brand: 'Toyota',
  model: 'Corolla',
  modelYear: 2019,
  nickname: 'Carro de la casa',
  mileage: 68000,
  insurance: {
    expiresOn: '2027-01-15',
    insurer: 'Aseguradora Demo (ficticia)',
    status: 'DECLARED',
    current: false,
    daysLeft: 25,
    policyNumber: null,
    startsOn: null,
    verifiedAt: null,
    reminderOn: '2026-12-16',
    reminderSentAt: '2026-12-21T14:30:00Z',
  },
  reports: [
    {
      id: 'r-1',
      kind: 'VERIFICATION',
      sourceId: ORDER_ID,
      code: 'VER-ABCDE',
      level: null,
      reportDate: '2026-11-02T15:00:00Z',
      savedBy: 'AUTO',
      link: '/mis-verificaciones/' + ORDER_ID + '/informe',
    },
  ],
  createdAt: '2026-12-01T00:00:00Z',
};

function stubApi(garage: unknown) {
  const fetchMock = vi.fn((url: string) => {
    if (url.includes('/me/garage')) return Promise.resolve(jsonResponse(200, garage));
    if (url.includes('/coverage/settings')) return Promise.resolve(jsonResponse(404, { code: 'NOT_FOUND', message: 'x' }));
    if (url.includes('/catalog/makes')) return Promise.resolve(jsonResponse(200, []));
    return Promise.resolve(jsonResponse(404, { code: 'NOT_FOUND', message: 'x' }));
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken={undefined}>
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/mi-garaje']}>
          <Routes>
            <Route path="/mi-garaje" element={<MyGaragePage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

describe('MyGaragePage', () => {
  it('sin carros muestra un estado vacio amable con «Registrar mi carro»', async () => {
    stubApi({ cars: [], consent: CONSENT, maxCars: 10, reminderDaysBefore: 30 });
    show();
    expect(await screen.findByText(es.garage.emptyTitle)).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: es.garage.register }));
    expect(await screen.findByRole('dialog')).toBeTruthy();
    expect(screen.getByText(es.garage.purposeTitle)).toBeTruthy();
    // Sin datos no se ofrece borrar el garaje.
    expect(screen.queryByText(es.garage.privacy.deleteAll)).toBeNull();
  });

  it('muestra el seguro como declarado por usted, el informe y las acciones con la placa', async () => {
    stubApi({ cars: [CAR], consent: { ...CONSENT, granted: true, textVersion: '2026-12', acceptedAt: '2026-12-01T00:00:00Z' }, maxCars: 10, reminderDaysBefore: 30 });
    show();
    expect(await screen.findByRole('heading', { name: 'Carro de la casa' })).toBeTruthy();
    expect(screen.getByText(/declarado por usted/)).toBeTruthy();
    expect(screen.queryByText(/Vigente/)).toBeNull();
    expect(screen.getByText(es.garage.insurance.declaredNote)).toBeTruthy();
    expect(screen.getByText('Verificación VER-ABCDE')).toBeTruthy();
    expect(screen.getByRole('link', { name: es.garage.reports.open }).getAttribute('href')).toBe(
      '/mis-verificaciones/' + ORDER_ID + '/informe',
    );
    expect(screen.getByRole('link', { name: es.garage.car.verify }).getAttribute('href')).toBe('/verificar?placa=BKL482');
    expect(screen.getByRole('link', { name: es.garage.car.publish }).getAttribute('href')).toBe('/sell?placa=BKL482');
    // add-accesorios-compatibles: el enlace lleva el id del carro, nunca la placa.
    expect(screen.getByRole('link', { name: es.parts.fit.garageLink }).getAttribute('href')).toBe('/accesorios/para-su-carro?carro=' + CAR_ID);
    expect(screen.getByRole('button', { name: es.garage.consent.withdraw })).toBeTruthy();
    expect(screen.getByText(es.garage.privacy.deleteAll)).toBeTruthy();
  });

  it('el permiso de avisos se acepta solo con la casilla y envia la version del texto', async () => {
    const fetchMock = stubApi({ cars: [], consent: CONSENT, maxCars: 10, reminderDaysBefore: 30 });
    show();
    const accept = await screen.findByRole('button', { name: es.garage.consent.accept });
    expect((accept as HTMLButtonElement).disabled).toBe(true);
    fireEvent.click(screen.getByLabelText(es.garage.consent.label));
    fireEvent.click(accept);
    await waitFor(() => {
      const calls = fetchMock.mock.calls as unknown as Array<[unknown, RequestInit | undefined]>;
      const call = calls.find(([url, init]) =>
        String(url).includes('/me/garage/reminder-consent') && init?.method === 'PUT',
      );
      expect(call).toBeTruthy();
      expect(JSON.parse(String(call?.[1]?.body))).toEqual({ granted: true, textVersion: '2026-12' });
    });
  });
});

describe('formulario del carro', () => {
  const base: GarageCarDraft = {
    plate: 'bkl 482',
    make: 'TOYOTA',
    model: 'TOYOTA.COROLLA',
    makeText: '',
    modelText: '',
    year: '2019',
    nickname: '',
    mileage: '',
    tireSize: '',
  };

  it('valida placa, marca, modelo, anio y kilometraje', () => {
    expect(validateGarageCar(base, 2027)).toEqual([]);
    expect(validateGarageCar({ ...base, plate: 'AB', make: '', model: '', year: '19', mileage: 'x' }, 2027)).toEqual([
      'plate',
      'make',
      'model',
      'year',
      'mileage',
    ]);
    expect(validateGarageCar({ ...base, make: OTHER, makeText: ' ' }, 2027)).toEqual(['make']);
    expect(validateGarageCar({ ...base, tireSize: '225/57 R18' }, 2027)).toEqual(['tireSize']);
  });

  it('envia codigos del catalogo o texto cuando no esta en la lista', () => {
    expect(garageCarRequest(base)).toEqual({
      plate: 'BKL482',
      makeCode: 'TOYOTA',
      modelCode: 'TOYOTA.COROLLA',
      brand: null,
      model: null,
      modelYear: 2019,
      nickname: null,
      mileage: null,
      tireSize: null,
    });
    expect(garageCarRequest({ ...base, tireSize: '225/55 r18' }).tireSize).toBe('225/55R18');
    expect(garageCarRequest({ ...base, make: OTHER, makeText: 'Lada', model: OTHER, modelText: 'Niva', mileage: '1200' })).toMatchObject({
      makeCode: null,
      modelCode: null,
      brand: 'Lada',
      model: 'Niva',
      mileage: 1200,
    });
  });

  it('«Publicarlo» prellena la placa en Vender mi carro', () => {
    expect(prefilledPlate('bkl-482')).toBe('BKL-482');
    expect(prefilledPlate('<script>')).toBe('SCRIPT');
    expect(prefilledPlate(null)).toBe('');
  });
});
