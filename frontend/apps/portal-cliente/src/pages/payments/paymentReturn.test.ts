// @vitest-environment jsdom
import { describe, expect, it } from 'vitest';
import { paymentPath, recallPaymentReturn, rememberPaymentReturn, safeReturnPath, withReturnTo } from './paymentReturn';

describe('paymentReturn', () => {
  it('solo acepta rutas internas', () => {
    expect(safeReturnPath('/sell?step=status&vehicleId=v-1&listingId=l-1')).toBe(
      '/sell?step=status&vehicleId=v-1&listingId=l-1',
    );
    expect(safeReturnPath('//evil.example')).toBeNull();
    expect(safeReturnPath('/\\evil.example')).toBeNull();
    expect(safeReturnPath('https://evil.example')).toBeNull();
    expect(safeReturnPath('javascript:alert(1)')).toBeNull();
    expect(safeReturnPath('sell')).toBeNull();
    expect(safeReturnPath(null)).toBeNull();
  });

  it('agrega el regreso a la ruta del cobro', () => {
    expect(paymentPath('c 1', '/sell?step=status')).toBe('/payments/c%201?returnTo=%2Fsell%3Fstep%3Dstatus');
    expect(paymentPath('c1', '//evil')).toBe('/payments/c1');
    expect(withReturnTo('/payments/c1?x=1', '/sell?step=status')).toBe(
      '/payments/c1?x=1&returnTo=%2Fsell%3Fstep%3Dstatus',
    );
  });

  it('recuerda el regreso por cobro en la sesion', () => {
    rememberPaymentReturn('c-9', '/sell?step=status&vehicleId=v-1');
    expect(recallPaymentReturn('c-9')).toBe('/sell?step=status&vehicleId=v-1');
    rememberPaymentReturn('c-10', '//evil');
    expect(recallPaymentReturn('c-10')).toBeNull();
  });
});
