// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { act, cleanup, render, screen } from '@testing-library/react';
import i18n from 'i18next';
import { initI18n } from '@motoria/i18n';
import { en } from '../../../../../packages/i18n/src/locales/en';
import { es } from '../../../../../packages/i18n/src/locales/es';
import { AutoSubmitForm, HostedPaymentNotice } from './HostedCheckout';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(async () => {
  cleanup();
  vi.restoreAllMocks();
  await i18n.changeLanguage('es');
});

describe('pago con formulario firmado (add-pagos-cybersource)', () => {
  it('envia por POST los campos firmados a la pagina segura, sin campos de tarjeta', () => {
    const submit = vi.spyOn(HTMLFormElement.prototype, 'submit').mockImplementation(() => undefined);
    render(
      <AutoSubmitForm
        form={{
          action: 'https://testsecureacceptance.cybersource.com/pay',
          method: 'POST',
          fields: { access_key: 'a', amount: '15000.00', currency: 'CRC', signature: 'sig=' },
        }}
      />,
    );
    const form = screen.getByTestId('hosted-checkout-form') as HTMLFormElement;
    expect(form.getAttribute('method')).toBe('post');
    expect(form.getAttribute('action')).toBe('https://testsecureacceptance.cybersource.com/pay');
    const inputs = Array.from(form.querySelectorAll('input'));
    expect(inputs.map((input) => input.name)).toEqual(['access_key', 'amount', 'currency', 'signature']);
    expect(inputs.every((input) => input.type === 'hidden')).toBe(true);
    expect(inputs.find((input) => input.name === 'amount')?.value).toBe('15000.00');
    expect(submit).toHaveBeenCalledTimes(1);
    expect(screen.getByText(es.hostedPayment.redirecting)).toBeTruthy();
  });

  it('nunca envia el formulario a una pagina que no sea https', () => {
    const submit = vi.spyOn(HTMLFormElement.prototype, 'submit').mockImplementation(() => undefined);
    render(<AutoSubmitForm form={{ action: 'javascript:alert(1)', method: 'POST', fields: { a: 'b' } }} />);
    expect(screen.queryByTestId('hosted-checkout-form')).toBeNull();
    expect(submit).not.toHaveBeenCalled();
  });

  it('es: pago aprobado, rechazado y en revision, en usted', () => {
    render(<HostedPaymentNotice result="approved" />);
    expect(screen.getByText(es.hostedPayment.approvedTitle)).toBeTruthy();
    cleanup();
    render(<HostedPaymentNotice result="declined" />);
    expect(screen.getByText(es.hostedPayment.declinedTitle)).toBeTruthy();
    expect(screen.getByRole('alert')).toBeTruthy();
    cleanup();
    render(<HostedPaymentNotice result="review" />);
    expect(screen.getByText(es.hostedPayment.reviewTitle)).toBeTruthy();
    expect(es.hostedPayment.reviewBody).toContain('Le avisaremos');
  });

  it('en: textos en ingles', async () => {
    await act(async () => {
      await i18n.changeLanguage('en');
    });
    render(<HostedPaymentNotice result="cancelled" />);
    expect(screen.getByText(en.hostedPayment.cancelledTitle)).toBeTruthy();
  });
});
