import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  DEFAULT_PAYMENT_FORM_ORIGINS,
  configurePaymentDestinations,
  parseOriginList,
  resetPaymentDestinations,
  safePaymentDestination,
} from './paymentDestinations';
import { safeCheckoutUrl, safeDocumentUrl } from './payments';
import { safeFormAction } from './hostedCheckout';

const origin = 'https://motoriacr.com';

beforeEach(() => {
  vi.spyOn(console, 'warn').mockImplementation(() => undefined);
});

afterEach(() => {
  resetPaymentDestinations();
  vi.restoreAllMocks();
});

describe('safeCheckoutUrl', () => {
  it('mismo origen: ruta interna', () => {
    expect(safeCheckoutUrl('https://motoriacr.com/payments/abc', origin)).toBe('/payments/abc');
    expect(safeCheckoutUrl('/payments/abc?returnTo=%2Fgarage#pago', origin)).toBe('/payments/abc?returnTo=%2Fgarage#pago');
  });

  it('S01: un https cualquiera ya no basta; solo los procesadores configurados para el cobro', () => {
    expect(safeCheckoutUrl('https://pay.example.com/c/1', origin)).toBeNull();
    configurePaymentDestinations({ checkout: ['https://pay.example.com'] });
    expect(safeCheckoutUrl('https://pay.example.com/c/1', origin)).toBe('https://pay.example.com/c/1');
    expect(safeCheckoutUrl('http://pay.example.com/c/1', origin)).toBeNull();
    expect(safeCheckoutUrl('https://pay.example.com.evil.test/c/1', origin)).toBeNull();
    expect(safeCheckoutUrl('https://pay.example.com:8443/c/1', origin)).toBeNull();
    expect(safeCheckoutUrl('https://usuario:clave@pay.example.com/c/1', origin)).toBeNull();
    expect(safeCheckoutUrl('https://pay.example.com@evil.test/c/1', origin)).toBeNull();
  });

  it('S01: las listas son por finalidad: el host del formulario de tarjeta no sirve como página de cobro ni de comprobante', () => {
    const cybersource = DEFAULT_PAYMENT_FORM_ORIGINS[0] + '/pay';
    expect(safeFormAction(cybersource)).toBe(cybersource);
    expect(safeCheckoutUrl(cybersource, origin)).toBeNull();
    expect(safeDocumentUrl(cybersource, origin)).toBeNull();
    configurePaymentDestinations({ document: ['https://facturas.example.com'] });
    expect(safeDocumentUrl('https://facturas.example.com/f/1.pdf', origin)).toBe('https://facturas.example.com/f/1.pdf');
    expect(safeCheckoutUrl('https://facturas.example.com/f/1.pdf', origin)).toBeNull();
  });

  it('S01: una ruta interna se normaliza y nunca sale del sitio', () => {
    // «//host» y la barra invertida son URL de otro sitio para el navegador aunque empiecen con «/».
    expect(safeCheckoutUrl('https://motoriacr.com//evil.test/pago', origin)).toBeNull();
    expect(safeCheckoutUrl('//evil.test/pago', origin)).toBeNull();
    expect(safeCheckoutUrl('/\\evil.test/pago', origin)).toBeNull();
    expect(safeCheckoutUrl('\\\\evil.test/pago', origin)).toBeNull();
    expect(safeCheckoutUrl('/payments/\tabc', origin)).toBeNull();
    expect(safeCheckoutUrl('/payments/../payments/abc', origin)).toBe('/payments/abc');
    expect(safeCheckoutUrl('payments/abc', origin)).toBe('/payments/abc');
  });

  it('rechaza esquemas peligrosos y vacios', () => {
    expect(safeCheckoutUrl('javascript:alert(1)', origin)).toBeNull();
    expect(safeCheckoutUrl('data:text/html,x', origin)).toBeNull();
    expect(safeCheckoutUrl(null, origin)).toBeNull();
    expect(safeCheckoutUrl('', origin)).toBeNull();
  });

  it('un destino rechazado se anota en la consola solo con su origen (sin ruta ni parámetros)', () => {
    safeCheckoutUrl('https://otro.example.com/c/1?token=secreto', origin);
    expect(console.warn).toHaveBeenCalledTimes(1);
    expect(JSON.stringify(vi.mocked(console.warn).mock.calls)).toContain('https://otro.example.com');
    expect(JSON.stringify(vi.mocked(console.warn).mock.calls)).not.toContain('secreto');
  });
});

describe('safeFormAction (formulario firmado de la tarjeta)', () => {
  it('por defecto solo CyberSource Secure Acceptance, en https', () => {
    expect(safeFormAction('https://testsecureacceptance.cybersource.com/pay')).toBe('https://testsecureacceptance.cybersource.com/pay');
    expect(safeFormAction('https://secureacceptance.cybersource.com/pay')).toBe('https://secureacceptance.cybersource.com/pay');
    expect(safeFormAction('https://evil.example.com/pay')).toBeNull();
    expect(safeFormAction('https://secureacceptance.cybersource.com.evil.test/pay')).toBeNull();
    expect(safeFormAction('http://secureacceptance.cybersource.com/pay')).toBeNull();
  });

  it('con otra lista configurada, solo esa', () => {
    configurePaymentDestinations({ form: ['https://pagos.example.com'] });
    expect(safeFormAction('https://pagos.example.com/pay')).toBe('https://pagos.example.com/pay');
    expect(safeFormAction('https://secureacceptance.cybersource.com/pay')).toBeNull();
  });

  it('nunca el propio sitio ni una ruta relativa', () => {
    expect(safePaymentDestination('form', '/pay', origin)).toBeNull();
    expect(safePaymentDestination('form', 'https://motoriacr.com/pay', origin)).toBeNull();
  });
});

describe('parseOriginList (variables VITE_PAYMENT_*_ORIGINS)', () => {
  it('acepta orígenes https separados por espacios o comas y los normaliza', () => {
    expect(parseOriginList(' https://a.example.com  https://b.example.com/pay,https://C.example.com:8443 ')).toEqual([
      'https://a.example.com',
      'https://b.example.com',
      'https://c.example.com:8443',
    ]);
  });

  it('descarta lo que no es un origen https exacto', () => {
    expect(parseOriginList('http://a.example.com https://*.example.com javascript:alert(1) nada')).toEqual([]);
    expect(parseOriginList(undefined)).toEqual([]);
    expect(parseOriginList('')).toEqual([]);
  });
});
