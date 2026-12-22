import { useQuery } from '@tanstack/react-query';
import { csvCell } from './csv';
import { useApiClient } from './context';

// Desviación entre el valor de mercado y el valor fiscal (add-valor-fiscal-estadisticas). Solo backoffice: agregados
// con un mínimo de muestras por grupo; nunca un vehículo, una placa ni un valor fiscal individual.

export const FISCAL_MARKET_SOURCES = ['LISTING', 'CLOSING', 'REFERENCE'] as const;
export type FiscalMarketSource = (typeof FISCAL_MARKET_SOURCES)[number];

export const FISCAL_GROUP_BYS = ['BRAND', 'BRAND_MODEL', 'BRAND_MODEL_YEAR', 'YEAR', 'YEAR_RANGE', 'BODY_TYPE'] as const;
export type FiscalGroupBy = (typeof FISCAL_GROUP_BYS)[number];

/** Cifras del cociente mercado / fiscal. Debajo del mínimo de muestras solo vienen los conteos. */
export interface FiscalSummary {
  samples: number;
  excluded: number;
  enoughSamples: boolean;
  medianRatio: number | null;
  meanRatio: number | null;
  medianDeviationPct: number | null;
  p25Ratio: number | null;
  p75Ratio: number | null;
  stdDevRatio: number | null;
}

export interface FiscalGroup {
  brand: string | null;
  model: string | null;
  modelYear: number | null;
  yearFrom: number | null;
  yearTo: number | null;
  bodyType: string | null;
  stats: FiscalSummary;
}

export interface FiscalBucket {
  code: string;
  fromPct: number | null;
  toPct: number | null;
  count: number;
}

export interface FiscalStatsReport {
  countryCode: string;
  source: FiscalMarketSource;
  groupBy: FiscalGroupBy;
  minSamples: number;
  colonesPerDollar: number;
  minRatio: number;
  maxRatio: number;
  vehiclesWithFiscalValue: number;
  pairs: number;
  excluded: number;
  overall: FiscalSummary;
  groups: FiscalGroup[];
  histogram: FiscalBucket[];
}

export interface FiscalStatsFilter {
  source: FiscalMarketSource;
  groupBy: FiscalGroupBy;
  brand?: string;
  model?: string;
  yearFrom?: number;
  yearTo?: number;
  bodyType?: string;
}

export const fiscalStatsKeys = {
  report: (filter: FiscalStatsFilter) => ['fiscal-stats', filter] as const,
};

export function useFiscalStats(filter: FiscalStatsFilter, enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: fiscalStatsKeys.report(filter),
    queryFn: () =>
      client.get<FiscalStatsReport>('/backoffice/fiscal-values/statistics', {
        source: filter.source,
        groupBy: filter.groupBy,
        brand: filter.brand?.trim() || undefined,
        model: filter.model?.trim() || undefined,
        yearFrom: filter.yearFrom,
        yearTo: filter.yearTo,
        bodyType: filter.bodyType || undefined,
      }),
    enabled,
    placeholderData: (previous) => previous,
  });
}

/** Etiqueta del grupo según cómo se agrupó (marca y modelo vienen normalizados en mayúsculas). */
export function fiscalGroupLabel(group: FiscalGroup, bodyTypeLabel: (code: string) => string = (code) => code): string {
  if (group.yearFrom != null && group.yearTo != null) return group.yearFrom + '–' + group.yearTo;
  if (group.bodyType) return bodyTypeLabel(group.bodyType);
  return [group.brand, group.model, group.modelYear].filter((part) => part != null && part !== '').join(' ');
}

/**
 * CSV de la tabla (separador «;» y coma decimal, como lo abre una hoja de cálculo en español). Celdas de texto
 * neutralizadas con csvCell; los grupos con pocas muestras van sin cifras.
 */
export function fiscalStatsCsv(
  report: FiscalStatsReport,
  headers: string[],
  label: (group: FiscalGroup) => string,
  yesNo: [string, string] = ['SI', 'NO'],
): string {
  const number = (value: number | null) => (value == null ? '' : String(value).replace('.', ','));
  const lines = [headers.map((header) => csvCell(header, ';')).join(';')];
  for (const group of report.groups) {
    const s = group.stats;
    lines.push(
      [
        csvCell(label(group), ';'),
        String(s.samples),
        String(s.excluded),
        csvCell(s.enoughSamples ? yesNo[0] : yesNo[1], ';'),
        number(s.medianRatio),
        number(s.meanRatio),
        number(s.medianDeviationPct),
        number(s.p25Ratio),
        number(s.p75Ratio),
        number(s.stdDevRatio),
      ].join(';'),
    );
  }
  return '\ufeff' + lines.join('\r\n') + '\r\n';
}
