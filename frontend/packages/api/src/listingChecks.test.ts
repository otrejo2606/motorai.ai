import { describe, expect, it } from 'vitest';
import { listingChecks, mileageNeedsReview, type ListingChecksInput } from './listingChecks';
import type { HealthyMileage, ReviewMileage } from './vehicleReport';

const base: ListingChecksInput = { trustLevel: 'NONE', published: true, mileage: 80000 };

function review(patch: Partial<ReviewMileage>): ReviewMileage {
  return {
    meta: {} as ReviewMileage['meta'],
    status: 'CONSISTENT',
    confirmed: true,
    readingSource: 'RULES',
    inspectionDate: '2026-03-10',
    reviewKm: 79000,
    previousKm: 70000,
    previousHigher: false,
    declaredKm: 80000,
    differenceKm: 1000,
    allowedIncreaseKm: 20000,
    toleranceKm: 500,
    maxKmPerYear: 30000,
    ...patch,
  };
}

function healthy(patch: Partial<HealthyMileage>): HealthyMileage {
  return { verify: null, review: null, ...patch } as HealthyMileage;
}

function state(input: ListingChecksInput) {
  return Object.fromEntries(listingChecks(input).map((check) => [check.key, check.state + ':' + check.detail]));
}

describe('listingChecks', () => {
  it('sin registro, sin certificado y sin tarjeta: solo la identidad queda verificada', () => {
    expect(state(base)).toEqual({
      registry: 'PENDING:REGISTRY_PENDING',
      sellerIdentity: 'VERIFIED:IDENTITY_REQUIRED_TO_PUBLISH',
      inspection: 'PENDING:INSPECTION_PENDING',
      technicalReview: 'PENDING:CARD_PENDING',
      mileage: 'PENDING:MILEAGE_DECLARED',
    });
  });

  it('todo comprobado: registro, certificado, tarjeta confirmada y kilometraje coherente', () => {
    const checks = listingChecks({
      ...base,
      trustLevel: 'REGISTRY_VERIFIED',
      registryCheckedAt: '2026-12-19T10:00:00Z',
      certificationLevel: 'MOTORIA_CERTIFIED',
      certificationValidUntil: '2027-06-20T00:00:00Z',
      healthy: healthy({ review: review({}) }),
    });
    expect(checks.map((check) => check.state)).toEqual(['VERIFIED', 'VERIFIED', 'VERIFIED', 'VERIFIED', 'VERIFIED']);
    expect(checks[4].detail).toBe('MILEAGE_MATCHES_CARD');
    expect(checks[2].level).toBe('MOTORIA_CERTIFIED');
  });

  it('una anotación del Registro nunca deja la titularidad como verificada', () => {
    expect(state({ ...base, trustLevel: 'REGISTRY_VERIFIED', transferBlocked: true }).registry).toBe('PENDING:REGISTRY_BLOCKED');
  });

  it('kilometraje menor que la tarjeta confirmada: pendiente, y «explicado» solo si el analista lo aceptó', () => {
    const data = healthy({ verify: 'REVIEW_DECLARED_BELOW', review: review({ status: 'DECLARED_BELOW_REVIEW' }) });
    expect(state({ ...base, healthy: data }).mileage).toBe('PENDING:MILEAGE_TO_VERIFY');
    expect(state({ ...base, healthy: data, mileageExplained: true }).mileage).toBe('PENDING:MILEAGE_EXPLAINED');
    expect(mileageNeedsReview(data)).toBe(true);
  });

  it('una tarjeta sin confirmar no cuenta: ni verifica la tarjeta ni marca el kilometraje', () => {
    const data = healthy({ review: review({ confirmed: false, status: 'DECLARED_BELOW_REVIEW' }) });
    const result = state({ ...base, healthy: data });
    expect(result.technicalReview).toBe('PENDING:CARD_PENDING');
    expect(result.mileage).toBe('PENDING:MILEAGE_DECLARED');
    expect(mileageNeedsReview(data)).toBe(false);
  });

  it('vehículo nuevo de agencia: la tarjeta y el kilometraje no aplican', () => {
    const result = state({ ...base, stock: 'NEW', mileage: 0 });
    expect(result.technicalReview).toBe('NOT_APPLICABLE:CARD_NEW_VEHICLE');
    expect(result.mileage).toBe('NOT_APPLICABLE:MILEAGE_NEW_VEHICLE');
  });

  it('un borrador todavía no tiene la identidad verificada', () => {
    expect(state({ ...base, published: false }).sellerIdentity).toBe('PENDING:IDENTITY_PENDING');
  });
});
