// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { cleanup, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import i18n from 'i18next';
import { initI18n } from '@motoria/i18n';
import { en } from '../../../../packages/i18n/src/locales/en';
import { es } from '../../../../packages/i18n/src/locales/es';
import { DataDeletionPage, linkedAccountsUrl } from './DataDeletionPage';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(async () => {
  cleanup();
  await i18n.changeLanguage('es');
});

function show(props: { authority?: string; privacyEmail?: string; whatsappNumber?: string }) {
  render(
    <MemoryRouter>
      <DataDeletionPage authority="https://id.motoria.cr/realms/motoria" privacyEmail="" whatsappNumber="" {...props} />
    </MemoryRouter>,
  );
}

describe('DataDeletionPage', () => {
  it('cuentas vinculadas de Keycloak a partir del emisor', () => {
    expect(linkedAccountsUrl('https://id.motoria.cr/realms/motoria/')).toBe(
      'https://id.motoria.cr/realms/motoria/account/account-security/linked-accounts',
    );
    expect(linkedAccountsUrl('')).toBeNull();
  });

  it('es: dice qué se recibe de la red social y da el correo de la solicitud con el asunto', () => {
    show({ privacyEmail: 'privacidad@motoria.cr' });
    expect(screen.getByRole('heading', { name: es.dataDeletion.title })).toBeTruthy();
    expect(screen.getByText(es.dataDeletion.received.body)).toBeTruthy();
    expect(screen.getByRole('link', { name: es.dataDeletion.unlink.motoriaLink }).getAttribute('href')).toBe(
      'https://id.motoria.cr/realms/motoria/account/account-security/linked-accounts',
    );
    const mail = screen.getByRole('link', { name: 'privacidad@motoria.cr' });
    expect(mail.getAttribute('href')).toBe('mailto:privacidad@motoria.cr?subject=' + encodeURIComponent('Eliminar mis datos'));
    expect(screen.getByRole('link', { name: es.dataDeletion.self.consents }).getAttribute('href')).toBe('/consents');
  });

  it('sin correo usa WhatsApp, y sin ninguno el texto general', () => {
    show({ whatsappNumber: '50688888888' });
    expect(screen.getByRole('link', { name: es.dataDeletion.request.whatsappLink }).getAttribute('href')).toBe(
      'https://wa.me/50688888888',
    );
    cleanup();
    show({});
    expect(screen.getByText(es.dataDeletion.request.generic)).toBeTruthy();
    expect(screen.queryByRole('link', { name: /wa\.me|WhatsApp/ })).toBeNull();
  });

  it('en: textos en inglés', async () => {
    await i18n.changeLanguage('en');
    show({ privacyEmail: 'privacy@motoria.cr' });
    expect(screen.getByRole('heading', { name: en.dataDeletion.title })).toBeTruthy();
    expect(screen.getByRole('link', { name: 'privacy@motoria.cr' }).getAttribute('href')).toBe(
      'mailto:privacy@motoria.cr?subject=' + encodeURIComponent('Delete my data'),
    );
  });
});
