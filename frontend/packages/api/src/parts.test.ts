import { describe, expect, it } from 'vitest';
import {
  addToCart,
  cartByStore,
  commonDeliveries,
  deliveryOptionsOf,
  isTireDefect,
  orderTotals,
  parseTireSize,
  partsHref,
  readCart,
  readPartsFilters,
  recentSettlementPeriods,
  removeFromCart,
  tireSizeCode,
  tireSizeLabel,
  writePartsFilters,
  type PartsOffer,
} from './parts';

function offer(patch: Partial<PartsOffer>): PartsOffer {
  return {
    id: 'o1',
    category: 'interior',
    categoryName: 'Interior',
    status: 'ACTIVE',
    condition: 'NEW',
    brandId: null,
    brandName: null,
    brandSlug: null,
    brandLogoUrl: null,
    line: 'X',
    title: 'X',
    sku: null,
    tireSize: null,
    tireSizeLabel: null,
    loadIndex: null,
    speedIndex: null,
    usage: null,
    dotYear: null,
    attributes: {},
    universal: true,
    compat: [],
    compatible: null,
    photos: [],
    warrantyMonths: null,
    price: 10000,
    currency: 'CRC',
    stock: 5,
    installAtStore: false,
    installable: false,
    pickup: true,
    shipping: false,
    installPrice: 0,
    alignmentPrice: 0,
    shippingPrice: null,
    setPrice: null,
    setPriceMode: null,
    storeId: 's1',
    storeName: 'Tienda',
    storePayInStore: false,
    province: 'SAN_JOSE',
    canton: 'Escazú',
    description: null,
    sponsored: false,
    bestSeller: false,
    moderationNote: null,
    sponsoredFrom: null,
    sponsoredUntil: null,
    updatedAt: '2026-12-01T00:00:00Z',
    requiredDrive: null,
    bodyTypes: [],
    fitNote: null,
    ...patch,
  };
}

describe('medida de llanta', () => {
  it('lee y escribe la medida como el backend', () => {
    expect(parseTireSize('225/55 R18')).toEqual({ width: 225, profile: 55, rim: 18 });
    expect(parseTireSize('LT265/70R16')).toEqual({ width: 265, profile: 70, rim: 16 });
    expect(parseTireSize('225/57R18')).toBeNull();
    expect(tireSizeCode({ width: 225, profile: 55, rim: 18 })).toBe('225/55R18');
    expect(tireSizeLabel('225/55R18')).toBe('225/55 R18');
  });
});

describe('filtros en la URL', () => {
  it('ida y vuelta, con compatibilidad y atributos', () => {
    const filters = readPartsFilters(new URLSearchParams('medida=225-55-18&carro=c1&compatible=1&marca=michelin,bosch&condicion=NEW,BAD&attr=bciGroup:24F&orden=PRICE&pagina=2'));
    expect(filters.size).toBe('225/55R18');
    expect(filters.compatible).toBe(true);
    expect(filters.brands).toEqual(['michelin', 'bosch']);
    expect(filters.conditions).toEqual(['NEW']);
    expect(filters.attrs).toEqual(['bciGroup:24F']);
    expect(filters.page).toBe(2);
    expect(readPartsFilters(writePartsFilters(filters))).toEqual(filters);
  });

  it('enlaces de una categoría', () => {
    expect(partsHref('llantas', { size: '225/55 R18', car: 'c1' })).toBe('/accesorios/llantas?medida=225%2F55R18&carro=c1');
    expect(partsHref(null, { listing: 'l1' })).toBe('/accesorios?anuncio=l1');
  });

  it('reconoce los defectos de llantas de la tarjeta TIVE', () => {
    expect(isTireDefect({ code: '8.3', group: null })).toBe(true);
    expect(isTireDefect({ code: null, group: 'Llantas' })).toBe(true);
    expect(isTireDefect({ code: '6.1', group: 'Frenos' })).toBe(false);
  });
});

describe('entrega y totales', () => {
  it('el taller aliado solo para lo que se instala', () => {
    expect(deliveryOptionsOf(offer({ installAtStore: true, installable: true, pickup: true }))).toEqual(['STORE_INSTALL', 'PICKUP', 'PARTNER_WORKSHOP']);
    expect(deliveryOptionsOf(offer({ shipping: true }))).toEqual(['PICKUP', 'SHIPPING']);
    expect(commonDeliveries([offer({ pickup: true }), offer({ pickup: false, shipping: true })])).toEqual([]);
  });

  it('suma productos, instalación, alineación y envío', () => {
    const tire = offer({ tireSize: '225/55R18', price: 98500, installAtStore: true, installPrice: 2500, alignmentPrice: 5000 });
    const mats = offer({ price: 45000, shippingPrice: 3500, shipping: true });
    expect(orderTotals([{ offer: tire, quantity: 4, install: true, alignment: true }, { offer: mats, quantity: 1, install: false, alignment: false }], 'STORE_INSTALL')).toEqual({
      products: 439000,
      services: 15000,
      shipping: 0,
      discount: 0,
      total: 454000,
    });
    expect(orderTotals([{ offer: mats, quantity: 1, install: false, alignment: false }], 'SHIPPING').total).toBe(48500);
  });
});

describe('carrito', () => {
  it('agrupa por tienda: un pedido y un pago por tienda', () => {
    addToCart({ offerId: 'a', storeId: 's1', storeName: 'Uno', title: 'A', price: 1, quantity: 40, install: false, alignment: false });
    addToCart({ offerId: 'b', storeId: 's2', storeName: 'Dos', title: 'B', price: 1, quantity: 1, install: false, alignment: false });
    addToCart({ offerId: 'c', storeId: 's1', storeName: 'Uno', title: 'C', price: 1, quantity: 1, install: false, alignment: false });
    expect(readCart().find((entry) => entry.offerId === 'a')?.quantity).toBe(20);
    expect(cartByStore(readCart()).map((group) => [group.storeId, group.entries.length])).toEqual([
      ['s1', 2],
      ['s2', 1],
    ]);
    removeFromCart(['a', 'b', 'c']);
    expect(readCart()).toEqual([]);
  });
});

describe('liquidación quincenal', () => {
  it('lista las quincenas cerradas', () => {
    expect(recentSettlementPeriods(new Date(2026, 11, 22), 3)).toEqual(['2026-12-1', '2026-11-2', '2026-11-1']);
    expect(recentSettlementPeriods(new Date(2026, 0, 3), 2)).toEqual(['2025-12-2', '2025-12-1']);
  });
});
