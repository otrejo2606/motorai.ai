import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import { DEFAULT_PAGE_SIZE } from './hooks';
import type { CertificationLevel, Page, TrustLevel, Uuid } from './types';

// Comparables, precio justo y asistente (add-comparador-precio, design D10).

// REFERENCE_BASED: pocos anuncios propios pero suficientes precios de referencia parecidos del mismo modelo y año
// (confianza Media como maximo, nunca Alta).
export const PRICE_ESTIMATE_STATUSES = ['ESTIMATED', 'REFERENCE_BASED', 'LOW_CONFIDENCE', 'INSUFFICIENT_DATA', 'NO_DATA'] as const;
export type PriceEstimateStatus = (typeof PRICE_ESTIMATE_STATUSES)[number];

export const CONFIDENCE_LEVELS = ['HIGH', 'MEDIUM', 'LOW'] as const;
export type ConfidenceLevel = (typeof CONFIDENCE_LEVELS)[number];

export const PRICE_POSITIONS = ['BELOW', 'WITHIN', 'ABOVE'] as const;
export type PricePosition = (typeof PRICE_POSITIONS)[number];

export const PRICE_FACTOR_CODES = [
  'MILEAGE',
  'YEAR',
  'EQUIPMENT',
  'DAMAGE',
  'DAMAGE_UNKNOWN',
  'OWN_COMPARABLES',
  'SOLD_LAST_PRICE',
  'REFERENCE_PRICES',
  'MARKET_SUPPLY',
] as const;
export type PriceFactorCode = (typeof PRICE_FACTOR_CODES)[number];

export const BUYER_USAGES = ['CITY', 'HIGHWAY', 'MIXED', 'FAMILY', 'WORK_CARGO', 'OFFROAD'] as const;
export type BuyerUsage = (typeof BUYER_USAGES)[number];

export const BUYER_PRIORITIES = ['FAIR_PRICE', 'LOW_MILEAGE', 'NEWER', 'CERTIFIED', 'FUEL_ECONOMY', 'EQUIPMENT'] as const;
export type BuyerPriority = (typeof BUYER_PRIORITIES)[number];

export const RECOMMENDATION_REASONS = [
  'PRICE_BELOW_RANGE',
  'PRICE_WITHIN_RANGE',
  'PRICE_ABOVE_RANGE',
  'NO_FAIR_PRICE',
  'CERTIFIED',
  'NOT_INSPECTED',
  'REGISTRY_VERIFIED',
  'NO_DAMAGES_REPORTED',
  'DAMAGES_REPORTED',
  'LOW_MILEAGE',
  'HIGH_MILEAGE',
  'RECENT_YEAR',
  'OLD_YEAR',
  'BUDGET_HEADROOM',
  'USAGE_MATCH',
  'USAGE_MISMATCH',
  'EQUIPMENT_MATCH',
  'MISSING_FEATURES',
  'FUEL_EFFICIENT',
] as const;
export type RecommendationReason = (typeof RECOMMENDATION_REASONS)[number];

export const PRICING_USE_CASES = ['PRICE_ESTIMATE', 'BUYER_RECOMMENDATION'] as const;
export type PricingUseCase = (typeof PRICING_USE_CASES)[number];

export const EXPLANATION_SOURCES = ['MODEL', 'TEMPLATE'] as const;
export type ExplanationSource = (typeof EXPLANATION_SOURCES)[number];

/** Seguro (F4) y credito (F6) todavia no existen. */
export const NOT_AVAILABLE_YET = 'NOT_AVAILABLE_YET';

export interface PriceFactor {
  code: PriceFactorCode;
  /** Fraccion con signo (0.05 = 5 % mas); null en los factores descriptivos. */
  impact: number | null;
  subjectValue: number | null;
  /** Mediana de los comparables; en REFERENCE_PRICES, el peso de los precios de referencia. */
  marketValue: number | null;
  count: number | null;
}

