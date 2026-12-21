// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { initI18n } from '@motoria/i18n';
import { es } from '../../../../packages/i18n/src/locales/es';
import { ContactButtons } from './ContactButtons';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
});

describe('ContactButtons', () => {
  it('con WhatsApp del vendedor y de Motoria: el vendedor pasa por el backend y la verificacion lleva el codigo', () => {
    const onVerify = vi.fn();
    render(
      <ContactButtons
        listingId="abc-1"
        name="Toyota Corolla 2019"
        code="MOT-2587"
        sellerWhatsapp
        apiBaseUrl="https://api.motoria.test"
        motoriaWhatsapp="50688887777"
        onVerify={onVerify}
      />,
    );
    const seller = screen.getByRole('link', { name: es.commercial.contact.sellerLabel });
    expect(seller.getAttribute('href')).toBe('https://api.motoria.test/listings/abc-1/whatsapp');
    expect(seller.getAttribute('rel')).toContain('noopener');
    const verify = screen.getByRole('link', { name: es.commercial.contact.verifyLabel });
    const href = verify.getAttribute('href') ?? '';
    expect(href.startsWith('https://wa.me/50688887777?text=')).toBe(true);
    expect(decodeURIComponent(href.split('text=')[1])).toBe('Quiero verificar el Toyota Corolla 2019 MOT-2587');
    fireEvent.click(verify);
    expect(onVerify).toHaveBeenCalledTimes(1);
  });

  it('sin WhatsApp: mantiene la cita y la verificacion va a /verificar con el codigo', () => {
    render(
      <ContactButtons listingId="abc-1" name="Toyota Corolla 2019" code="MOT-2587" sellerWhatsapp={false} apiBaseUrl="" motoriaWhatsapp="" />,
    );
    expect(screen.getByRole('link', { name: es.commercial.contact.sellerNoWhatsapp }).getAttribute('href')).toBe('#agendar');
    expect(screen.getByRole('link', { name: es.commercial.contact.verify }).getAttribute('href')).toBe('/verificar?anuncio=MOT-2587');
  });
});
