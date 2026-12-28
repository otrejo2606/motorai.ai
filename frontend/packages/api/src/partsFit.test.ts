import { describe, expect, it } from 'vitest';
import { addKitToCart, keepCompleteKits, kitLineDiscount, kitPurchaseStores, orderTotals, readCart, removeFromCart, updateCartEntry, type CartEntry, type PartsOffer } from './parts';
import { boltPatternLabel, fitVehicleQuery, kitCartEntries, monthlyPayment, type FitKit } from './partsFit';

const offer = (id: string, storeId: string, price: number, tire = false) =>
  ({ id, storeId, storeName: 'Tienda ' + storeId, title: 'Producto ' + id, price, installAtStore: true, tireSize: tire ? '265/65R17' : null }) as unknown as PartsOffer;

const kit: FitKit = {
  id: 'k1',
  name: 'Kit Aventura 4x4',
  description: null,
  discountPct: 10,
  items: [
    { offer: offer('snorkel', 's1', 189000), quantity: 1, status: 'FITS', reasons: [], lineTotal: 189000, discount: 18900 },
    { offer: offer('llanta', 's1', 112500, true), quantity: 4, status: 'FITS', reasons: [], lineTotal: 450000, discount: 45000 },
    { offer: offer('barra', 's2', 24000), quantity: 1, status: 'FITS_WITH_NOTE', reasons: [], lineTotal: 24000, discount: 2400 },
  ],
  listTotal: 663000,
  discount: 66300,
  total: 596700,
  stores: 2,
};

describe('kits de Motoria', () => {
  it('descuenta solo las unidades del kit', () => {
    expect(kitLineDiscount(112500, 4, 4, 10)).toBe(45000);
    expect(kitLineDiscount(112500, 5, 4, 10)).toBe(45000);
    expect(kitLineDiscount(112500, 3, 4, 10)).toBe(0);
    expect(kitLineDiscount(112500, 4, undefined, undefined)).toBe(0);
  });

  it('«Armar mi kit» pone cada producto con el kit y el total muestra el descuento', () => {
    addKitToCart(kitCartEntries(kit));
    const cart = readCart();
    expect(cart.map((entry) => [entry.offerId, entry.quantity, entry.kitId])).toEqual([
      ['snorkel', 1, 'k1'],
      ['llanta', 4, 'k1'],
      ['barra', 1, 'k1'],
    ]);
    const lines = cart
      .filter((entry) => entry.storeId === 's1')
      .map((entry) => ({
        offer: kit.items.find((line) => line.offer.id === entry.offerId)!.offer,
        quantity: entry.quantity,
        install: false,
        alignment: false,
        kitQuantity: entry.kitQuantity,
        kitDiscountPct: entry.kitDiscountPct,
      }));
    expect(orderTotals(lines, 'PICKUP')).toMatchObject({ products: 639000, discount: 63900, total: 575100 });
    removeFromCart(['snorkel', 'llanta', 'barra']);
  });

  it('si quita un producto o baja la cantidad, el kit queda como compra suelta', () => {
    addKitToCart(kitCartEntries(kit));
    updateCartEntry('llanta', { quantity: 2 });
    expect(readCart().every((entry) => entry.kitId === undefined)).toBe(true);
    removeFromCart(['snorkel', 'llanta', 'barra']);

    addKitToCart(kitCartEntries(kit));
    removeFromCart(['barra']);
    expect(readCart().map((entry) => entry.kitId)).toEqual([undefined, undefined]);
    removeFromCart(['snorkel', 'llanta']);
  });

  it('pagar el pedido de una tienda no rompe el kit en la otra', () => {
    addKitToCart(kitCartEntries(kit));
    removeFromCart(['snorkel', 'llanta'], true);
    expect(readCart().map((entry) => [entry.offerId, entry.kitId])).toEqual([['barra', 'k1']]);
    removeFromCart(['barra']);
  });

  it('las tiendas de un kit de varias tiendas se pagan juntas', () => {
    const entries = kitCartEntries(kit);
    expect([...kitPurchaseStores(entries)].sort()).toEqual(['s1', 's2']);
    expect(kitPurchaseStores(entries.filter((entry) => entry.storeId === 's1')).size).toBe(0);
  });

  it('keepCompleteKits deja intactas las compras sueltas', () => {
    const loose: CartEntry = { offerId: 'x', storeId: 's1', storeName: null, title: 'X', price: 1, quantity: 1, install: false, alignment: false };
    expect(keepCompleteKits([loose])).toEqual([loose]);
  });
});

describe('vehículo y cuotas', () => {
  it('arma la consulta según el origen del vehículo', () => {
    expect(fitVehicleQuery({ kind: 'garage', carId: 'c1', drivetrain: 'FOUR_WD' }, null, 0, 8)).toEqual({
      path: '/me/parts/for-vehicle/c1',
      query: { drivetrain: 'FOUR_WD', section: undefined, page: undefined, size: 8 },
    });
    expect(fitVehicleQuery({ kind: 'listing', listingId: 'l1' }, 'aros', 2, 8).query).toMatchObject({ listingId: 'l1', section: 'aros', page: 2 });
    expect(fitVehicleQuery({ kind: 'manual', make: 'MITSUBISHI', model: 'MITSUBISHI.MONTERO-SPORT', year: 2014 }, null, 0, 4)).toMatchObject({
      path: '/parts/for-vehicle',
      query: { make: 'MITSUBISHI', model: 'MITSUBISHI.MONTERO-SPORT', year: 2014 },
    });
  });

  it('escribe el patrón de pernos como en Costa Rica', () => {
    expect(boltPatternLabel('6x139.7')).toBe('6×139,7');
    expect(boltPatternLabel('6x139.7', 'en')).toBe('6×139.7');
    expect(boltPatternLabel(null)).toBe('');
  });

  it('calcula la cuota con el sistema francés', () => {
    expect(monthlyPayment(596700, 0, 60)).toBe(9945);
    expect(monthlyPayment(1200000, 12, 12)).toBe(106619);
    expect(monthlyPayment(0, 12, 60)).toBe(0);
  });
});
