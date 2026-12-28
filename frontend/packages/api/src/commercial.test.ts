import { describe, expect, it } from 'vitest';
import {
  assistedSaleCommission,
  findAgencyPlan,
  isWhatsappNumber,
  saleForListing,
  sellerWhatsappHref,
  shareTitle,
  verifyMessage,
  verifyRequestHref,
  type AssistedSale,
} from './commercial';

const PRIVATE = { rate: 0.01, minFee: 100, maxFee: 500 };
const DEALER = { rate: 0.005, minFee: 75, maxFee: 250 };

describe('venta asistida: calculadora (misma regla que el backend)', () => {
  it('el ejemplo del plan: USD 20.000 son 200 y con la verificacion pagada 171', () => {
    expect(assistedSaleCommission(20000, PRIVATE, 29, false).commission).toBe(200);
    expect(assistedSaleCommission(20000, PRIVATE, 29, true).commission).toBe(171);
  });

  it('minimo y maximo de particular y de agencia', () => {
    expect(assistedSaleCommission(5000, PRIVATE, 29, false).commission).toBe(100);
    expect(assistedSaleCommission(10001, PRIVATE, 29, false).commission).toBe(100.01);
    expect(assistedSaleCommission(80000, PRIVATE, 29, false).commission).toBe(500);
    expect(assistedSaleCommission(8000, DEALER, 29, false).commission).toBe(75);
    expect(assistedSaleCommission(90000, DEALER, 29, true).commission).toBe(221);
  });

  it('sin comprador atribuible o sin precio no hay comision', () => {
    expect(assistedSaleCommission(20000, PRIVATE, 29, true, false)).toEqual({ gross: 0, credit: 0, commission: 0 });
    expect(assistedSaleCommission(0, PRIVATE, 29, true).commission).toBe(0);
    expect(assistedSaleCommission(Number.NaN, PRIVATE, 29, true).commission).toBe(0);
  });

  it('el credito nunca deja la comision bajo cero', () => {
    const quote = assistedSaleCommission(500, { rate: 0.01, minFee: 0, maxFee: 20 }, 29, true);
    expect(quote).toEqual({ gross: 5, credit: 5, commission: 0 });
  });
});

describe('ficha: dos botones', () => {
  it('«Escribir al vendedor» pasa por el backend, sin el numero', () => {
    expect(sellerWhatsappHref('/api/', 'abc')).toBe('/api/listings/abc/whatsapp');
  });

  it('«Pedir verificacion» abre el WhatsApp de Motoria con el codigo', () => {
    expect(verifyMessage(' Toyota RAV4 2019 ', 'MOT-2587')).toBe('Quiero verificar el Toyota RAV4 2019 MOT-2587');
    const href = verifyRequestHref('+506 7000-0000', 'Toyota RAV4', 'MOT-2587');
    expect(href).toBe('https://wa.me/50670000000?text=' + encodeURIComponent('Quiero verificar el Toyota RAV4 MOT-2587'));
  });

  it('sin numero de Motoria lleva a /verificar con el anuncio, nunca con la placa', () => {
    expect(verifyRequestHref('', 'RAV4', 'MOT-2587')).toBe('/verificar?anuncio=MOT-2587');
    expect(verifyRequestHref('', 'RAV4', 'MOT-2345A')).toBe('/verificar');
    expect(verifyRequestHref('123', 'RAV4', null)).toBe('/verificar');
  });

  it('compartir incluye el codigo', () => {
    expect(shareTitle('RAV4', '₡10 000 000', 'MOT-2587')).toBe('RAV4 · ₡10 000 000 · MOT-2587');
    expect(shareTitle('RAV4', '₡1', null)).toBe('RAV4 · ₡1');
  });

  it('valida el WhatsApp del vendedor como el backend', () => {
    expect(isWhatsappNumber('')).toBe(true);
    expect(isWhatsappNumber('8888-7777')).toBe(true);
    expect(isWhatsappNumber('+1 415 555 0100')).toBe(true);
    expect(isWhatsappNumber('8888')).toBe(false);
    expect(isWhatsappNumber('llame al 88887777')).toBe(false);
  });
});

describe('planes de agencia y solicitudes', () => {
  it('encuentra el plan sin distinguir mayusculas', () => {
    const plans = [{ code: 'AGENCIA-25', maxListings: 25, monthlyPrice: 39, currency: 'USD' }];
    expect(findAgencyPlan(plans, 'agencia-25')?.monthlyPrice).toBe(39);
    expect(findAgencyPlan(plans, 'OTRO')).toBeUndefined();
    expect(findAgencyPlan(undefined, 'AGENCIA-25')).toBeUndefined();
  });

  it('prefiere la solicitud abierta del anuncio', () => {
    const sale = (id: string, listingId: string, status: AssistedSale['status']) => ({ id, listingId, status }) as AssistedSale;
    const sales = [sale('1', 'L', 'CANCELLED'), sale('2', 'L', 'ACTIVE'), sale('3', 'X', 'REQUESTED')];
    expect(saleForListing(sales, 'L')?.id).toBe('2');
    expect(saleForListing([sale('1', 'L', 'CLOSED')], 'L')?.id).toBe('1');
    expect(saleForListing(sales, 'Z')).toBeUndefined();
  });
});
