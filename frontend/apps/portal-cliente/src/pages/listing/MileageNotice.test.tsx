// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { MileageNotice } from './MileageNotice';

// Aviso al vendedor (Mis anuncios y «Verificar y enviar»): kilometraje por verificar. Datos sintéticos.

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const ID = 'b3010000-0000-4000-8000-000000000322';
const REVIEW = {
  status: 'DECLARED_BELOW_REVIEW',
  confirmed: true,
  readingSource: null,
  inspectionDate: '2026-09-28',
  reviewKm: 131000,
  previousKm: null,
  previousHigher: false,
  declaredKm: 96000,
  differenceKm: -35000,
  allowedIncreaseKm: null,
  toleranceKm: 1000,
  maxKmPerYear: 40000,
};

function renderNotice(healthy: unknown) {
  const calls: { url: string; method: string; body: string | null }[] = [];
  vi.stubGlobal(
    'fetch',
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      calls.push({ url, method: init?.method ?? 'GET', body: typeof init?.body === 'string' ? init.body : null });
      const body = url.includes('/healthy-mileage')
        ? healthy
        : {
            id: ID,
            mileageReview:
              init?.method === 'PUT'
                ? { explanation: 'x', explanationStatus: 'PENDING', explanationAt: '2026-12-22T10:00:00Z', closedAt: null, note: null }
                : null,
          };
      return new Response(JSON.stringify(body), { status: 200, headers: { 'Content-Type': 'application/json' } });
    }),
  );
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <MemoryRouter>
      <QueryClientProvider client={client}>
        <ApiProvider baseUrl="/api" accessToken={undefined}>
          <MileageNotice listingId={ID} fixHref={'/sell?step=data&listingId=' + ID} review={null} />
        </ApiProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );
  return calls;
}

describe('aviso de kilometraje por verificar para el vendedor', () => {
  it('dice los dos números, enlaza a corregir y guarda la explicación', async () => {
    const calls = renderNotice({ verify: 'REVIEW_DECLARED_BELOW', review: REVIEW });
    await waitFor(() => expect(screen.getByTestId('mileage-notice')).toBeTruthy());
    const text = screen.getByTestId('mileage-notice').textContent ?? '';
    expect(text).toMatch(/Usted declaró 96.000 km, pero la tarjeta de revisión técnica indica 131.000 km/);
    expect(text).toContain('no recibe el sello de confianza');
    expect(text.toLowerCase()).not.toMatch(/alterad|fraude|manipulad/);
    expect(screen.getByRole('link', { name: 'Corregir el kilometraje' }).getAttribute('href')).toContain('step=data');
    fireEvent.click(screen.getByRole('button', { name: 'Explicar la diferencia' }));
    fireEvent.change(screen.getByLabelText('Explicación para el analista de Motoria'), {
      target: { value: 'Se cambió el tablero en 2025; tengo la factura.' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Enviar explicación' }));
    await waitFor(() => expect(calls.some((call) => call.method === 'PUT')).toBe(true));
    const put = calls.find((call) => call.method === 'PUT');
    expect(put?.url).toContain('/listings/' + ID + '/mileage-explanation');
    expect(JSON.parse(put?.body ?? '{}')).toEqual({ explanation: 'Se cambió el tablero en 2025; tengo la factura.' });
    await waitFor(() => expect(screen.getByTestId('mileage-notice').textContent).toContain('Un analista de Motoria la revisará'));
  });

  it('sin nada que avisar no se muestra', async () => {
    renderNotice({ verify: null, review: { ...REVIEW, status: 'CONSISTENT' } });
    await new Promise((resolve) => setTimeout(resolve, 30));
    expect(screen.queryByTestId('mileage-notice')).toBeNull();
  });
});
