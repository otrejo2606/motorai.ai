import { describe, expect, it } from 'vitest';
import { base64OfDataUrl, normalizeDtcCode, obdCodeTone, obdImportLines, DTC_CODE_PATTERN } from './obd';
import { inspectionReportModules, sealCodeModule } from './reviewModules';
import { trustSealCodeKey } from './trustSeal';
import type { InspectionReport } from './types';

function report(obdCodes: InspectionReport['obdCodes']): InspectionReport {
  return {
    mode: 'PARTNER',
    partner: { name: 'Taller Ficticio del Valle', kind: 'WORKSHOP', province: 'SAN_JOSE' },
    decidedAt: '2026-12-10T12:00:00Z',
    analyzedAt: '2026-12-10T10:00:00Z',
    findings: [],
    checklist: [{ code: 'BRAKES', labelKey: null, category: null, result: 'PASS', notes: null }],
    obdCodes,
  } as unknown as InspectionReport;
}

describe('lectura OBD (add-lectura-obd)', () => {
  it('tono de cada codigo: critico rojo, activo ambar, pendiente o informativo sin color', () => {
    expect(obdCodeTone({ critical: true, status: 'ACTIVE', severity: 'CRITICAL' })).toBe('critical');
    expect(obdCodeTone({ critical: false, status: 'ACTIVE', severity: 'HIGH' })).toBe('observation');
    expect(obdCodeTone({ critical: false, status: 'UNKNOWN', severity: 'MEDIUM' })).toBe('observation');
    expect(obdCodeTone({ critical: false, status: 'PENDING', severity: 'LOW' })).toBe('info');
    expect(obdCodeTone({ critical: false, status: 'ACTIVE', severity: 'INFO' })).toBe('info');
    // Informes anteriores sin estado ni gravedad: observacion, como antes.
    expect(obdCodeTone({})).toBe('observation');
  });

  it('modulo mecanico: rojo con un codigo critico; los pendientes no cuentan', () => {
    const critical = inspectionReportModules(
      report([
        { code: 'P0217', description: 'Sobrecalentamiento', status: 'ACTIVE', severity: 'CRITICAL', critical: true },
        { code: 'P0420', description: null, status: 'PENDING', severity: 'LOW', critical: false },
      ]),
    ).find((module) => module.key === 'mechanical');
    expect(critical?.tone).toBe('critical');
    expect(critical?.items.map((item) => item.obdCode)).toEqual(['P0217']);

    const pendingOnly = inspectionReportModules(
      report([{ code: 'P0420', description: null, status: 'PENDING', severity: 'LOW', critical: false }]),
    ).find((module) => module.key === 'mechanical');
    expect(pendingOnly?.tone).toBe('complete');

    const high = inspectionReportModules(
      report([{ code: 'P0301', description: null, scannerDescription: 'Misfire', status: 'ACTIVE', severity: 'HIGH', critical: false }]),
    ).find((module) => module.key === 'mechanical');
    expect(high?.tone).toBe('observation');
    expect(high?.items[0].text).toBe('Misfire');
  });

  it('codigos OBD del sello van al modulo mecanico con su texto', () => {
    expect(sealCodeModule('OBD_P0301')).toBe('mechanical');
    expect(sealCodeModule('MECHANICAL_OBD_P0217')).toBe('mechanical');
    expect(trustSealCodeKey('OBD_P0301')).toBe('trustSeal.code.OBD_CODE');
    expect(trustSealCodeKey('MECHANICAL_OBD_P0217')).toBe('trustSeal.code.OBD_CODE');
  });

  it('lineas a confirmar sin repetir y con el estado corregido', () => {
    expect(
      obdImportLines([
        { code: 'P0301', status: 'ACTIVE', faultByte: '00', scannerDescription: 'Misfire', origin: 'RULES' },
        { code: 'P0301', status: 'PENDING', faultByte: null, scannerDescription: null, origin: 'AI' },
        { code: 'U0100', status: 'UNKNOWN', faultByte: null, scannerDescription: null, origin: 'AI' },
      ]),
    ).toEqual([
      { code: 'P0301', status: 'ACTIVE', faultByte: '00', scannerDescription: 'Misfire', origin: 'RULES' },
      { code: 'U0100', status: 'UNKNOWN', faultByte: undefined, scannerDescription: undefined, origin: 'AI' },
    ]);
  });

  it('formato de codigos y base64', () => {
    expect(normalizeDtcCode(' p0-301 ')).toBe('P0301');
    expect(DTC_CODE_PATTERN.test('P0301')).toBe(true);
    expect(DTC_CODE_PATTERN.test('12')).toBe(true);
    expect(DTC_CODE_PATTERN.test('P4301')).toBe(false);
    expect(base64OfDataUrl('data:application/pdf;base64,JVBERi0=')).toBe('JVBERi0=');
  });
});
