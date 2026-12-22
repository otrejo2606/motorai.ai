// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { ListingVehicleReportPage } from './ListingVehicleReportPage';

// Informe Motoria en el backoffice. Datos sintéticos.

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const LISTING_ID = 'b3010000-0000-4000-8000-000000000321';
const VEHICLE_ID = 'c3010000-0000-4000-8000-000000000321';
const meta = (status: string, source: string | null = null) => ({ status, source, checkedAt: status === 'DISPONIBLE' ? '2026-12-01T10:00:00Z' : null, reason: null });
const datum = { status: 'SIN_DATOS', value: null, source: null, observedAt: null, restricted: false, collisionMention: false };

const REPORT = {
  context: 'BACKOFFICE',
  audience: 'STAFF',
  generatedAt: '2026-12-20T10:00:00Z',
  vehicle: { brand: 'Toyota', model: 'Yaris', modelYear: 2019, category: null, plate: 'TST321', plateLastDigit: 1, vinMasked: null, vin: 'JTDKB20U793000321' },
  listingId: LISTING_ID,
  listingCode: 'MOT-0321',
  registry: {
    meta: meta('DISPONIBLE', 'DEMO'),
    registryStatus: 'INSCRITO',
    transferBlocked: true,
    attributes: [],
    encumbrances: [{ type: 'PRENDA', description: 'Prenda a favor de un banco de ejemplo', blocksTransfer: true, collisionMention: false }],
    transferCount: datum,
    registrationDate: datum,
    collisionAnnotation: datum,
    annotations: datum,
  },
  vin: { meta: meta('DISPONIBLE', 'NHTSA'), validity: 'VALID', decoded: { make: 'TOYOTA', notes: null } },
  recalls: { meta: meta('SIN_DATOS', 'NHTSA'), make: null, model: null, modelYear: null, items: [] },
  usHistory: { meta: meta('NO_CONSULTADO'), brands: [], summary: null },
  road: { fines: meta('NO_CONSULTADO'), declarations: meta('DISPONIBLE', 'SELLER_DECLARED'), marchamoPaid: true, rtvCurrent: null, declaredAt: null, technicalReview: null },
  history: {
    meta: meta('DISPONIBLE', 'MOTORIA'),
    listings: [],
    inspections: [],
    mileage: [],
    mileageInconsistencies: [
      { earlier: { at: '2026-01-10T10:00:00Z', km: 90000, source: 'INSPECTION_MEASURED' }, later: { at: '2026-11-10T10:00:00Z', km: 60000, source: 'LISTING_DECLARED' }, dropKm: 30000 },
    ],
    seal: null,
  },
  healthyMileage: { meta: meta('DISPONIBLE', 'MOTORIA'), classification: 'LOW', km: 60000, kmSource: 'LISTING_DECLARED', low: 70000, median: 90000, high: 110000, verify: 'HISTORY_INCONSISTENCY', band: [] },
  cost: {
    meta: meta('DISPONIBLE', 'MOTORIA'),
    fairPrice: { status: 'OK', currency: 'CRC', price: 9000000, low: 0, center: 0, high: 0, position: null, confidenceLevel: 'LOW', comparables: 0, computedAt: null },
    runningCost: null,
    withoutSource: [],
  },
};

function renderPage() {
  const urls: string[] = [];
  vi.stubGlobal(
    'fetch',
    vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      urls.push(url);
      const body = url.includes('/backoffice/vehicle-reports/vehicles/') ? REPORT : { id: LISTING_ID, vehicleId: VEHICLE_ID };
      return new Response(JSON.stringify(body), { status: 200, headers: { 'Content-Type': 'application/json' } });
    }),
  );
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <ApiProvider baseUrl="/api" accessToken={undefined}>
        <MemoryRouter initialEntries={['/listings/' + LISTING_ID + '/report']}>
          <Routes>
            <Route path="/listings/:listingId/report" element={<ListingVehicleReportPage />} />
          </Routes>
        </MemoryRouter>
      </ApiProvider>
    </QueryClientProvider>,
  );
  return urls;
}

describe('Informe Motoria en el backoffice', () => {
  it('pide el informe del vehículo del anuncio y muestra cada sección con su fuente', async () => {
    const urls = renderPage();
    expect(await screen.findByText('Informe Motoria: Toyota Yaris 2019')).toBeTruthy();
    expect(urls.some((url) => url.includes('/backoffice/vehicle-reports/vehicles/' + VEHICLE_ID))).toBe(true);
    expect(screen.getByText(/Prenda a favor de un banco de ejemplo/)).toBeTruthy();
    expect(screen.getByText('Tiene gravámenes o anotaciones que impiden el traspaso')).toBeTruthy();
    expect(screen.getByText('Inconsistencia de kilometraje')).toBeTruthy();
    expect(screen.getAllByText(/Fuente: /).length).toBeGreaterThan(3);
    expect(screen.getByRole('link', { name: 'Volver a la revisión del anuncio' }).getAttribute('href')).toBe('/listings/' + LISTING_ID);
  });

  it('sin rango de precio no muestra un «precio justo» en cero ni afirma «sin accidentes»', async () => {
    renderPage();
    await screen.findByText('Informe Motoria: Toyota Yaris 2019');
    expect(screen.queryByText(/Rango estimado/)).toBeNull();
    expect(document.body.textContent ?? '').not.toMatch(/sin accidentes/i);
  });
});
