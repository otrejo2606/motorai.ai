import { describe, expect, it } from 'vitest';
import {
  inspectionReportModules,
  listingReviewModules,
  sealCodeModule,
  toneOf,
  verificationReportModules,
} from './reviewModules';
import { newDamageParts, trustSealCodeKey, trustSealSuspensionKeys } from './trustSeal';
import type { InspectionReport, ListingTrustSeal, VerificationReport } from './types';

const NOW = new Date('2026-12-20T12:00:00Z');
const review = (completedAt: string | null, validUntil: string | null, current: boolean) => ({ completedAt, validUntil, current });

function seal(partial: Partial<ListingTrustSeal> = {}): ListingTrustSeal {
  return {
    status: 'ACTIVE',
    validUntil: '2026-12-25T00:00:00Z',
    registry: review('2026-12-18T00:00:00Z', '2026-12-25T00:00:00Z', true),
    aiInspection: review('2026-12-10T00:00:00Z', '2027-01-09T00:00:00Z', true),
    mechanicalReview: review('2026-12-10T00:00:00Z', '2027-01-09T00:00:00Z', true),
    observations: [],
    criticalReasons: null,
    suspensionReasons: [],
    suspendedSince: null,
    ...partial,
  };
}

function inspection(partial: Partial<InspectionReport> = {}): InspectionReport {
  return {
    inspectionId: 'i-1',
    status: 'COMPLETED',
    level: 'MOTORIA_CERTIFIED',
    certificationId: 'c-1',
    certificationStatus: 'ACTIVE',
    certificationValid: true,
    issuedAt: '2026-12-10T00:00:00Z',
    validUntil: '2027-12-10T00:00:00Z',
    mode: 'PARTNER',
    partner: { name: 'Taller Demo (ficticio)', kind: 'WORKSHOP', province: 'SAN_JOSE' },
    partnerSeal: false,
    analyzedAt: '2026-12-10T10:00:00Z',
    decidedAt: '2026-12-10T12:00:00Z',
    reviewedByAnalyst: false,
    model: { provider: null, model: null, promptVersion: null },
    vehicle: { brand: 'Toyota', model: 'RAV4', year: '2020' },
    photos: [{ slot: 'RIGHT', publicUrl: 'https://cdn.example/right.jpg' }],
    findings: [],
    totalCostMin: null,
    totalCostMax: null,
    currency: null,
    odometerKm: 50000,
    odometerStatus: 'CONSISTENT',
    vinMatch: 'MATCH',
    plateMatch: 'MATCH',
    colorMatch: 'MATCH',
    checklist: [{ code: 'BRAKES', labelKey: null, category: null, result: 'PASS', notes: null }],
    obdCodes: [],
    ...partial,
  } as InspectionReport;
}

const scratch = {
  panel: 'FRONT_RIGHT_DOOR',
  damageType: 'SCRATCH',
  severity: 'MINOR',
  slot: 'RIGHT',
  boxX: null,
  boxY: null,
  boxWidth: null,
  boxHeight: null,
  costMin: null,
  costMax: null,
  source: 'AI',
} as InspectionReport['findings'][number];

