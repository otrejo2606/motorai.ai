import { describe, expect, it } from 'vitest';
import { normalizePlate, validateOrder, validateVerify, whatsappHref, type OrderInput } from './verifyRequest';

describe('verifyRequest', () => {
  it('requires a link or a plate', () => {
    expect(validateVerify({ link: ' ', plate: '' })).toBe('needOne');
    expect(validateVerify({ link: '', plate: 'bcd 123' })).toBeNull();
    expect(validateVerify({ link: 'https://example.com/anuncio/1', plate: '' })).toBeNull();
  });

  it('rejects links that are not http or https', () => {
    expect(validateVerify({ link: 'javascript:alert(1)', plate: '' })).toBe('invalidLink');
    expect(validateVerify({ link: 'example.com', plate: 'ABC123' })).toBe('invalidLink');
  });

  it('normalizes plates', () => {
    expect(normalizePlate(' bcd 123 ')).toBe('BCD123');
    expect(normalizePlate('cl-24567')).toBe('CL-24567');
  });

  it('builds the wa.me link only with a configured number', () => {
    expect(whatsappHref('', ['hola'])).toBeNull();
    expect(whatsappHref('+506 8888-0000', ['Hola', '', 'Placa: ABC123'])).toBe(
      'https://wa.me/50688880000?text=' + encodeURIComponent('Hola\nPlaca: ABC123'),
    );
  });

  const order: OrderInput = {
    plate: 'bcd 123',
    link: '',
    level: 'BASIC',
    contactName: 'Ana Mora',
    contactPhone: '+506 8888-0000',
    contactEmail: '',
    ownerConsent: false,
  };

  it('accepts a complete basic order', () => {
    expect(validateOrder(order)).toEqual([]);
  });

  it('flags every invalid field of an order', () => {
    expect(
      validateOrder({
        ...order,
        plate: 'ab',
        link: 'ftp://x',
        contactName: ' ',
        contactPhone: '123',
        contactEmail: 'no-at',
        level: 'FULL',
      }),
    ).toEqual(['plate', 'link', 'name', 'phone', 'email', 'consent']);
  });

  it('needs the owner consent only for the full evaluation', () => {
    expect(validateOrder({ ...order, level: 'FULL' })).toEqual(['consent']);
    expect(validateOrder({ ...order, level: 'FULL', ownerConsent: true })).toEqual([]);
  });
});
