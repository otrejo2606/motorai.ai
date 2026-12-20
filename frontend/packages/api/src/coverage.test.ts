import { describe, expect, it } from 'vitest';
import {
  CLAIM_CODE,
  COVERAGE_REQUEST_CODE,
  canReportClaim,
  claimTone,
  coveragePeriod,
  coverageRequestActions,
  coverageStatusTone,
  coverageSteps,
  includedWarrantyActions,
  isClaimDelayed,
  isCoverageRequestOpen,
  isCovered,
  productForPartnerType,
  reconciliationNext,
  safePartnerUrl,
  validateClaimForm,
} from './coverage';
import type { CoverageOffer } from './types';

const NOW = new Date('2026-12-20T12:00:00Z');
const offer = (status: CoverageOffer['status']): CoverageOffer => ({
  id: 'o1',
  label: 'Plan',
  coverages: null,
  planMonths: 6,
  price: 100,
  deductible: null,
  currency: 'USD',
  validUntil: null,
  documentUrl: null,
  terms: null,
  status,
});

describe('coverage', () => {
  it('never shows a quote or an accepted offer as covered', () => {
    expect(isCovered({ covered: false, status: 'QUOTED' })).toBe(false);
    expect(isCovered({ covered: false, status: 'ACCEPTED' })).toBe(false);
    expect(isCovered({ covered: true, status: 'ACCEPTED' })).toBe(false);
    expect(isCovered({ covered: false, status: 'ISSUED' })).toBe(false);
    expect(isCovered({ covered: true, status: 'ISSUED' })).toBe(true);
    expect(isCovered({ covered: true, status: 'ACTIVE' })).toBe(true);
    expect(coverageStatusTone({ covered: false, status: 'QUOTED' })).toBe('info');
    expect(coverageStatusTone({ covered: true, status: 'DISBURSED' })).toBe('success');
    expect(coverageStatusTone({ covered: false, status: 'DECLINED_BY_PARTNER' })).toBe('error');
  });

  it('keeps a separate flow per product', () => {
    expect(coverageSteps('INSURANCE')).toEqual(['REQUESTED', 'SENT', 'QUOTED', 'ACCEPTED', 'ISSUED']);
    expect(coverageSteps('WARRANTY')).toEqual(['REQUESTED', 'ELIGIBILITY_CHECK', 'OFFERED', 'ACCEPTED', 'ACTIVE']);
    expect(coverageSteps('FINANCING')).toEqual(['SENT', 'IN_REVIEW', 'PREAPPROVED', 'DISBURSED']);
    expect(productForPartnerType('INSURER')).toBe('INSURANCE');
    expect(productForPartnerType('WARRANTY_PROVIDER')).toBe('WARRANTY');
    expect(productForPartnerType('BANK')).toBe('FINANCING');
  });

  it('tells open requests and buyer actions', () => {
    expect(isCoverageRequestOpen('SENT')).toBe(true);
    expect(isCoverageRequestOpen('ISSUED')).toBe(false);
    expect(isCoverageRequestOpen('EXPIRED')).toBe(false);
    expect(coverageRequestActions({ product: 'INSURANCE', status: 'QUOTED', offers: [offer('PENDING')] })).toEqual({
      acceptOffer: true,
      withdraw: true,
    });
    expect(coverageRequestActions({ product: 'INSURANCE', status: 'QUOTED', offers: [offer('EXPIRED')] }).acceptOffer).toBe(false);
    expect(coverageRequestActions({ product: 'FINANCING', status: 'SENT', offers: [] })).toEqual({
      acceptOffer: false,
      withdraw: false,
    });
    expect(coverageRequestActions({ product: 'WARRANTY', status: 'ACTIVE', offers: [] }).withdraw).toBe(false);
  });

  it('flags a claim past its SLA unless it is closed', () => {
    const claim = { status: 'IN_REVIEW' as const, statusDueAt: '2026-12-20T11:00:00Z', delayed: false };
    expect(isClaimDelayed(claim, NOW)).toBe(true);
    expect(isClaimDelayed({ ...claim, statusDueAt: '2026-12-20T13:00:00Z' }, NOW)).toBe(false);
    expect(isClaimDelayed({ ...claim, statusDueAt: null, delayed: true }, NOW)).toBe(true);
    expect(isClaimDelayed({ ...claim, status: 'CLOSED', delayed: true }, NOW)).toBe(false);
    expect(claimTone('REJECTED')).toBe('error');
    expect(claimTone('PAID')).toBe('success');
  });

  it('lets the buyer report only on an active warranty in force', () => {
    const contract = { product: 'WARRANTY' as const, active: true, status: 'ACTIVE' as const, endsAt: '2027-03-01T00:00:00Z' };
    expect(canReportClaim(contract, NOW)).toBe(true);
    expect(canReportClaim({ ...contract, endsAt: '2026-12-01T00:00:00Z' }, NOW)).toBe(false);
    expect(canReportClaim({ ...contract, product: 'INSURANCE' }, NOW)).toBe(false);
    expect(canReportClaim({ ...contract, status: 'CANCELLED', active: false }, NOW)).toBe(false);
  });

  it('validates the claim form', () => {
    expect(validateClaimForm({ description: 'Ruido fuerte en la caja', mileage: '45210' })).toEqual({});
    expect(validateClaimForm({ description: 'corto', mileage: '' })).toEqual({
      description: 'descriptionShort',
      mileage: 'mileageInvalid',
    });
    expect(validateClaimForm({ description: 'x'.repeat(2001), mileage: '-3' })).toEqual({
      description: 'descriptionLong',
      mileage: 'mileageInvalid',
    });
    expect(validateClaimForm({ description: 'Pierde aceite el motor', mileage: '12.5' }).mileage).toBe('mileageInvalid');
  });

  it('computes periods in Costa Rica time and reconciliation moves', () => {
    expect(coveragePeriod(new Date('2027-01-01T03:00:00Z'))).toBe('2026-12');
    expect(coveragePeriod(new Date('2027-01-01T07:00:00Z'))).toBe('2027-01');
    expect(coveragePeriod(new Date('2027-01-15T12:00:00Z'), -1)).toBe('2026-12');
    expect(reconciliationNext('DRAFT')).toEqual(['SENT']);
    expect(reconciliationNext('SENT')).toEqual(['CONFIRMED', 'DISPUTED']);
    expect(reconciliationNext('CLOSED')).toEqual([]);
  });

  it('checks codes, payment of the included warranty and partner links', () => {
    expect(COVERAGE_REQUEST_CODE.test('MOT-AB23C')).toBe(true);
    expect(COVERAGE_REQUEST_CODE.test('MOT-AB0OC')).toBe(false);
    expect(CLAIM_CODE.test('MOT-A-XY234')).toBe(true);
    expect(includedWarrantyActions({ status: 'PENDING_PAYMENT', checkoutUrl: 'https://pay' }).pay).toBe(true);
    expect(includedWarrantyActions({ status: 'ON_SALE', checkoutUrl: null }).pay).toBe(false);
    expect(safePartnerUrl('https://wa.me/50670000001?text=MOT-AB23C')).toBe('https://wa.me/50670000001?text=MOT-AB23C');
    expect(safePartnerUrl('javascript:alert(1)')).toBeNull();
    expect(safePartnerUrl('http://example.com')).toBeNull();
    expect(safePartnerUrl(null)).toBeNull();
  });
});
