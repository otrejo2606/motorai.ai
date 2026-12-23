import { describe, expect, it } from 'vitest';
import {
  VERIFICATION_CODE,
  backofficeVerificationActions,
  isReportToken,
  reportShareUrl,
  verificationOrderActions,
  verificationSteps,
} from './verification';

const TOKEN = 'abcdefghijklmnopqrstuvwxyzABCDEFGHIJ0123-_x';

describe('verification', () => {
  it('accepts only well formed tokens and internal report paths', () => {
    expect(TOKEN).toHaveLength(43);
    expect(isReportToken(TOKEN)).toBe(true);
    expect(isReportToken('../../etc/passwd')).toBe(false);
    expect(isReportToken(undefined)).toBe(false);
    expect(reportShareUrl('https://motoriacr.com', '/informe/' + TOKEN)).toBe('https://motoriacr.com/informe/' + TOKEN);
    expect(reportShareUrl('https://motoriacr.com', '//evil.example/informe/' + TOKEN)).toBeNull();
    expect(reportShareUrl('https://motoriacr.com', '/listings/1')).toBeNull();
  });

  it('validates order codes', () => {
    expect(VERIFICATION_CODE.test('VER-AB2C3')).toBe(true);
    expect(VERIFICATION_CODE.test('VER-AB0C1')).toBe(false);
    expect(VERIFICATION_CODE.test('ver-ab2c3')).toBe(false);
  });

  it('adds the owner step only to the full evaluation', () => {
    expect(verificationSteps('BASIC')).not.toContain('WAITING_OWNER');
    expect(verificationSteps('FULL')).toContain('WAITING_OWNER');
  });

  it('offers the requester actions by status', () => {
    expect(verificationOrderActions({ status: 'PENDING_PAYMENT', checkoutUrl: '/payments/1' })).toEqual({
      pay: true,
      cancel: true,
      viewReport: false,
      share: false,
    });
    expect(verificationOrderActions({ status: 'PAID', checkoutUrl: null }).cancel).toBe(false);
    expect(verificationOrderActions({ status: 'DELIVERED', checkoutUrl: null }).share).toBe(true);
  });

  it('offers the backoffice actions by status and level', () => {
    expect(backofficeVerificationActions({ status: 'PAID', level: 'BASIC', partnerId: null }).start).toBe(true);
    const basic = backofficeVerificationActions({ status: 'IN_PROGRESS', level: 'BASIC', partnerId: null });
    expect(basic.assignPartner).toBe(false);
    expect(basic.waitOwner).toBe(false);
    expect(basic.deliver).toBe(true);
    const full = backofficeVerificationActions({ status: 'IN_PROGRESS', level: 'FULL', partnerId: 'p' });
    expect(full.waitOwner).toBe(true);
    const waiting = backofficeVerificationActions({ status: 'WAITING_OWNER', level: 'FULL', partnerId: 'p' });
    expect(waiting.deliver).toBe(false);
    expect(waiting.ownerReady).toBe(true);
    expect(backofficeVerificationActions({ status: 'DELIVERED', level: 'FULL', partnerId: 'p' }).refund).toBe(false);
  });
});
