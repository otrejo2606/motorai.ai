import { describe, expect, it } from 'vitest';
import { agencyContact } from './agencyContact';

describe('agencyContact', () => {
  it('prefiere el correo configurado', () => {
    expect(agencyContact('agencias@example.com', '50670000000', 'Planes')).toEqual({
      kind: 'email',
      href: 'mailto:agencias@example.com?subject=Planes',
    });
  });

  it('sin correo usa el WhatsApp de Motoria y, sin numero, publicar como agencia', () => {
    expect(agencyContact(null, '+506 7000-0000', 'Hola').href).toBe('https://wa.me/50670000000?text=Hola');
    expect(agencyContact('no-es-correo', '', 'Hola')).toEqual({ kind: 'sell', href: '/sell' });
  });
});
