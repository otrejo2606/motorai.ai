import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useApiClient } from './context';
import type { IsoDate, IsoDateTime } from './types';
import type { MarketPoints } from './vehicleReport';

// add-bluebook: «Guía de precios» de Motoria. Referencia basada en anuncios publicados en Motoria, NO un avalúo.
// Solo agregados: ninguna respuesta trae ids de anuncios, placas, vendedores ni el valor fiscal. Por debajo del mínimo
// de muestra el backend no da cifras (status INSUFFICIENT_DATA) y dice lo que sí se sabe.

export const BLUEBOOK_PATH = '/guia-de-precios';

export type BluebookStatus = 'OK' | 'REFERENCE_ONLY' | 'INSUFFICIENT_DATA';
export type BluebookSampleLevel = 'LOW' | 'MEDIUM' | 'HIGH';
export type BluebookSource = 'MOTORIA_LISTINGS' | 'REFERENCE_PRICES';

export interface BluebookFigures {
  average: number;
  median: number;
  /** Percentil 10. */
  low: number;
  /** Percentil 90. */
  high: number;
  /** Anuncios con los que se calcularon las cifras. */
  listings: number;
  /** Anuncios dejados fuera porque su precio era claramente un error de digitación. */
  excluded: number;
  /** Anuncios en dólares convertidos a colones con exchangeRate. */
  converted: number;
  exchangeRate: number | null;
}

/** Kilometraje típico: mediana y el rango de la mitad central de los anuncios (percentiles 25 a 75). */
export interface BluebookMileage {
  median: number | null;
  low: number | null;
  high: number | null;
}

export interface BluebookTrendPoint {
  date: IsoDate;
  median: number;
  listings: number;
}

export interface BluebookTrend {
  /** Mediana por día de instantánea, de la más vieja a hoy. */
  series: BluebookTrendPoint[];
  /** Variación porcentual frente a hace 30 días; null si no hay instantánea de entonces. */
  change30: number | null;
  change90: number | null;
  since: IsoDate;
  /** Algún punto viene de las filas ficticias de la semilla del demo. */
  demo: boolean;
}

export interface BluebookSales {
  periodDays: number;
  sold: number;
  /** Mediana del último precio que tenían los anuncios vendidos. */
  closingPriceMedian: number | null;
  daysListedMedian: number | null;
  asOf: IsoDate;
}

/**
 * Referencias de mercado vigentes para el modelo y año, en UN agregado. Público: nunca trae el nombre de la fuente de
 * la que se importaron (eso solo se ve en el backoffice). No son anuncios publicados en Motoria.
 */
export interface BluebookReferenceSummary {
  /** Fecha más reciente de las referencias usadas; null si ninguna la declara. */
  asOf: IsoDate | null;
  prices: number;
  average: number;
  low: number;
  high: number;
}

export interface BluebookYearCount {
  year: number;
  listings: number;
  enough: boolean;
}

export interface BluebookGuide {
  status: BluebookStatus;
  /** Código de marca (TOYOTA). */
  make: string;
  /** Código de modelo (TOYOTA.HILUX). */
  model: string;
  /** Marca y modelo como los escriben los vendedores; null si Motoria no tiene anuncios. */
  brand: string | null;
  modelName: string | null;
  /** null = todos los años del modelo. */
  year: number | null;
  category: string | null;
  currency: string;
  asOf: IsoDate;
  listings: number;
  minSample: number;
  sampleLevel: BluebookSampleLevel | null;
  source: BluebookSource | null;
  figures: BluebookFigures | null;
  mileage: BluebookMileage | null;
  trend: BluebookTrend | null;
  sales: BluebookSales | null;
  reference: BluebookReferenceSummary | null;
  years: BluebookYearCount[];
  /** Puntos anónimos para las gráficas de dispersión (misma forma que la «Comparación de precios» del informe). */
  points: MarketPoints;
}

export interface BluebookModelEntry {
  make: string;
  model: string;
  brand: string;
  modelName: string;
  category: string;
  sampleLevel: BluebookSampleLevel;
  years: number[];
}

// ---------- Backoffice ----------

export interface BluebookCoverageYear {
  year: number;
  listings: number;
  priced: number;
  enough: boolean;
}

export interface BluebookCoverageModel {
  make: string;
  model: string;
  brand: string;
  modelName: string;
  category: string;
  listings: number;
  priced: number;
  enough: boolean;
  sold: number;
  demo: boolean;
  years: BluebookCoverageYear[];
}

export interface BluebookRunInfo {
  snapshotDate: IsoDate;
  trigger: 'SCHEDULE' | 'CATCH_UP' | 'MANUAL';
  groups: number;
  listings: number;
  sold: number;
  priceChanges: number;
  finishedAt: IsoDateTime | null;
}

