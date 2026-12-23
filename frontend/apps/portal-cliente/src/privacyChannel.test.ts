import { describe, expect, it } from 'vitest';
import { checkPrivacyChannel, hasPrivacyChannel, privacyChannels } from './privacyChannel';

// F20: la solicitud de eliminación de datos necesita un canal accionable; el build de la imagen lo exige.
describe('canal de privacidad', () => {
  it('acepta un correo válido o un WhatsApp internacional y limpia el formato', () => {
    expect(privacyChannels({ VITE_MOTORIA_PRIVACY_EMAIL: ' privacidad@example.org ' })).toEqual({
      email: 'privacidad@example.org',
      whatsapp: null,
    });
    expect(privacyChannels({ VITE_MOTORIA_WHATSAPP: '+506 5555-0100' })).toEqual({ email: null, whatsapp: '50655550100' });
  });

  it('descarta valores vacíos o que no sirven para un enlace', () => {
    for (const email of ['', '   ', 'sin-arroba', 'a@b', 'a@example.org?bcc=x@example.org', 'a b@example.org']) {
      expect(privacyChannels({ VITE_MOTORIA_PRIVACY_EMAIL: email }).email).toBeNull();
    }
    for (const whatsapp of ['', '123', '0000000000', 'abc']) {
      expect(privacyChannels({ VITE_MOTORIA_WHATSAPP: whatsapp }).whatsapp).toBeNull();
    }
    expect(hasPrivacyChannel(privacyChannels({}))).toBe(false);
  });

  it('sin canal, el build estricto (imagen de producción) falla y el resto avisa', () => {
    expect(checkPrivacyChannel({}, true).level).toBe('error');
    expect(checkPrivacyChannel({ VITE_MOTORIA_PRIVACY_EMAIL: 'no-es-correo' }, true).level).toBe('error');
    const warn = checkPrivacyChannel({}, false);
    expect(warn.level).toBe('warn');
    expect(warn.level === 'warn' && warn.message).toContain('VITE_MOTORIA_PRIVACY_EMAIL');
  });

  it('con un canal válido el build pasa en cualquier modo', () => {
    expect(checkPrivacyChannel({ VITE_MOTORIA_PRIVACY_EMAIL: 'privacidad@example.org' }, true)).toEqual({ level: 'ok' });
    expect(checkPrivacyChannel({ VITE_MOTORIA_WHATSAPP: '50655550100' }, true)).toEqual({ level: 'ok' });
  });
});
