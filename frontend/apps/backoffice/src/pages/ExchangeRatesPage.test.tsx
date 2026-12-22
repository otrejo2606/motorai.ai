// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { es } from '../../../../packages/i18n/src/locales/es';
import { ExchangeRatesPage } from './ExchangeRatesPage';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const STATUS = {
  configured: false,
  provider: 'BCCR',
  dailyRateEnabled: true,
  current: {
    available: true,
    today: '2026-12-22',
    date: '2026-12-22',
    rate: 507.87,
    side: 'SELL',
    buy: 501.27,
    sell: 507.87,
    source: 'DEMO',
    stale: false,
    variations: [{ days: 30, past: 505.66, change: 2.21, percent: 0.44 }],
    series: [],
  },
  lastRun: null,
  runs: [],
  history: [
    { date: '2026-12-22', buy: 501.27, sell: 507.87, source: 'DEMO', note: 'Datos de ejemplo', loadedAt: null, loadedBy: 'demo-seed' },
  ],
};

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function show() {
  const calls: { method: string; url: string; body: unknown }[] = [];
  vi.stubGlobal(
    'fetch',
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const method = init?.method ?? 'GET';
      calls.push({ method, url: String(input), body: init?.body ? JSON.parse(String(init.body)) : null });
      if (String(input).endsWith('/manual')) {
        return json(200, { date: '2026-12-22', buy: 500, sell: 507, source: 'MANUAL', note: null, loadedAt: null, loadedBy: null });
      }
      return json(200, STATUS);
    }),
  );
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken="token">
      <QueryClientProvider client={client}>
        <ExchangeRatesPage />
      </QueryClientProvider>
    </ApiProvider>,
  );
  return calls;
}

describe('ExchangeRatesPage (add-tipo-cambio-bccr)', () => {
  it('muestra la tasa vigente, el aviso sin credenciales y la fuente de ejemplo', async () => {
    show();
    expect(await screen.findByText(es.exchangeRate.bo.notConfigured)).toBeTruthy();
    expect(screen.getAllByText(es.exchangeRate.source.DEMO).length).toBeGreaterThan(0);
    expect(screen.getByText('demo-seed')).toBeTruthy();
  });

  it('«Cargar ahora» y el registro manual llaman al backoffice', async () => {
    const calls = show();
    fireEvent.click(await screen.findByRole('button', { name: es.exchangeRate.bo.loadNow }));
    await waitFor(() => expect(calls.some((call) => call.method === 'POST' && call.url.endsWith('/backoffice/exchange-rates/load'))).toBe(true));

    fireEvent.change(screen.getByLabelText(es.exchangeRate.bo.manual.date, { exact: false }), { target: { value: '2026-12-22' } });
    fireEvent.change(screen.getByLabelText(es.exchangeRate.bo.manual.buy, { exact: false }), { target: { value: '500' } });
    fireEvent.change(screen.getByLabelText(es.exchangeRate.bo.manual.sell, { exact: false }), { target: { value: '507,5' } });
    fireEvent.click(screen.getByRole('button', { name: es.exchangeRate.bo.manual.submit }));
    await waitFor(() => {
      const manual = calls.find((call) => call.url.endsWith('/backoffice/exchange-rates/manual'));
      expect(manual?.body).toEqual({ date: '2026-12-22', buy: 500, sell: 507.5 });
    });
    expect(await screen.findByText(es.exchangeRate.bo.manual.saved)).toBeTruthy();
  });
});
