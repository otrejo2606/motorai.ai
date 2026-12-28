// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { initI18n } from '@motoria/i18n';
import { es } from '../../../../packages/i18n/src/locales/es';
import { ContactButtons } from './ContactButtons';

const authState = { isAuthenticated: true };
const signIn = vi.fn();
const mutate = vi.fn();
vi.mock('react-oidc-context', () => ({ useAuth: () => authState }));
vi.mock('@motoria/ui', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@motoria/ui')>()),
  useSignIn: () => signIn,
}));
vi.mock('@motoria/api', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@motoria/api')>()),
  useSellerWhatsapp: () => ({ mutate, isPending: false, error: null }),
}));

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
});

describe('ContactButtons', () => {
  it('con sesion: el vendedor pasa por el backend y la verificacion lleva el codigo', () => {
    authState.isAuthenticated = true;
    const onVerify = vi.fn();
    render(
      <ContactButtons
        listingId="abc-1"
        name="Toyota Corolla 2019"
        code="MOT-2587"
        sellerWhatsapp
        motoriaWhatsapp="50688887777"
        onVerify={onVerify}
      />,
    );
    fireEvent.click(screen.getByRole('button', { name: es.commercial.contact.sellerLabel }));
    expect(mutate).toHaveBeenCalledWith('abc-1', expect.anything());
    expect(signIn).not.toHaveBeenCalled();
    const verify = screen.getByRole('link', { name: es.commercial.contact.verifyLabel });
    const href = verify.getAttribute('href') ?? '';
    expect(href.startsWith('https://wa.me/50688887777?text=')).toBe(true);
    expect(decodeURIComponent(href.split('text=')[1])).toBe('Quiero verificar el Toyota Corolla 2019 MOT-2587');
    fireEvent.click(verify);
    expect(onVerify).toHaveBeenCalledTimes(1);
  });

  it('sin sesion: pide iniciar sesion antes de abrir WhatsApp', () => {
    authState.isAuthenticated = false;
    mutate.mockClear();
    render(<ContactButtons listingId="abc-1" name="Toyota Corolla 2019" code="MOT-2587" sellerWhatsapp motoriaWhatsapp="" />);
    expect(screen.getByText(es.commercial.contact.sellerSignIn)).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: es.commercial.contact.sellerLabel }));
    expect(signIn).toHaveBeenCalledTimes(1);
    expect(mutate).not.toHaveBeenCalled();
  });

  it('sin WhatsApp: mantiene la cita y la verificacion va a /verificar con el codigo', () => {
    render(
      <ContactButtons listingId="abc-1" name="Toyota Corolla 2019" code="MOT-2587" sellerWhatsapp={false} motoriaWhatsapp="" />,
    );
    expect(screen.getByRole('link', { name: es.commercial.contact.sellerNoWhatsapp }).getAttribute('href')).toBe('#agendar');
    expect(screen.getByRole('link', { name: es.commercial.contact.verify }).getAttribute('href')).toBe('/verificar?anuncio=MOT-2587');
  });
});
