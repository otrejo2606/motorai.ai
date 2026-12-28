import { useQuery } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import type { IsoDateTime, Uuid } from './types';

// add-informe-vehiculo: «Informe Motoria» del vehículo, «kilometraje saludable» y «Comparación de precios».
// Cada sección dice su FUENTE, la FECHA de la consulta y su estado. Regla de producto: el informe nunca afirma que un
// vehículo no tuvo accidentes; cuando no hay fuente se dice «Sin datos disponibles de esta fuente».

export const SECTION_STATUSES = ['DISPONIBLE', 'SIN_DATOS', 'NO_CONSULTADO'] as const;
export type SectionStatus = (typeof SECTION_STATUSES)[number];

export type VehicleReportContext = 'LISTING' | 'VERIFICATION' | 'GARAGE' | 'BACKOFFICE';
export type VehicleReportAudience = 'PUBLIC' | 'OWNER' | 'STAFF';

export interface ReportMeta {
  status: SectionStatus;
  /** Código de la fuente: REGISTRO_NACIONAL_CREDID, REGISTRO_NACIONAL_PDF, NHTSA, DEMO, MOTORIA, COSEVI... */
  source: string | null;
  checkedAt: IsoDateTime | null;
  /** Código del motivo cuando no hay datos o no se consultó. */
  reason: string | null;
}

export interface ReportDatum {
  status: SectionStatus;
  value: string | null;
  source: string | null;
  observedAt: IsoDateTime | null;
  /** Hay un dato, pero su texto no se muestra a este lector (puede traer datos personales). */
  restricted: boolean;
  collisionMention: boolean;
}

export interface ReportVehicleHeader {
  brand: string | null;
  model: string | null;
  modelYear: number | null;
  category: string | null;
  /** Solo para el dueño del informe o el backoffice; un visitante recibe null. */
  plate: string | null;
  plateLastDigit: number | null;
  vinMasked: string | null;
  /** Solo backoffice. */
  vin: string | null;
}

export interface ReportEncumbrance {
  type: string;
  description: string | null;
  blocksTransfer: boolean;
  collisionMention: boolean;
}

export interface ReportRegistrySection {
  meta: ReportMeta;
  registryStatus: string | null;
  transferBlocked: boolean | null;
  attributes: { key: string; value: string }[];
  encumbrances: ReportEncumbrance[];
  transferCount: ReportDatum;
  registrationDate: ReportDatum;
  collisionAnnotation: ReportDatum;
  annotations: ReportDatum;
}

export interface ReportDecodedVin {
  make: string | null;
  model: string | null;
  modelYear: number | null;
  manufacturer: string | null;
  vehicleType: string | null;
  bodyClass: string | null;
  trim: string | null;
  series: string | null;
  plantCountry: string | null;
  plantCity: string | null;
  fuelType: string | null;
  displacementLiters: string | null;
  engineCylinders: string | null;
  engineModel: string | null;
  transmission: string | null;
  driveType: string | null;
  doors: string | null;
  notes: string | null;
}

export interface ReportVinSection {
  meta: ReportMeta;
  validity: 'VALID' | 'NOT_STANDARD' | 'CHECK_DIGIT_MISMATCH' | null;
  decoded: ReportDecodedVin | null;
}

export interface ReportRecall {
  campaignNumber: string;
  reportDate: string | null;
  component: string | null;
  summary: string | null;
  consequence: string | null;
  remedy: string | null;
  manufacturer: string | null;
  parkIt: boolean;
  parkOutside: boolean;
}

export interface ReportRecallsSection {
  meta: ReportMeta;
  make: string | null;
  model: string | null;
  modelYear: number | null;
  items: ReportRecall[];
}

export interface ReportUsHistorySection {
  meta: ReportMeta;
  brands: string[];
  summary: string | null;
}

export interface ReportTechnicalReview {
  inspectionDate: string | null;
  validUntil: string | null;
  outcome: string | null;
  current: boolean;
  odometerKm: number | null;
  confirmedAt: IsoDateTime | null;
}

export interface ReportRoadSection {
  fines: ReportMeta;
  declarations: ReportMeta;
  marchamoPaid: boolean | null;
  rtvCurrent: boolean | null;
  declaredAt: IsoDateTime | null;
  technicalReview: ReportTechnicalReview | null;
}

export interface ReportListingEntry {
  code: string | null;
  current: boolean;
  status: string;
  publishedAt: IsoDateTime | null;
  soldAt: IsoDateTime | null;
  price: number | null;
  currency: string | null;
  previousPrice: number | null;
  priceDroppedAt: IsoDateTime | null;
  mileage: number | null;
}

export interface ReportInspectionEntry {
  date: IsoDateTime | null;
  mode: string | null;
  level: string | null;
  fails: number;
  attentions: number;
  damages: number;
  categories: string[];
}

