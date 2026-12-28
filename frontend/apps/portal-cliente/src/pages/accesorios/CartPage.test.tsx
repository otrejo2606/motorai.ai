// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider, addKitToCart, addToCart, kitCartEntries, readCart, removeFromCart, type FitKit, type PartsOffer } from '@motoria/api';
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

const entryOf = (item: PartsOffer) => ({
  offerId: item.id,
  storeId: item.storeId,
  storeName: item.storeName,
  title: item.title,
  price: item.price,
  quantity: 1,
  install: false,
  alignment: false,
});

describe('F14: reservar con pago en la tienda', () => {
  it('conserva la confirmación con el código, el siguiente paso y «Mis pedidos» aunque el carrito quede vacío', async () => {
    const product = { ...TIRE, storePayInStore: true } as PartsOffer;
    const fetchMock = vi.fn((url: string, init?: RequestInit) => {
      if (url.includes('/parts/products/llanta')) return Promise.resolve(json(200, product));
      if (url.includes('/me/parts/orders') && init?.method === 'POST') {
        return Promise.resolve(
          json(200, { id: 'o1', code: 'MP-7K2Q', paymentMode: 'IN_STORE', storeName: product.storeName, chargeId: null, checkoutUrl: null }),
        );
      }
      if (url.includes('/partners')) return Promise.resolve(json(200, { items: [] }));
      return Promise.resolve(json(404, { code: 'NOT_FOUND', message: 'x' }));
    });
    vi.stubGlobal('fetch', fetchMock);
    addToCart(entryOf(product));
    show();

    fireEvent.click(await screen.findByRole('radio', { name: 'Pagar en la tienda' }));
    fireEvent.click(screen.getByRole('button', { name: 'Reservar y pagar en la tienda' }));

    await waitFor(() => expect(readCart()).toEqual([]));
    const confirmation = await screen.findByRole('status');
    expect(confirmation.textContent).toContain('MP-7K2Q');
    expect(confirmation.textContent).toContain('Llantera Aliada Ficticia');
    expect(confirmation.textContent).toMatch(/Siguiente paso/);
    expect(within(confirmation).getByRole('link', { name: 'Mis pedidos' }).getAttribute('href')).toBe('/accesorios/pedidos');
    // El carrito quedó vacío, pero no se presenta como «no pasó nada».
    expect(screen.queryByText('Su carrito está vacío.')).toBeNull();
    // Una sola reserva: no queda un botón para repetirla.
    expect(screen.queryByRole('button', { name: 'Reservar y pagar en la tienda' })).toBeNull();
  });
});

describe('F15: fallo temporal al consultar un producto del carrito', () => {
  it('un 503 no se presenta como producto retirado: conserva la línea, bloquea el pago y permite reintentar', async () => {
    let fail = true;
    const fetchMock = vi.fn((url: string) => {
      if (url.includes('/parts/products/llanta')) {
        return Promise.resolve(fail ? json(503, { code: 'SERVICE_UNAVAILABLE', message: 'x' }) : json(200, TIRE));
      }
      if (url.includes('/partners')) return Promise.resolve(json(200, { items: [] }));
      return Promise.resolve(json(404, { code: 'NOT_FOUND', message: 'x' }));
    });
    vi.stubGlobal('fetch', fetchMock);
    addToCart(entryOf(TIRE));
    show();

    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toContain('No pudimos consultar');
    expect(screen.queryByText(/ya no está disponible/)).toBeNull();
    expect(screen.queryByText(/no tienen una forma de entrega en común/)).toBeNull();
    // La línea sigue en el carrito y no hay forma de pagar a ciegas.
    expect(screen.getByRole('link', { name: TIRE.title })).toBeTruthy();
    expect(readCart()).toHaveLength(1);
    expect(screen.queryByRole('button', { name: /^Pagar ₡/ })).toBeNull();

    fail = false;
    fireEvent.click(within(alert).getByRole('button', { name: 'Reintentar' }));
    const pay = await screen.findByRole('button', { name: /^Pagar ₡/ });
    expect((pay as HTMLButtonElement).disabled).toBe(false);
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('con otro producto de la misma tienda disponible, se ve el pedido pero «Pagar» queda bloqueado', async () => {
    const other = offer('aceite', 's1', 'Llantera Aliada Ficticia', 20000);
    vi.stubGlobal(
      'fetch',
      vi.fn((url: string) => {
        if (url.includes('/parts/products/llanta')) return Promise.resolve(json(503, { code: 'SERVICE_UNAVAILABLE', message: 'x' }));
        if (url.includes('/parts/products/aceite')) return Promise.resolve(json(200, other));
        return Promise.resolve(json(200, { items: [] }));
      }),
    );
    addToCart(entryOf(TIRE));
    addToCart(entryOf(other));
    show();
    const pay = await screen.findByRole('button', { name: /^Pagar ₡/ });
    expect((pay as HTMLButtonElement).disabled).toBe(true);
    expect(screen.getByRole('alert').textContent).toContain('No pudimos consultar');
    expect(screen.queryByText(/ya no está disponible/)).toBeNull();
  });

  it('un 404 o un producto inactivo sí se anuncia como no disponible, sin alerta de error', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn((url: string) => {
        if (url.includes('/parts/products/llanta')) return Promise.resolve(json(404, { code: 'NOT_FOUND', message: 'x' }));
        if (url.includes('/parts/products/snorkel')) return Promise.resolve(json(200, { ...SNORKEL, status: 'PAUSED' }));
        return Promise.resolve(json(200, { items: [] }));
      }),
    );
    addToCart(entryOf(TIRE));
    addToCart(entryOf(SNORKEL));
    show();
    await waitFor(() => expect(screen.getAllByText(/ya no está disponible/)).toHaveLength(2));
    expect(screen.queryByRole('alert')).toBeNull();
    expect(screen.queryByRole('button', { name: 'Reintentar' })).toBeNull();
  });
});
