// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider, type PartsOrder } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { MyOrdersPage } from './MyOrdersPage';

const auth = { isAuthenticated: true, user: { access_token: 'x' } };
vi.mock('react-oidc-context', () => ({ useAuth: () => auth }));

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const order = (extra: Partial<PartsOrder>): PartsOrder =>
  ({
    id: 'o1',
    code: 'ACC-0001',
    status: 'CANCELLED',
    paymentMode: 'ONLINE',
    delivery: 'PICKUP',
    storeName: 'Tienda demo',
    createdAt: '2026-12-01T15:00:00Z',
    preferredDate: null,
    items: [],
    shippingTotal: 0,
    total: 50000,
    discountTotal: 0,
    refundRequested: true,
    returnable: false,
    ...extra,
  }) as unknown as PartsOrder;

function renderPage(orders: PartsOrder[]) {
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => new Response(JSON.stringify(orders), { status: 200, headers: { 'Content-Type': 'application/json' } })),
  );
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <ApiProvider baseUrl="/api" accessToken={undefined}>
        <MemoryRouter>
          <MyOrdersPage />
        </MemoryRouter>
      </ApiProvider>
    </QueryClientProvider>,
  );
}

describe('Mis pedidos de accesorios: reembolso', () => {
  it('muestra el monto del reembolso y el descuento del kit que no se devuelve', async () => {
    renderPage([order({ refundAmount: 45000, packDiscountLost: 5000 })]);
    expect((await screen.findByTestId('order-refund-amount')).textContent).toMatch(/45[\s.,\u00a0]?000/);
    expect(screen.getByTestId('order-pack-discount-lost').textContent).toMatch(/5[\s.,\u00a0]?000/);
  });

  it('sin reembolso no muestra montos', async () => {
    renderPage([order({ refundAmount: null, packDiscountLost: 0, refundRequested: false })]);
    await screen.findByText(/ACC-0001/);
    expect(screen.queryByTestId('order-refund-amount')).toBeNull();
    expect(screen.queryByTestId('order-pack-discount-lost')).toBeNull();
  });
});