describe('review modules', () => {
  it('uses green only for a complete review without remarks', () => {
    expect(toneOf([])).toBe('complete');
    expect(toneOf([{ tone: 'observation' }])).toBe('observation');
    expect(toneOf([{ tone: 'observation' }, { tone: 'critical' }])).toBe('critical');
  });

  it('shows a scratch as an amber remark with its photo, date and who saw it', () => {
    const [registry, body, mechanical] = inspectionReportModules(inspection({ findings: [scratch] }));
    expect(registry.tone).toBe('complete');
    expect(body.tone).toBe('observation');
    expect(body.sources).toEqual(['AI']);
    expect(body.items[0]).toMatchObject({
      tone: 'observation',
      panel: 'FRONT_RIGHT_DOOR',
      damageType: 'SCRATCH',
      photoUrl: 'https://cdn.example/right.jpg',
      date: '2026-12-10T10:00:00Z',
      source: 'AI',
    });
    expect(mechanical.tone).toBe('complete');
    expect(mechanical.sourceName).toBe('Taller Demo (ficticio)');
  });

  it('marks what a person confirmed and turns a VIN mismatch red', () => {
    const [registry, body] = inspectionReportModules(
      inspection({ vinMatch: 'MISMATCH', reviewedByAnalyst: true, findings: [{ ...scratch, source: 'ANALYST', severity: 'SEVERE' }] }),
    );
    expect(registry.tone).toBe('critical');
    expect(body.tone).toBe('critical');
    expect(body.sources).toEqual(['AI', 'PERSON']);
    expect(body.items[0].source).toBe('PERSON');
  });

  it('leaves the mechanical module pending for a remote inspection', () => {
    const mechanical = inspectionReportModules(inspection({ mode: 'REMOTE', checklist: [] }))[2];
    expect(mechanical.tone).toBe('pending');
    expect(mechanical.pendingReason).toBe('notIncluded');
  });

  it('builds the listing modules from the seal: pending, expired and suspended', () => {
    const missing = listingReviewModules(seal({ status: 'INCOMPLETE', mechanicalReview: review(null, null, false) }), null, NOW);
    expect(missing.map((module) => module.tone)).toEqual(['complete', 'complete', 'pending']);

    const expired = listingReviewModules(seal({ registry: review('2026-12-01T00:00:00Z', '2026-12-08T00:00:00Z', false) }), null, NOW);
    expect(expired[0]).toMatchObject({ tone: 'pending', expired: true, pendingReason: 'expired' });

    const suspended = listingReviewModules(seal({ status: 'SUSPENDED', suspensionReasons: ['MECHANICAL_RISK'] }), null, NOW);
    expect(suspended[2].tone).toBe('critical');
    expect(suspended[2].items[0]).toEqual({ tone: 'critical', suspensionReason: 'MECHANICAL_RISK' });
    expect(suspended[0].tone).toBe('complete');

    // add-lectura-tive-dekra: el defecto muy grave viene de la tarjeta TIVE de DEKRA, no del taller.
    const tive = listingReviewModules(
      seal({ status: 'SUSPENDED', suspensionReasons: ['MECHANICAL_RISK'], mechanicalRiskSources: ['TIVE_DEKRA'] }),
      null,
      NOW,
    );
    expect(tive[2].items[0]).toEqual({ tone: 'critical', suspensionReason: 'MECHANICAL_RISK_TIVE' });
    expect(trustSealSuspensionKeys({ suspensionReasons: ['MECHANICAL_RISK'], criticalReasons: ['MECHANICAL_TIVE_6.2', 'MECHANICAL_OBD_P0217'] }))
      .toEqual(['MECHANICAL_RISK', 'MECHANICAL_RISK_TIVE']);
  });

  it('keeps a documented scratch as an amber remark next to an active seal', () => {
    const modules = listingReviewModules(seal({ observations: ['DAMAGE_MINOR'] }), inspection({ findings: [scratch] }), NOW);
    expect(modules[1].tone).toBe('observation');
    expect(modules[1].items).toHaveLength(1);
    expect(modules[1].items[0].panel).toBe('FRONT_RIGHT_DOOR');
  });

  it('places each seal code in its module', () => {
    expect(sealCodeModule('REGISTRY_PLEDGE')).toBe('registry');
    expect(sealCodeModule('LISTING_VIN_MISMATCH')).toBe('registry');
    expect(sealCodeModule('MECHANICAL_CHECKLIST_BRAKES')).toBe('mechanical');
    expect(sealCodeModule('NEW_DAMAGE_HOOD.DENT')).toBe('body');
    expect(newDamageParts('NEW_DAMAGE_HOOD.DENT')).toEqual({ panel: 'HOOD', damageType: 'DENT' });
    expect(newDamageParts('NEW_DAMAGE_REPORTED')).toBeNull();
    expect(trustSealCodeKey('MECHANICAL_ALERT_STRUCTURAL_DAMAGE')).toBe('alertCode.STRUCTURAL_DAMAGE');
    expect(trustSealCodeKey('NEW_DAMAGE_REPORTED')).toBe('trustSeal.code.NEW_DAMAGE_REPORTED');
    expect(trustSealCodeKey('REGISTRY_OWNER_MISMATCH')).toBe('trustSeal.code.REGISTRY_OWNER_MISMATCH');
  });

  it('builds the shared verification report: registry from the provider, summaries with the verdict', () => {
    const report: VerificationReport = {
      code: 'VER-1',
      plate: 'ABC123',
      level: 'BASIC',
      deliveredAt: '2026-12-15T00:00:00Z',
      expiresAt: null,
      registry: {
        answer: 'FOUND',
        status: 'REGISTRY_VERIFIED',
        transferBlocked: true,
        transferBlockReason: 'PLEDGE',
        checkedAt: '2026-12-14T00:00:00Z',
        attributes: [],
      },
      aiSummary: 'Rayón en la puerta derecha.',
      mechanicalSummary: null,
      partner: null,
      inspectionId: null,
      conclusion: null,
      verdict: 'OBSERVATIONS',
    } as VerificationReport;
    const [registry, body, mechanical] = verificationReportModules(report, null);
    expect(registry).toMatchObject({ tone: 'critical', sources: ['REGISTRY_PROVIDER'], date: '2026-12-14T00:00:00Z' });
    expect(registry.items[0].code).toBe('REGISTRY_PLEDGE');
    expect(body).toMatchObject({ tone: 'observation', sources: ['AI', 'PERSON'], summary: 'Rayón en la puerta derecha.' });
    expect(mechanical).toMatchObject({ tone: 'pending', pendingReason: 'notIncluded' });

    const noData = verificationReportModules({ ...report, registry: null, aiSummary: null }, null);
    expect(noData[0].tone).toBe('pending');
    expect(noData[1].tone).toBe('pending');
  });
});
