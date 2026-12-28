import { describe, expect, it } from 'vitest';
import { isSimulatorPhone, whatsappActions, whatsappLinkPath, whatsappReplyBlock, windowRemaining } from './whatsapp';

describe('whatsapp helpers (add-whatsapp-asistente)', () => {
  it('links each related object to its backoffice page', () => {
    expect(whatsappLinkPath({ kind: 'VERIFICATION_ORDER', refId: 'a b' })).toBe('/verifications/a%20b');
    expect(whatsappLinkPath({ kind: 'PARTNER_REQUEST', refId: 'x' })).toBe('/coverage/requests/x');
    expect(whatsappLinkPath({ kind: 'CLAIM', refId: 'y' })).toBe('/coverage/claims/y');
  });

  it('blocks free text outside the 24 h window, when closed or with another operator', () => {
    const base = { state: 'HUMAN' as const, windowOpen: true, assignedTo: null, assignedToMe: false };
    expect(whatsappReplyBlock(base)).toBeNull();
    expect(whatsappReplyBlock({ ...base, windowOpen: false })).toBe('windowClosed');
    expect(whatsappReplyBlock({ ...base, state: 'CLOSED' })).toBe('closed');
    expect(whatsappReplyBlock({ ...base, assignedTo: 'other' })).toBe('otherOperator');
    expect(whatsappReplyBlock({ ...base, assignedTo: 'me', assignedToMe: true })).toBeNull();
  });

  it('offers the actions that the state allows', () => {
    expect(whatsappActions({ state: 'BOT', windowOpen: true, assignedToMe: false })).toEqual({
      takeOver: true,
      returnToBot: false,
      close: true,
      reopenTemplate: false,
    });
    expect(whatsappActions({ state: 'HUMAN', windowOpen: false, assignedToMe: true })).toEqual({
      takeOver: false,
      returnToBot: true,
      close: true,
      reopenTemplate: true,
    });
    expect(whatsappActions({ state: 'CLOSED', windowOpen: false, assignedToMe: false }).close).toBe(false);
  });

  it('computes the time left in the window', () => {
    const now = Date.parse('2026-12-20T10:00:00Z');
    expect(windowRemaining('2026-12-20T12:30:00Z', now)).toEqual({ hours: 2, minutes: 30 });
    expect(windowRemaining('2026-12-20T09:59:00Z', now)).toBeNull();
    expect(windowRemaining(null, now)).toBeNull();
    expect(windowRemaining('nope', now)).toBeNull();
  });

  it('accepts local or international simulator phones', () => {
    expect(isSimulatorPhone('8888-7777')).toBe(true);
    expect(isSimulatorPhone('+506 8888 7777')).toBe(true);
    expect(isSimulatorPhone('123')).toBe(false);
  });
});