export interface FairPrice {
  listingId: Uuid;
  inferenceId: Uuid;
  status: PriceEstimateStatus;
  currency: string | null;
  price: number | null;
  low: number | null;
  center: number | null;
  high: number | null;
  confidence: number;
  confidenceLevel: ConfidenceLevel;
  position: PricePosition | null;
  deviation: number | null;
  ownComparables: number;
  soldComparables: number;
  referenceCount: number;
  referenceWeight: number;
  minComparables: number;
  factors: PriceFactor[];
  modelVersion: string;
  computedAt: string;
  /** Fuentes declaradas de los precios de referencia usados (crautos, lista de Motoria...). */
  referenceSources?: string[];
}

export interface PricingListingCard {
  id: Uuid;
  status: string;
  title: string | null;
  brand: string | null;
  model: string | null;
  modelYear: number | null;
  mileage: number | null;
  price: number | null;
  currency: string | null;
  bodyType: string | null;
  fuel: string | null;
  transmission: string | null;
  province: string | null;
  trustLevel: TrustLevel | null;
  certificationLevel: CertificationLevel | null;
  coverPhotoUrl: string | null;
  sponsored: boolean;
}

export interface ComparablesCriteria {
  category: string | null;
  bodyType: string | null;
  currency: string | null;
  minPrice: number | null;
  maxPrice: number | null;
  yearFrom: number | null;
  yearTo: number | null;
  minMileage: number | null;
  maxMileage: number | null;
  limit: number;
  rulesVersion: string;
}

export interface Comparables {
  listingId: Uuid;
  criteria: ComparablesCriteria;
  items: PricingListingCard[];
}

export interface ComparisonDamages {
  minor: number;
  moderate: number;
  severe: number;
  structural: number;
  total: number;
}

export interface RunningCostData {
  kmPerLiter: number | null;
  maintenancePerYear: number | null;
  currency: string | null;
  sourceName: string;
  sourceDate: string;
}

export interface ComparisonColumn {
  listing: PricingListingCard;
  drivetrain: string | null;
  doors: number | null;
  seats: number | null;
  engineDisplacementCc: number | null;
  origin: string | null;
  condition: string | null;
  taxPaid: boolean | null;
  inspectionCurrent: boolean | null;
  negotiable: boolean;
  features: string[];
  damages: ComparisonDamages | null;
  fairPrice: FairPrice;
  runningCost: RunningCostData | null;
  insuranceStatus: string;
  creditStatus: string;
}

export interface Comparison {
  columns: ComparisonColumn[];
}

export interface RecommendRequest {
  budgetMax: number;
  budgetMin?: number;
  currency?: string;
  usage: BuyerUsage;
  priorities?: BuyerPriority[];
  bodyTypes?: string[];
  fuels?: string[];
  transmissions?: string[];
  features?: string[];
  minYear?: number;
  maxMileage?: number;
  language?: 'es' | 'en';
}

export interface RecommendedItem {
  rank: number;
  listing: PricingListingCard;
  pros: RecommendationReason[];
  cons: RecommendationReason[];
  explanation: string;
  pricePosition: PricePosition | null;
  confidenceLevel: ConfidenceLevel | null;
  fairLow: number | null;
  fairHigh: number | null;
  sponsored: boolean;
}

export interface Recommendation {
  inferenceId: Uuid;
  explanationSource: ExplanationSource;
  summary: string;
  items: RecommendedItem[];
  candidatesConsidered: number;
  rulesVersion: string;
}

export interface ReferencePrice {
  id: Uuid;
  countryCode: string;
  brand: string;
  model: string;
  modelYear: number;
  versionLabel: string | null;
  mileageMin: number | null;
  mileageMax: number | null;
  price: number;
  currency: string;
  sourceName: string;
  sourceDate: string;
  validFrom: string;
  validUntil: string;
  notes: string | null;
  active: boolean;
  createdAt: string;
  createdBy: string;
  deactivatedAt: string | null;
  deactivatedBy: string | null;
  /** Modelo y version del catalogo (add-catalogo-vehiculos); null en las referencias solo de texto. */
  catalogModelCode: string | null;
  catalogVersionCode: string | null;
}

