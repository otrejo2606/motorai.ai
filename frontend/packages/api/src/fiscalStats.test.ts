import { describe, expect, it } from 'vitest';
import { fiscalGroupLabel, fiscalStatsCsv, type FiscalStatsReport } from './fiscalStats';

const enough = { samples: 6, excluded: 1, enoughSamples: true, medianRatio: 1.2, meanRatio: 1.25, medianDeviationPct: 20, p25Ratio: 1.05, p75Ratio: 1.4, stdDevRatio: 0.2 };
const few = { samples: 2, excluded: 0, enoughSamples: false, medianRatio: null, meanRatio: null, medianDeviationPct: null, p25Ratio: null, p75Ratio: null, stdDevRatio: null };

const report: FiscalStatsReport = {
  countryCode: 'CR',
  source: 'LISTING',
  groupBy: 'BRAND_MODEL',
  minSamples: 5,
  colonesPerDollar: 505,
  minRatio: 0.1,
  maxRatio: 10,
  vehiclesWithFiscalValue: 9,
  pairs: 8,
  excluded: 1,
  overall: enough,
  groups: [
    { brand: 'TOYOTA', model: 'COROLLA', modelYear: null, yearFrom: null, yearTo: null, bodyType: null, stats: enough },
    { brand: '=HYPERLINK("x")', model: null, modelYear: null, yearFrom: null, yearTo: null, bodyType: null, stats: few },
  ],
  histogram: [],
};

describe('estadísticas de valor fiscal', () => {
  it('arma la etiqueta del grupo según la agrupación', () => {
    expect(fiscalGroupLabel(report.groups[0])).toBe('TOYOTA COROLLA');
    expect(fiscalGroupLabel({ ...report.groups[0], brand: null, model: null, yearFrom: 2010, yearTo: 2014 })).toBe('2010–2014');
    expect(fiscalGroupLabel({ ...report.groups[0], brand: null, model: null, bodyType: 'SUV' }, () => 'SUV (todoterreno)')).toBe('SUV (todoterreno)');
  });

  it('exporta CSV con coma decimal, sin cifras en los grupos con pocas muestras y sin fórmulas', () => {
    const csv = fiscalStatsCsv(report, ['Grupo', 'Muestras', 'Excluidos', 'Suficientes', 'Mediana', 'Promedio', 'Desv.', 'P25', 'P75', 'DE'], (group) => fiscalGroupLabel(group), ['Sí', 'No']);
    const lines = csv.replace('\ufeff', '').trim().split('\r\n');
    expect(lines).toHaveLength(3);
    expect(lines[1]).toBe('TOYOTA COROLLA;6;1;Sí;1,2;1,25;20;1,05;1,4;0,2');
    expect(lines[2]).toBe('"\'=HYPERLINK(""x"")";2;0;No;;;;;;');
  });
});
