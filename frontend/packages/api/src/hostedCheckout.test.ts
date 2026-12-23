import { describe, expect, it } from 'vitest';
import { parseHostedPaymentResult, safeFormAction } from './hostedCheckout';

describe('pago con formulario firmado (add-pagos-cybersource)', () => {
  it('solo envia el formulario a la pagina https del procesador', () => {
    expect(safeFormAction('https://testsecureacceptance.cybersource.com/pay')).toBe(
      'https://testsecureacceptance.cybersource.com/pay',
    );
    expect(safeFormAction('http://secureacceptance.cybersource.com/pay')).toBeNull();
    expect(safeFormAction('javascript:alert(1)')).toBeNull();
    expect(safeFormAction('/pay')).toBeNull();
    expect(safeFormAction(null)).toBeNull();
  });

  it('acepta solo los resultados conocidos', () => {
    expect(parseHostedPaymentResult('approved')).toBe('approved');
    expect(parseHostedPaymentResult('review')).toBe('review');
    expect(parseHostedPaymentResult('declined')).toBe('declined');
    expect(parseHostedPaymentResult('cancelled')).toBe('cancelled');
    expect(parseHostedPaymentResult('error')).toBe('error');
    expect(parseHostedPaymentResult('<script>')).toBeNull();
    expect(parseHostedPaymentResult(null)).toBeNull();
  });
});
