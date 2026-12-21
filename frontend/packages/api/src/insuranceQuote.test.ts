import { describe, expect, it } from 'vitest';
import {
  EMPTY_QUOTE_DRAFT,
  INSURANCE_QUOTE_CODE,
  buildInsuranceQuoteRequest,
  cheapestOption,
  insuranceQuoteTone,
  isAdult,
  isQuoteOptionChoosable,
  maskHolderId,
  normalizeHolderId,
  quoteDraftFromPrefill,
  quoteHasPolicy,
  quotesForPlate,
  validateQuoteStep,
  type InsuranceQuoteDraft,
} from './insuranceQuote';
import type { InsuranceQuote, InsuranceQuoteOption } from './types';

const TODAY = '2026-12-21';

const DRAFT: InsuranceQuoteDraft = {
  ...EMPTY_QUOTE_DRAFT,
  plate: 'bkl-482',
  brand: 'Toyota',
  model: 'Corolla',
  year: '2019',
  insuredValue: '10 000 000',
  name: 'Ana Mora',
  idNumber: '1-0234-0567',
  birthDate: '1990-05-04',
  province: 'CARTAGO',
  phone: '8888-7777',
  email: 'ana@demo.cr',
};

function option(overrides: Partial<InsuranceQuoteOption> = {}): InsuranceQuoteOption {
  return {
    id: 'o-1',
    insurer: 'Aseguradora Demo A (ficticia)',
    product: null,
    annualPremium: 409900,
    monthlyPremium: 35900,
    currency: 'CRC',
    coverages: ['CIVIL_LIABILITY'],
    deductible: '15 %',
    conditions: null,
    validUntil: '2027-01-05T15:00:00Z',
    valid: true,
    chosen: false,
    ...overrides,
  };
}

function quote(overrides: Partial<InsuranceQuote> = {}): InsuranceQuote {
  return {
    id: 'q-1',
    code: 'MOT-C-ABCDE',
    status: 'QUOTED',
    origin: 'LISTING',
    listingId: null,
    vehicle: { plate: 'BKL-482', brand: 'Toyota', model: 'Corolla', year: 2019, type: 'CAR', use: 'PRIVATE', insuredValue: 10_000_000, currency: 'CRC' },
    holder: { name: 'Ana Mora', idType: 'CEDULA', idMasked: '*****0567', province: 'CARTAGO', phone: null, email: null },
    coverages: ['CIVIL_LIABILITY'],
    deductible: 'MEDIUM',
    requestedAt: '2026-12-21T15:00:00Z',
    quotedAt: '2026-12-21T15:00:00Z',
    validUntil: '2027-01-05T15:00:00Z',
    options: [option(), option({ id: 'o-2', insurer: 'Aseguradora Demo B (ficticia)', annualPremium: 348200 })],
    chosenOptionId: null,
    chosenAt: null,
    failureReason: null,
    formalization: null,
    advisorName: 'GSI (demo)',
    advisorLicense: null,
    platformName: 'Broker Nexus',
    ...overrides,
  };
}