export type MileageSource = 'LISTING_DECLARED' | 'INSPECTION_MEASURED' | 'TECHNICAL_REVIEW';

export interface ReportMileagePoint {
  at: IsoDateTime;
  km: number;
  source: MileageSource;
}

export interface ReportMileageInconsistency {
  earlier: ReportMileagePoint;
  later: ReportMileagePoint;
  dropKm: number;
}

export interface ReportHistorySection {
  meta: ReportMeta;
  listings: ReportListingEntry[];
  inspections: ReportInspectionEntry[];
  mileage: ReportMileagePoint[];
  mileageInconsistencies: ReportMileageInconsistency[];
  seal: { status: string; validUntil: IsoDateTime | null; suspensionReasons: string[] } | null;
}

export const HEALTHY_MILEAGE_CLASSES = ['SUSPICIOUSLY_LOW', 'LOW', 'EXPECTED', 'HIGH'] as const;
export type HealthyMileageClass = (typeof HEALTHY_MILEAGE_CLASSES)[number];

/** Con qué se comparó, del grupo más específico al más general. */
export type HealthyMileageBasis = 'MODEL_YEAR' | 'BODY_AGE' | 'SEGMENT' | 'CONFIGURED_AVERAGE';

export interface HealthyMileageBandPoint {
  ageYears: number;
  low: number;
  median: number;
  high: number;
}

export interface HealthyMileage {
  meta: ReportMeta;
  classification: HealthyMileageClass | null;
  km: number | null;
  kmSource: MileageSource | null;
  modelYear: number | null;
  ageYears: number | null;
  kmPerYear: number | null;
  /** Rango esperado (p10 a p90) y kilometraje típico (mediana) para la edad del vehículo. */
  low: number | null;
  median: number | null;
  high: number | null;
  basis: HealthyMileageBasis;
  /** Vehículos con los que se comparó (con CONFIGURED_AVERAGE, los que había, que no alcanzaron). */
  sampleSize: number;
  minSample: number;
  segment: 'CAR' | 'MOTORCYCLE' | 'COMMERCIAL';
  comparedBrand: string | null;
  comparedModel: string | null;
  comparedModelYear: number | null;
  comparedBodyType: string | null;
  comparedAgeYears: number | null;
  band: HealthyMileageBandPoint[];
  /**
   * Por qué el kilometraje queda «por verificar» en lugar de clasificado: el declarado es menor que el de la tarjeta
   * de revisión técnica confirmada, la propia tarjeta trae un odómetro actual menor que el anterior, o el historial en
   * Motoria tiene una baja. Es un dato a verificar, nunca una afirmación sobre el vehículo.
   */
  verify?: MileageVerifyReason | null;
  /** Kilometraje declarado frente a la tarjeta de revisión técnica (DEKRA) que entregó el vendedor. */
  review?: ReviewMileage | null;
}

export type MileageVerifyReason = 'REVIEW_DECLARED_BELOW' | 'REVIEW_ODOMETER_ORDER' | 'HISTORY_INCONSISTENCY';

export type ReviewMileageStatus = 'NO_CARD' | 'NO_DECLARED' | 'CONSISTENT' | 'DECLARED_BELOW_REVIEW' | 'UNUSUAL_INCREASE';

/**
 * La única fuente es el documento que sube el vendedor: Motoria no consulta a DEKRA ni a COSEVI. Con `confirmed` en
 * false la tarjeta solo fue leída (por reglas, por IA o digitada) y falta que un analista la confirme: solo la ven el
 * vendedor y el backoffice, y no cuenta para el chip ni para la gráfica.
 */
export interface ReviewMileage {
  meta: ReportMeta;
  status: ReviewMileageStatus;
  confirmed: boolean;
  readingSource: 'RULES' | 'AI' | 'MANUAL' | null;
  inspectionDate: string | null;
  /** Odómetro actual de la tarjeta, en kilómetros. */
  reviewKm: number | null;
  /** Odómetro anterior impreso en la misma tarjeta (la tarjeta no trae su fecha). */
  previousKm: number | null;
  previousHigher: boolean;
  declaredKm: number | null;
  /** Declarado menos tarjeta. */
  differenceKm: number | null;
  allowedIncreaseKm: number | null;
  toleranceKm: number;
  /** SUPUESTO configurable: kilómetros que un vehículo recorre como máximo en un año. */
  maxKmPerYear: number;
}

export interface ReportFairPrice {
  status: string;
  currency: string | null;
  price: number | null;
  low: number | null;
  center: number | null;
  high: number | null;
  position: 'BELOW' | 'WITHIN' | 'ABOVE' | null;
  confidenceLevel: 'HIGH' | 'MEDIUM' | 'LOW' | null;
  comparables: number;
  computedAt: IsoDateTime | null;
}

