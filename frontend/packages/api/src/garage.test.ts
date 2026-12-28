import { describe, expect, it } from 'vitest';
import {
  garageCarTitle,
  garageCoverageVehicle,
  garageInsuranceState,
  garageSellHref,
  garageVerifyHref,
  isGaragePlate,
  isoDatePlusDays,
  normalizeGaragePlate,
  safeGarageReportLink,
  savedVerificationIds,
  type Garage,
  type GarageCar,
  type GarageInsurance,
} from './garage';

const ID = '0b6f2a8e-4c1d-4a2b-9f3e-1a2b3c4d5e6f';

function insurance(patch: Partial<GarageInsurance>): GarageInsurance {
  return {
    expiresOn: '2027-01-15',
    insurer: null,
    status: 'DECLARED',
    current: false,
    daysLeft: 60,
    policyNumber: null,
    startsOn: null,
    verifiedAt: null,
    reminderOn: '2026-12-16',
    reminderSentAt: null,
    ...patch,
  };
}

const CAR: GarageCar = {
  id: ID,
  plate: 'BKL482',
  makeCode: 'TOYOTA',
  modelCode: 'TOYOTA.COROLLA',
  brand: 'Toyota',
  model: 'Corolla',
  modelYear: 2019,
  nickname: null,
  mileage: 68000,
  insurance: null,
  reports: [],
  createdAt: '2026-12-01T00:00:00Z',
};

describe('Mi Garaje', () => {
  it('normaliza la placa con la regla de la orden de verificacion', () => {
    expect(normalizeGaragePlate(' bkl 482 ')).toBe('BKL482');
    expect(normalizeGaragePlate('cl-123456')).toBe('CL-123456');
    expect(isGaragePlate('BKL482')).toBe(true);
    expect(isGaragePlate('AB')).toBe(false);
    expect(isGaragePlate('ABCDEF')).toBe(false);
  });

  it('nunca muestra como vigente un seguro solo declarado', () => {
    expect(garageInsuranceState(null)).toBe('NONE');
    expect(garageInsuranceState(insurance({ daysLeft: 60 }))).toBe('DECLARED');
    expect(garageInsuranceState(insurance({ daysLeft: 25 }))).toBe('DUE_SOON');
    // Aunque el dato diga «current», sin VERIFIED no es vigente.
    expect(garageInsuranceState(insurance({ daysLeft: 200, current: true }))).toBe('DECLARED');
    expect(garageInsuranceState(insurance({ status: 'VERIFIED', current: true, daysLeft: 10 }))).toBe('VERIFIED');
    expect(garageInsuranceState(insurance({ status: 'VERIFIED', current: false, daysLeft: -1 }))).toBe('EXPIRED');
  });

  it('arma los enlaces de las acciones rapidas con la placa prellenada', () => {
    expect(garageVerifyHref('bkl 482')).toBe('/verificar?placa=BKL482');
    expect(garageSellHref('CL-123')).toBe('/sell?placa=CL-123');
    expect(garageCoverageVehicle(CAR)).toEqual({ plate: 'BKL482', brand: 'Toyota', model: 'Corolla', year: 2019 });
    expect(garageCarTitle(CAR)).toBe('Toyota Corolla 2019');
    expect(garageCarTitle({ ...CAR, nickname: 'Carro de la casa' })).toBe('Carro de la casa');
    expect(garageCarTitle({ ...CAR, brand: null, model: null, modelYear: null })).toBe('BKL482');
  });

  it('solo acepta rutas internas de informes', () => {
    expect(safeGarageReportLink('/mis-verificaciones/' + ID + '/informe')).toBe('/mis-verificaciones/' + ID + '/informe');
    expect(safeGarageReportLink('/inspections/' + ID + '/report')).toBe('/inspections/' + ID + '/report');
    expect(safeGarageReportLink('//evil.example/x')).toBeNull();
    expect(safeGarageReportLink('https://evil.example')).toBeNull();
    expect(safeGarageReportLink('/listings/1')).toBeNull();
  });

  it('sabe que verificaciones ya estan guardadas', () => {
    const garage: Garage = {
      cars: [
        {
          ...CAR,
          reports: [
            { id: 'r1', kind: 'VERIFICATION', sourceId: 'o1', code: 'VER-ABCDE', level: null, reportDate: '2026-12-01T00:00:00Z', savedBy: 'USER', link: '' },
            { id: 'r2', kind: 'INSPECTION', sourceId: 'i1', code: null, level: 'AI_INSPECTED', reportDate: '2026-11-01T00:00:00Z', savedBy: 'AUTO', link: '' },
          ],
        },
      ],
      consent: { granted: false, textVersion: null, acceptedAt: null, withdrawnAt: null, currentVersion: '2026-12' },
      maxCars: 10,
      reminderDaysBefore: 30,
    };
    expect([...savedVerificationIds(garage)]).toEqual(['o1']);
    expect(savedVerificationIds(undefined).size).toBe(0);
  });

  it('suma dias a una fecha local', () => {
    expect(isoDatePlusDays(25, new Date(2026, 11, 21))).toBe('2027-01-15');
    expect(isoDatePlusDays(-365, new Date(2026, 11, 21))).toBe('2025-12-21');
  });
});
