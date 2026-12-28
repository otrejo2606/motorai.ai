// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider, type ListingDetail } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { ListingMileageReview } from './ListingMileageReview';

// Kilometraje por verificar: el analista lee la explicación del vendedor y decide. Datos sintéticos.

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const LISTING_ID = 'b3010000-0000-4000-8000-000000000321';

function listing(patch: Partial<ListingDetail>): ListingDetail {
  return { id: LISTING_ID, trustSeal: null, mileageReview: null, ...patch } as ListingDetail;
}

function renderReview(data: ListingDetail, healthy: unknown) {
  const calls: { url: string; method: string; body: string | null }[] = [];
  vi.stubGlobal(
    'fetch',
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      calls.push({ url, method: init?.method ?? 'GET', body: typeof init?.body === 'string' ? init.body : null });
      const body = url.includes('/healthy-mileage') ? healthy : data;
      return new Response(JSON.stringify(body), { status: 200, headers: { 'Content-Type': 'application/json' } });
    }),
  );
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <ApiProvider baseUrl="/api" accessToken={undefined}>
        <ListingMileageReview listing={data} />
      </ApiProvider>
    </QueryClientProvider>,
  );
  return calls;
}

describe('decisión del analista sobre el kilometraje por verificar', () => {
  it('muestra la explicación del vendedor y la acepta con una llamada al backoffice', async () => {
    const calls = renderReview(
      listing({
        mileageReview: {
          explanation: 'Se cambió el tablero en 2025; tengo la factura del taller.',
          explanationStatus: 'PENDING',
          explanationAt: '2026-12-21T15:00:00Z',
          closedAt: null,
          note: null,
        },
      }),
      { verify: 'REVIEW_DECLARED_BELOW', review: null },
    );
    expect(screen.getByTestId('mileage-explanation').textContent).toContain('Se cambió el tablero en 2025');
    expect(screen.getByTestId('listing-mileage-review').textContent).toContain('no recibe el sello de confianza');
    fireEvent.click(screen.getByRole('button', { name: 'Aceptar la explicación y cerrar' }));
    await waitFor(() => expect(calls.some((call) => call.method === 'POST')).toBe(true));
    const post = calls.find((call) => call.method === 'POST');
    expect(post?.url).toContain('/backoffice/listings/' + LISTING_ID + '/mileage-review');
    expect(JSON.parse(post?.body ?? '{}')).toEqual({ decision: 'ACCEPT_EXPLANATION', note: null });
  });

  it('cerrar sin explicación exige una nota', async () => {
    const calls = renderReview(
      listing({ trustSeal: { status: 'SUSPENDED', suspensionReasons: ['MILEAGE_INCONSISTENCY'] } as ListingDetail['trustSeal'] }),
      { verify: null, review: null },
    );
    expect(screen.getByTestId('listing-mileage-review').textContent).toContain('El vendedor no ha enviado una explicación');
    fireEvent.click(screen.getByRole('button', { name: 'Cerrar sin explicación' }));
    expect(screen.getByRole('alert').textContent).toContain('Escriba una nota');
    expect(calls.some((call) => call.method === 'POST')).toBe(false);
    fireEvent.change(screen.getByLabelText('Nota del analista'), { target: { value: 'Odómetro visto en la cita.' } });
    fireEvent.click(screen.getByRole('button', { name: 'Cerrar sin explicación' }));
    await waitFor(() => expect(calls.some((call) => call.method === 'POST')).toBe(true));
    expect(JSON.parse(calls.find((call) => call.method === 'POST')?.body ?? '{}')).toEqual({
      decision: 'CLOSE',
      note: 'Odómetro visto en la cita.',
    });
  });

  it('sin inconsistencia ni explicación no se muestra', async () => {
    renderReview(listing({}), { verify: null, review: null });
    await new Promise((resolve) => setTimeout(resolve, 30));
    expect(screen.queryByTestId('listing-mileage-review')).toBeNull();
  });
});
