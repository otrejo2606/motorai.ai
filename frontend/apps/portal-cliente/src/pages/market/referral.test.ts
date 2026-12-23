// @vitest-environment jsdom
import { beforeEach, describe, expect, it } from 'vitest';
import {
  REFERRAL_STORAGE_KEY,
  captureReferralCode,
  clearReferralCode,
  normalizeReferralCode,
  pendingReferralCode,
  whatsappShareUrl,
} from './referral';

beforeEach(() => localStorage.clear());

describe('codigo de referido', () => {
  it('valida 6 a 12 letras o numeros y lo pasa a mayusculas', () => {
    expect(normalizeReferralCode('abc123')).toBe('ABC123');
    expect(normalizeReferralCode(' AB12CD34 ')).toBe('AB12CD34');
    expect(normalizeReferralCode('ABCDEFGHIJKL')).toBe('ABCDEFGHIJKL');
    expect(normalizeReferralCode('ABC12')).toBeNull();
    expect(normalizeReferralCode('ABCDEFGHIJKLM')).toBeNull();
    expect(normalizeReferralCode('ABC-123')).toBeNull();
    expect(normalizeReferralCode('<script>')).toBeNull();
    expect(normalizeReferralCode(null)).toBeNull();
  });

  it('captura ?ref= valido en localStorage', () => {
    expect(captureReferralCode('?brand=Toyota&ref=motor123')).toBe('MOTOR123');
    expect(localStorage.getItem(REFERRAL_STORAGE_KEY)).toBe('MOTOR123');
    expect(pendingReferralCode()).toBe('MOTOR123');
  });

  it('no guarda un codigo invalido ni pisa el guardado', () => {
    captureReferralCode('?ref=GOOD1234');
    expect(captureReferralCode('?ref=x')).toBeNull();
    expect(captureReferralCode('')).toBeNull();
    expect(pendingReferralCode()).toBe('GOOD1234');
  });

  it('descarta un valor alterado en el almacenamiento y lo borra al terminar', () => {
    localStorage.setItem(REFERRAL_STORAGE_KEY, 'bad code!');
    expect(pendingReferralCode()).toBeNull();
    captureReferralCode('?ref=GOOD1234');
    clearReferralCode();
    expect(localStorage.getItem(REFERRAL_STORAGE_KEY)).toBeNull();
  });

  it('enlace de WhatsApp con el texto codificado', () => {
    expect(whatsappShareUrl('Hola https://motoriacr.com/?ref=AB12CD34')).toBe(
      'https://wa.me/?text=Hola%20https%3A%2F%2Fmotoriacr.com%2F%3Fref%3DAB12CD34',
    );
  });
});
