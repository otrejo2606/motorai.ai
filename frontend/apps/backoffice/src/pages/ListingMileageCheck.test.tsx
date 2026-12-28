// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { ListingMileageCheck } from './ListingMileageCheck';

// add-informe-vehiculo: alerta de kilometraje para el analista en la revisión del anuncio. Datos sintéticos.

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const LISTING_ID = 'b3010000-0000-4000-8000-000000000312';

function healthy(overrides: Record<string, unknown>) {
  return {
    meta: { status: 'DISPONIBLE', source: 'MOTORIA', checkedAt: null, reason: null },
    classification: 'EXPECTED',
    km: 96000,
    band: [],
    verify: null,
    review: null,
    ...overrides,
  };
}

function review(overrides: Record<string, unknown> = {}) {
  return {
    meta: { status: 'DISPONIBLE', source: 'TARJETA_REVISION_TECNICA', checkedAt: null, reason: null },
    status: 'DECLARED_BELOW_REVIEW',
    confirmed: false,
    readingSource: 'AI',
    inspectionDate: '2026-09-28',
    reviewKm: 131000,
    previousKm: null,
    previousHigher: false,
    declaredKm: 96000,
    differenceKm: -35000,
    allowedIncreaseKm: null,
    toleranceKm: 1000,
    maxKmPerYear: 40000,
    ...overrides,
  };
}

function renderCheck(body: unknown) {
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => new Response(JSON.stringify(body), { status: 200, headers: { 'Content-Type': 'application/json' } })),
  );
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <ApiProvider baseUrl="/api" accessToken={undefined}>
        <ListingMileageCheck listingId={LISTING_ID} />
      </ApiProvider>
    </QueryClientProvider>,
  );
}

describe('alerta de kilometraje en la revisión del anuncio', () => {
  it('declarado menor que la tarjeta: lo dice con la fecha, si la tarjeta está confirmada y que decide el analista', async () => {
    renderCheck(healthy({ review: review() }));
    await waitFor(() => expect(screen.getByTestId('listing-mileage-check')).toBeTruthy());
    const text = screen.getByTestId('listing-mileage-check').textContent ?? '';
    expect(text).toContain('es menor que el registrado en la revisión técnica del 28/09/2026');
    expect(text).toContain('Leída automáticamente, sin confirmar');
    expect(text).toContain('no bloquea la publicación');
    expect(text).toContain('no recibe el sello de confianza hasta que usted cierre la inconsistencia');
    expect(text.toLowerCase()).not.toMatch(/alterad|alteraci|fraude|manipulad/);
  });

  it('una baja en el historial de Motoria también avisa; sin nada que avisar no se muestra', async () => {
    renderCheck(healthy({ verify: 'HISTORY_INCONSISTENCY', review: review({ status: 'CONSISTENT', differenceKm: 500 }) }));
    await waitFor(() => expect(screen.getByTestId('listing-mileage-check')).toBeTruthy());
    expect(screen.getByTestId('listing-mileage-check').textContent).toContain('kilometraje anterior más alto');
    cleanup();
    renderCheck(healthy({ review: review({ status: 'CONSISTENT', differenceKm: 500 }) }));
    await new Promise((resolve) => setTimeout(resolve, 30));
    expect(screen.queryByTestId('listing-mileage-check')).toBeNull();
  });
});