describe('cotizacion de seguro en linea (D14)', () => {
  it('valida cedula y DIMEX de Costa Rica y enmascara la identificacion', () => {
    expect(normalizeHolderId('CEDULA', '1-0234-0567')).toBe('102340567');
    expect(normalizeHolderId('CEDULA', '012345678')).toBeNull();
    expect(normalizeHolderId('DIMEX', '155812345678')).toBe('155812345678');
    expect(normalizeHolderId('DIMEX', '1558123')).toBeNull();
    expect(maskHolderId('102340567')).toBe('*****0567');
    expect(maskHolderId('')).toBe('');
  });

  it('exige mayoria de edad', () => {
    expect(isAdult('2008-12-21', TODAY)).toBe(true);
    expect(isAdult('2008-12-22', TODAY)).toBe(false);
    expect(isAdult('no-date', TODAY)).toBe(false);
  });

  it('valida cada paso por separado', () => {
    expect(validateQuoteStep('vehicle', DRAFT, TODAY)).toEqual({});
    expect(validateQuoteStep('driver', DRAFT, TODAY)).toEqual({});
    expect(validateQuoteStep('coverages', DRAFT, TODAY)).toEqual({});
    expect(validateQuoteStep('vehicle', { ...DRAFT, year: '2030', insuredValue: '0' }, TODAY)).toEqual({ year: 'year', insuredValue: 'value' });
    expect(validateQuoteStep('driver', { ...DRAFT, idType: 'DIMEX', birthDate: '2015-01-01', email: 'x' }, TODAY)).toEqual({
      idNumber: 'dimex',
      birthDate: 'adult',
      email: 'email',
    });
    expect(validateQuoteStep('coverages', { ...DRAFT, coverages: [] }, TODAY)).toEqual({ coverages: 'coverages' });
  });

  it('arma el cuerpo con la identificacion normalizada y el consentimiento con version', () => {
    const body = buildInsuranceQuoteRequest(DRAFT, 'LISTING', { listingId: 'l-1' }, '2026-12-COT', true);
    expect(body.vehicle).toEqual({
      plate: 'BKL-482',
      brand: 'Toyota',
      model: 'Corolla',
      year: 2019,
      type: 'CAR',
      use: 'PRIVATE',
      insuredValue: 10_000_000,
      currency: 'CRC',
    });
    expect(body.holder.idNumber).toBe('102340567');
    expect(body.listingId).toBe('l-1');
    expect(body.consentAccepted).toBe(true);
    expect(body.consentVersion).toBe('2026-12-COT');
  });

  it('prellena desde el anuncio, Mi Garaje y el perfil', () => {
    const fromListing = quoteDraftFromPrefill({
      origin: 'LISTING',
      vehicle: { plate: 'BKL482', brand: 'Toyota', model: 'Corolla', year: 2019, type: 'MOTORHOME', use: null, insuredValue: 11_500_000.4, currency: 'USD' },
      holder: { name: 'Ana', idType: null, idMasked: null, province: null, phone: '8888', email: 'a@b.cr' },
      vehicleKey: 'P:BKL482',
    });
    expect(fromListing.plate).toBe('BKL482');
    expect(fromListing.type).toBe('MOTORHOME');
    expect(fromListing.insuredValue).toBe('11500000');
    expect(fromListing.currency).toBe('USD');
    expect(fromListing.name).toBe('Ana');
    const fromGarage = quoteDraftFromPrefill(null, { vehicle: { plate: 'CDE123', brand: 'Mazda', model: 'CX-5', year: 2020 } });
    expect(fromGarage.plate).toBe('CDE123');
    expect(fromGarage.year).toBe('2020');
  });

  it('solo se elige una opcion vigente de una cotizacion con opciones; elegir no es tener poliza', () => {
    const now = new Date('2026-12-22T00:00:00Z');
    expect(isQuoteOptionChoosable(quote(), option(), now)).toBe(true);
    expect(isQuoteOptionChoosable(quote({ status: 'CHOSEN' }), option(), now)).toBe(false);
    expect(isQuoteOptionChoosable(quote(), option(), new Date('2027-02-01T00:00:00Z'))).toBe(false);
    expect(insuranceQuoteTone('CHOSEN')).toBe('info');
    expect(insuranceQuoteTone('FAILED')).toBe('error');
    expect(quoteHasPolicy(quote({ status: 'CHOSEN', formalization: { requestId: 'r', requestCode: 'MOT-ABCDE', status: 'ACCEPTED', policyInForce: false } }))).toBe(false);
    expect(quoteHasPolicy(quote({ status: 'CHOSEN', formalization: { requestId: 'r', requestCode: 'MOT-ABCDE', status: 'ACTIVE', policyInForce: true } }))).toBe(true);
  });

  it('agrupa por placa y encuentra la opcion mas barata', () => {
    expect(quotesForPlate([quote()], 'bkl482')).toHaveLength(1);
    expect(quotesForPlate([quote()], 'XYZ999')).toHaveLength(0);
    expect(cheapestOption(quote())?.id).toBe('o-2');
    expect(cheapestOption(quote({ options: [] }))).toBeNull();
    expect(INSURANCE_QUOTE_CODE.test('MOT-C-ABCDE')).toBe(true);
    expect(INSURANCE_QUOTE_CODE.test('MOT-ABCDE')).toBe(false);
  });
});
