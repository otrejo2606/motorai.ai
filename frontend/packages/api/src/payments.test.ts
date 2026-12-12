import { describe, expect, it } from 'vitest';
import { safeCheckoutUrl } from './payments';

describe('safeCheckoutUrl', () => {
  const origin = 'https://motoria.cr';

  it('mismo origen: ruta interna', () => {
    expect(safeCheckoutUrl('https://motoria.cr/payments/abc', origin)).toBe('/payments/abc');
  });

  it('proveedor externo solo con https', () => {
    expect(safeCheckoutUrl('https://pay.example.com/c/1', origin)).toBe('https://pay.example.com/c/1');
    expect(safeCheckoutUrl('http://pay.example.com/c/1', origin)).toBeNull();
  });

  it('rechaza esquemas peligrosos y vacios', () => {
    expect(safeCheckoutUrl('javascript:alert(1)', origin)).toBeNull();
    expect(safeCheckoutUrl('data:text/html,x', origin)).toBeNull();
    expect(safeCheckoutUrl(null, origin)).toBeNull();
  });
});