export interface CreateReferencePriceRequest {
  countryCode?: string;
  brand: string;
  model: string;
  modelYear: number;
  versionLabel?: string;
  mileageMin?: number;
  mileageMax?: number;
  price: number;
  currency: string;
  sourceName: string;
  sourceDate: string;
  validFrom: string;
  validUntil: string;
  notes?: string;
  /** Elegidos del catalogo; la version necesita su modelo y cubrir el anio. */
  catalogModelCode?: string;
  catalogVersionCode?: string;
}

/** Importacion masiva (CSV del backoffice): hasta 1000 filas por solicitud; todas o ninguna. */
export const REFERENCE_PRICE_IMPORT_CHUNK = 1000;

export interface ImportReferencePricesRequest {
  rows: CreateReferencePriceRequest[];
  /** Fuente cuyos precios vigentes se retiran antes de cargar (refresco mensual); solo en la primera tanda. */
  replaceSource?: string;
}

export interface ReferencePriceImportRowError {
  /** Fila dentro de la solicitud, desde 1. */
  row: number;
  code: string;
  problems: string[];
}

export interface ReferencePriceImportResult {
  created: number;
  deactivated: number;
  /** Vacio cuando la carga se hizo; con filas invalidas el backend responde 400 REFERENCE_PRICE_IMPORT_INVALID. */
  errors: ReferencePriceImportRowError[];
}

export interface RunningCost {
  id: Uuid;
  countryCode: string;
  brand: string;
  model: string;
  yearFrom: number;
  yearTo: number;
  kmPerLiter: number | null;
  maintenancePerYear: number | null;
  currency: string | null;
  sourceName: string;
  sourceDate: string;
  notes: string | null;
  active: boolean;
  createdAt: string;
  createdBy: string;
  deactivatedAt: string | null;
  deactivatedBy: string | null;
}

export interface CreateRunningCostRequest {
  countryCode?: string;
  brand: string;
  model: string;
  yearFrom: number;
  yearTo: number;
  kmPerLiter?: number;
  maintenancePerYear?: number;
  currency?: string;
  sourceName: string;
  sourceDate: string;
  notes?: string;
}

export interface PricingInferenceSummary {
  id: Uuid;
  useCase: PricingUseCase;
  status: string;
  provider: string;
  model: string;
  promptVersion: string;
  subjectRef: Uuid | null;
  confidence: number | null;
  errorCode: string | null;
  createdAt: string;
  createdBy: string;
}

export interface PricingInferenceDetail extends PricingInferenceSummary {
  inputRefs: string | null;
  outputJson: string | null;
  explanation: string | null;
  latencyMs: number | null;
  inputTokens: number | null;
  outputTokens: number | null;
  costUsd: number | null;
}

export interface PricingParameters {
  country: string;
  pricing: Record<string, number | boolean>;
  recommendation: Record<string, number | boolean>;
  fairPriceModel: string;
  comparableRules: string;
  recommendationRules: string;
}

export const pricingKeys = {
  fairPrice: (listingId: Uuid) => ['pricing', 'fair-price', listingId] as const,
  comparables: (listingId: Uuid) => ['pricing', 'comparables', listingId] as const,
  compare: (ids: readonly Uuid[]) => ['pricing', 'compare', ...ids] as const,
  referencePrices: (activeOnly: boolean, page: number) =>
    ['admin', 'pricing', 'reference-prices', activeOnly, page] as const,
  runningCosts: (activeOnly: boolean, page: number) => ['admin', 'pricing', 'running-costs', activeOnly, page] as const,
  inferences: (useCase: PricingUseCase, subject: string, page: number) =>
    ['backoffice', 'pricing', 'inferences', useCase, subject, page] as const,
  inference: (id: Uuid) => ['backoffice', 'pricing', 'inference', id] as const,
  parameters: () => ['backoffice', 'pricing', 'parameters'] as const,
};

// ---------- Comprador ----------

export function useFairPrice(listingId: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: pricingKeys.fairPrice(listingId ?? ''),
    queryFn: () => client.get<FairPrice>('/pricing/listings/' + seg(listingId ?? '') + '/fair-price'),
    enabled: Boolean(listingId),
    retry: false,
  });
}