export interface BluebookCoverage {
  snapshotDate: IsoDate | null;
  lastRun: BluebookRunInfo | null;
  minSample: number;
  models: number;
  modelsWithSample: number;
  yearGroups: number;
  yearGroupsWithSample: number;
  truncated: boolean;
  rows: BluebookCoverageModel[];
}

export interface BluebookSnapshotOutcome {
  taken: boolean;
  day: IsoDate;
  groups: number;
  listings: number;
  sold: number;
  priceChanges: number;
}

export type BluebookCoverageSample = 'ENOUGH' | 'INSUFFICIENT' | '';

// ---------- Rutas del portal ----------

const SEGMENT = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;

/** Parte propia del modelo de un código MARCA.MODELO (TOYOTA.HILUX → HILUX). */
export function bluebookModelPart(modelCode: string): string {
  const dot = modelCode.indexOf('.');
  return dot < 0 ? modelCode : modelCode.slice(dot + 1);
}

/**
 * Ruta de la guía de un modelo (y año): /guia-de-precios/toyota/hilux/2018. null si los códigos no forman una ruta
 * (un modelo fuera del catálogo cuyo texto no deja un slug).
 */
export function bluebookPath(makeCode: string | null | undefined, modelCode: string | null | undefined, year?: number | null): string | null {
  const make = (makeCode ?? '').toLowerCase();
  const model = bluebookModelPart(modelCode ?? '').toLowerCase();
  if (!SEGMENT.test(make) || !SEGMENT.test(model)) return null;
  return BLUEBOOK_PATH + '/' + make + '/' + model + (year ? '/' + year : '');
}

/** Marca, modelo y año de los segmentos de la ruta; null si alguno no es válido. */
export function parseBluebookPath(
  make: string | undefined,
  model: string | undefined,
  year: string | undefined,
): { makeCode: string; modelCode: string; year: number | null } | null {
  const cleanMake = (make ?? '').toLowerCase();
  const cleanModel = (model ?? '').toLowerCase();
  if (!SEGMENT.test(cleanMake) || !SEGMENT.test(cleanModel)) return null;
  if (year !== undefined && !/^(19|20)\d{2}$/.test(year)) return null;
  const makeCode = cleanMake.toUpperCase();
  return { makeCode, modelCode: makeCode + '.' + cleanModel.toUpperCase(), year: year === undefined ? null : Number(year) };
}

// ---------- Consultas ----------

export const bluebookKeys = {
  guide: (make: string, model: string, year: number | null) => ['bluebook', 'guide', make, model, year] as const,
  models: (limit: number) => ['bluebook', 'models', limit] as const,
  coverage: (text: string, sample: string) => ['bluebook', 'coverage', text, sample] as const,
};

const STALE_TIME = 5 * 60 * 1000;

/** Cifras de un modelo (year null: todos sus años) o de uno de sus años. */
export function useBluebookGuide(makeCode: string | null | undefined, modelCode: string | null | undefined, year: number | null) {
  const client = useApiClient();
  return useQuery({
    queryKey: bluebookKeys.guide(makeCode ?? '', modelCode ?? '', year),
    queryFn: () => {
      const params = new URLSearchParams({ make: makeCode ?? '', model: modelCode ?? '' });
      if (year !== null) params.set('year', String(year));
      return client.get<BluebookGuide>('/bluebook?' + params.toString());
    },
    enabled: Boolean(makeCode && modelCode),
    retry: false,
    staleTime: STALE_TIME,
  });
}

/** Modelos con muestra suficiente en la última instantánea diaria, del que tiene más anuncios al que menos. */
export function useBluebookModels(limit = 24) {
  const client = useApiClient();
  return useQuery({
    queryKey: bluebookKeys.models(limit),
    queryFn: () => client.get<BluebookModelEntry[]>('/bluebook/models?limit=' + limit),
    retry: false,
    staleTime: STALE_TIME,
  });
}

/** Backoffice: qué modelos y años alcanzan la muestra mínima en la última instantánea. */
export function useBluebookCoverage(text: string, sample: BluebookCoverageSample) {
  const client = useApiClient();
  return useQuery({
    queryKey: bluebookKeys.coverage(text, sample),
    queryFn: () => {
      const params = new URLSearchParams();
      if (text.trim()) params.set('q', text.trim());
      if (sample) params.set('sample', sample);
      const query = params.toString();
      return client.get<BluebookCoverage>('/backoffice/bluebook/coverage' + (query ? '?' + query : ''));
    },
  });
}

/** ADMIN: vuelve a tomar la instantánea de hoy (reemplaza sus filas). */
export function useRunBluebookSnapshot() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: () => client.post<BluebookSnapshotOutcome>('/backoffice/bluebook/snapshots'),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['bluebook'] }),
  });
}
