import { describe, expect, it } from 'vitest';
import { isTrustSealActive, trustSealCodeKey, trustSealReviewState, trustSealTone } from './trustSeal';
import type { ListingTrustSeal } from './types';

const NOW = new Date('2026-12-20T12:00:00Z');
const review = (completedAt: string | null, validUntil: string | null, current: boolean) => ({
  completedAt,
  validUntil,
  current,
});

function seal(partial: Partial<ListingTrustSeal>): ListingTrustSeal {
  return {
    status: 'ACTIVE',
    validUntil: '2026-12-25T00:00:00Z',
    registry: review('2026-12-18T00:00:00Z', '2026-12-25T00:00:00Z', true),
    aiInspection: review('2026-12-10T00:00:00Z', '2027-01-09T00:00:00Z', true),
    mechanicalReview: review('2026-12-10T00:00:00Z', '2027-01-09T00:00:00Z', true),
    observations: [],
    criticalReasons: null,
    ...partial,
  };
}

describe('trustSeal', () => {
  it('shows the badge only while active and before its first expiry', () => {
    expect(isTrustSealActive(seal({}), NOW)).toBe(true);
    expect(isTrustSealActive(seal({}), new Date('2026-12-25T00:00:01Z'))).toBe(false);
    expect(isTrustSealActive(seal({ status: 'EXPIRED' }), NOW)).toBe(false);
    expect(isTrustSealActive(seal({ status: 'SUSPENDED' }), NOW)).toBe(false);
    expect(isTrustSealActive(seal({ validUntil: null }), NOW)).toBe(false);
    expect(isTrustSealActive(null, NOW)).toBe(false);
  });

  it('tells each review state', () => {
    expect(trustSealReviewState(review('2026-12-18T00:00:00Z', '2026-12-25T00:00:00Z', true), NOW)).toBe('current');
    expect(trustSealReviewState(review('2026-12-01T00:00:00Z', '2026-12-08T00:00:00Z', false), NOW)).toBe('expired');
    expect(trustSealReviewState(review('2026-12-18T00:00:00Z', '2026-12-19T00:00:00Z', true), NOW)).toBe('expired');
    expect(trustSealReviewState(review(null, null, false), NOW)).toBe('missing');
  });

  it('maps codes to translation keys', () => {
    expect(trustSealCodeKey('ALERT_COLOR_MISMATCH')).toBe('alertCode.COLOR_MISMATCH');
    expect(trustSealCodeKey('DAMAGE_MINOR')).toBe('trustSeal.damage.MINOR');
    expect(trustSealCodeKey('REGISTRY_PLEDGE')).toBe('encumbrance.PLEDGE');
    expect(trustSealCodeKey('REGISTRY_BLOCKED')).toBe('trustSeal.code.REGISTRY_BLOCKED');
    expect(trustSealCodeKey('WHATEVER')).toBe('trustSeal.code.OTHER');
  });

  it('gives a tone per status', () => {
    expect(trustSealTone('ACTIVE')).toBe('success');
    expect(trustSealTone('SUSPENDED')).toBe('error');
    expect(trustSealTone('INCOMPLETE')).toBe('neutral');
  });
});