export function useComparables(listingId: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: pricingKeys.comparables(listingId ?? ''),
    queryFn: () => client.get<Comparables>('/pricing/listings/' + seg(listingId ?? '') + '/comparables'),
    enabled: Boolean(listingId),
    retry: false,
  });
}

/** De 2 a 4 anuncios publicados distintos. */
export function useComparison(ids: readonly Uuid[]) {
  const client = useApiClient();
  return useQuery({
    queryKey: pricingKeys.compare(ids),
    queryFn: () => client.get<Comparison>('/pricing/compare', { id: ids }),
    enabled: ids.length >= 2 && ids.length <= 4,
    retry: false,
  });
}

export function useRecommend() {
  const client = useApiClient();
  return useMutation({
    mutationFn: (body: RecommendRequest) => client.post<Recommendation>('/pricing/recommendations', body),
  });
}

// ---------- ADMIN: carga manual ----------

export function useReferencePrices(activeOnly: boolean, page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: pricingKeys.referencePrices(activeOnly, page),
    queryFn: () =>
      client.get<Page<ReferencePrice>>('/admin/pricing/reference-prices', {
        activeOnly,
        page,
        size: DEFAULT_PAGE_SIZE,
      }),
    placeholderData: (previous) => previous,
  });
}

export function useCreateReferencePrice() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: CreateReferencePriceRequest) =>
      client.post<ReferencePrice>('/admin/pricing/reference-prices', body),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['admin', 'pricing', 'reference-prices'] }),
  });
}

/**
 * Una tanda de la importacion masiva; la pagina envia las tandas una tras otra con mutateAsync. Con filas invalidas
 * responde 400 REFERENCE_PRICE_IMPORT_INVALID con detalles «row N: problema» (N dentro de la tanda).
 */
export function useImportReferencePrices() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: ImportReferencePricesRequest) =>
      client.post<ReferencePriceImportResult>('/admin/pricing/reference-prices/import', body),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['admin', 'pricing', 'reference-prices'] }),
  });
}

export function useDeactivateReferencePrice() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: Uuid) =>
      client.post<ReferencePrice>('/admin/pricing/reference-prices/' + seg(id) + '/deactivate'),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['admin', 'pricing', 'reference-prices'] }),
  });
}

export function useRunningCosts(activeOnly: boolean, page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: pricingKeys.runningCosts(activeOnly, page),
    queryFn: () =>
      client.get<Page<RunningCost>>('/admin/pricing/running-costs', { activeOnly, page, size: DEFAULT_PAGE_SIZE }),
    placeholderData: (previous) => previous,
  });
}

export function useCreateRunningCost() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: CreateRunningCostRequest) => client.post<RunningCost>('/admin/pricing/running-costs', body),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['admin', 'pricing', 'running-costs'] }),
  });
}

export function useDeactivateRunningCost() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: Uuid) => client.post<RunningCost>('/admin/pricing/running-costs/' + seg(id) + '/deactivate'),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['admin', 'pricing', 'running-costs'] }),
  });
}

// ---------- BACKOFFICE y ADMIN: auditoria ----------

export function usePricingInferences(useCase: PricingUseCase, subject: string, page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: pricingKeys.inferences(useCase, subject, page),
    queryFn: () =>
      client.get<Page<PricingInferenceSummary>>('/backoffice/pricing/inferences', {
        useCase,
        subject: subject.trim() === '' ? undefined : subject.trim(),
        page,
        size: DEFAULT_PAGE_SIZE,
      }),
    placeholderData: (previous) => previous,
  });
}

export function usePricingInference(id: Uuid | null) {
  const client = useApiClient();
  return useQuery({
    queryKey: pricingKeys.inference(id ?? ''),
    queryFn: () => client.get<PricingInferenceDetail>('/backoffice/pricing/inferences/' + seg(id ?? '')),
    enabled: Boolean(id),
  });
}

export function usePricingParameters() {
  const client = useApiClient();
  return useQuery({
    queryKey: pricingKeys.parameters(),
    queryFn: () => client.get<PricingParameters>('/backoffice/pricing/parameters'),
  });
}
