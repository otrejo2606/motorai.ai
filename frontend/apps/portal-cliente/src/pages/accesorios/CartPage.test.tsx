// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider, addKitToCart, kitCartEntries, readCart, removeFromCart, type FitKit, type PartsOffer } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { es } from '../../../../../packages/i18n/src/locales/es';
import { CartPage } from './CartPage';

const auth = { isAuthenticated: true, user: { access_token: 'x' } };
vi.mock('react-oidc-context', () => ({ useAuth: () => auth }));

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  removeFromCart(readCart().map((entry) => entry.offerId));
});

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

const offer = (id: string, storeId: string, storeName: string, price: number): PartsOffer =>
  ({
    id,
    storeId,
    storeName,
    title: 'Producto ' + id,
    price,
    currency: 'CRC',
    status: 'ACTIVE',
    condition: 'NEW',
    stock: 10,
    installAtStore: false,
    pickup: true,
    shipping: false,
    installPrice: 0,
    alignmentPrice: 0,
    shippingPrice: null,
    tireSize: null,
    storePayInStore: false,
  }) as unknown as PartsOffer;

const SNORKEL = offer('snorkel', 's2', 'Accesorios de Ejemplo', 189000);
const TIRE = offer('llanta', 's1', 'Llantera Aliada Ficticia', 112500);
const KIT: FitKit = {
  id: 'kit-1',
  name: 'Kit Aventura 4x4',
  description: null,
  discountPct: 10,
  items: [
    { offer: SNORKEL, quantity: 1, status: 'FITS', reasons: [], lineTotal: 189000, discount: 18900 },
    { offer: TIRE, quantity: 4, status: 'FITS', reasons: [], lineTotal: 450000, discount: 45000 },
  ],
  listTotal: 639000,
  discount: 63900,
  total: 575100,
  stores: 2,
};

function stub() {
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (url.includes('/parts/products/snorkel')) return Promise.resolve(json(200, SNORKEL));
    if (url.includes('/parts/products/llanta')) return Promise.resolve(json(200, TIRE));
    if (url.includes('/me/parts/orders/purchase') && init?.method === 'POST') {
      return Promise.resolve(json(200, { id: 'p1', orders: [], total: 575100, discountTotal: 63900, checkoutUrl: null }));
    }
    if (url.includes('/partners')) return Promise.resolve(json(200, { items: [] }));
    return Promise.resolve(json(404, { code: 'NOT_FOUND', message: 'x' }));
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken={undefined}>
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/accesorios/carrito']}>
          <Routes>
            <Route path="/accesorios/carrito" element={<CartPage />} />
            <Route path="/accesorios/pedidos" element={<p>mis pedidos</p>} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
}

describe('carrito con un kit de varias tiendas', () => {
  it('se paga en una sola compra con el descuento del kit completo', async () => {
    const fetchMock = stub();
    addKitToCart(kitCartEntries(KIT));
    show();
    const pay = await screen.findByRole('button', { name: /Pagar el kit completo/ });
    expect(screen.getAllByText(/Descuento del kit/).length).toBeGreaterThan(0);
    expect(screen.queryByRole('button', { name: /^Pagar ₡/ })).toBeNull();
    fireEvent.click(pay);
    await waitFor(() => expect(fetchMock.mock.calls.some(([url]) => String(url).includes('/me/parts/orders/purchase'))).toBe(true));
    const call = fetchMock.mock.calls.find(([url]) => String(url).includes('/me/parts/orders/purchase'))!;
    const body = JSON.parse(String(call[1]!.body));
    expect(body.orders).toHaveLength(2);
    expect(body.orders.flatMap((order: { items: { kitId: string }[] }) => order.items.map((item) => item.kitId))).toEqual(['kit-1', 'kit-1']);
    await waitFor(() => expect(readCart()).toEqual([]));
  });

  it('si quita un producto del kit, cada tienda se paga suelta y a precio lleno', async () => {
    stub();
    addKitToCart(kitCartEntries(KIT));
    removeFromCart(['snorkel']);
    show();
    expect(await screen.findByText(/Llantera Aliada Ficticia/)).toBeTruthy();
    expect(screen.queryByRole('button', { name: /Pagar el kit completo/ })).toBeNull();
    expect(screen.queryByText(es.parts.fit.cartDiscount)).toBeNull();
  });
});