export interface ReportRunningCost {
  kmPerLiter: number | null;
  maintenancePerYear: number | null;
  currency: string | null;
  sourceName: string | null;
  sourceDate: string | null;
  /** ADMIN o EPA (referencia de la EPA de EE. UU.); opcional: backends anteriores no lo envían. */
  consumptionSource?: 'ADMIN' | 'EPA' | null;
  /** La cifra de la EPA es de una versión aproximada. */
  approximate?: boolean;
}

export interface ReportCostSection {
  meta: ReportMeta;
  fairPrice: ReportFairPrice | null;
  runningCost: ReportRunningCost | null;
  /** Costos que Motoria no muestra porque no tiene fuente: MARCHAMO_AMOUNT, FUEL_PRICE, INSURANCE, RTV_FEE. */
  withoutSource: string[];
}

export interface VehicleReport {
  context: VehicleReportContext;
  audience: VehicleReportAudience;
  generatedAt: IsoDateTime;
  vehicle: ReportVehicleHeader;
  /** Anuncio publicado del vehículo, si lo hay (para enlazar y para la comparación de precios). */
  listingId: Uuid | null;
  listingCode: string | null;
  registry: ReportRegistrySection;
  vin: ReportVinSection;
  recalls: ReportRecallsSection;
  usHistory: ReportUsHistorySection;
  road: ReportRoadSection;
  history: ReportHistorySection;
  healthyMileage: HealthyMileage;
  cost: ReportCostSection;
}

/** Punto anónimo de la comparación de precios: nada identifica el anuncio, el vehículo ni al vendedor. */
export interface MarketPoint {
  /** En colones (convertido con el tipo de cambio vigente si el anuncio está en dólares). */
  price: number;
  modelYear: number | null;
  mileage: number | null;
  converted: boolean;
}

export interface MarketPoints {
  status: 'OK' | 'INSUFFICIENT_DATA';
  currency: string;
  brand: string | null;
  model: string | null;
  yearFrom: number | null;
  yearTo: number | null;
  count: number;
  minSample: number;
  converted: number;
  exchangeRate: number | null;
  subject: MarketPoint | null;
  points: MarketPoint[];
}

export type VehicleReportDoor = 'listing' | 'verification' | 'garage';

const DOOR_PATH: Record<VehicleReportDoor, string> = {
  listing: '/vehicle-reports/listings/',
  verification: '/vehicle-reports/verification-orders/',
  garage: '/vehicle-reports/garage-cars/',
};

export const vehicleReportKeys = {
  report: (door: VehicleReportDoor, id: string) => ['vehicle-report', door, id] as const,
  healthyMileage: (listingId: string) => ['vehicle-report', 'healthy-mileage', listingId] as const,
  marketPoints: (listingId: string) => ['pricing', 'market-points', listingId] as const,
  backoffice: (vehicleId: string) => ['vehicle-report', 'backoffice', vehicleId] as const,
};

/** Informe por la puerta por la que se llega: el anuncio (público si está publicado), una orden propia o Mi Garaje. */
export function useVehicleReport(door: VehicleReportDoor, id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: vehicleReportKeys.report(door, id ?? ''),
    queryFn: () => client.get<VehicleReport>(DOOR_PATH[door] + seg(id ?? '')),
    enabled: Boolean(id),
    retry: false,
  });
}

/** Resumen del kilometraje saludable de un anuncio publicado (chip de la página del anuncio). */
export function useHealthyMileage(listingId: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: vehicleReportKeys.healthyMileage(listingId ?? ''),
    queryFn: () => client.get<HealthyMileage>('/vehicle-reports/listings/' + seg(listingId ?? '') + '/healthy-mileage'),
    enabled: Boolean(listingId),
    retry: false,
    staleTime: 5 * 60 * 1000,
  });
}

/** Puntos anónimos de los anuncios publicados de la misma marca y modelo (gráficas «Por año» y «Por kilometraje»). */
export function useMarketPoints(listingId: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: vehicleReportKeys.marketPoints(listingId ?? ''),
    queryFn: () => client.get<MarketPoints>('/pricing/listings/' + seg(listingId ?? '') + '/market-points'),
    enabled: Boolean(listingId),
    retry: false,
    staleTime: 5 * 60 * 1000,
  });
}

/** Backoffice: informe completo de un vehículo. */
export function useBackofficeVehicleReport(vehicleId: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: vehicleReportKeys.backoffice(vehicleId ?? ''),
    queryFn: () => client.get<VehicleReport>('/backoffice/vehicle-reports/vehicles/' + seg(vehicleId ?? '')),
    enabled: Boolean(vehicleId),
    retry: false,
  });
}
