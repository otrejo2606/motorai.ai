import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import type { ListingSummary, Page, Uuid } from './types';

// «Gama alta y colección» (add-gama-alta-coleccion). Reglas administrables: marca premium (siempre), versión deportiva
// o de lujo de cualquier marca, precio desde un umbral (ruta adicional) y decisión manual del backoffice. Por qué un
// anuncio entró solo lo ve el backoffice. Colección: 25 años o más, marcada por el vendedor y aprobada por el backoffice.
// Depósito de reserva en la moneda del anuncio (₡500 000 o US$1 000 por defecto), pagado con el módulo de pagos.

export const SHOWCASE_SEGMENTS = ['HIGH_END', 'COLLECTION'] as const;
export type ShowcaseSegment = (typeof SHOWCASE_SEGMENTS)[number];

export const SHOWCASE_TYPES = [
  'SUV_LUXURY',
  'EXECUTIVE_SEDAN',
  'SPORTS',
  'HYBRID_ELECTRIC',
  'FULL_PICKUP',
  'LOW_MILEAGE',
] as const;
export type ShowcaseType = (typeof SHOWCASE_TYPES)[number];

export const RESTORATION_LEVELS = ['ORIGINAL', 'RESTORED', 'CONCOURS', 'RESTOMOD'] as const;
export type RestorationLevel = (typeof RESTORATION_LEVELS)[number];

export const COLLECTION_STATUSES = ['NONE', 'PENDING', 'APPROVED', 'REJECTED'] as const;
export type CollectionStatus = (typeof COLLECTION_STATUSES)[number];

export const SEGMENT_REASONS = ['MAKE', 'MODEL', 'VERSION', 'PRICE', 'MANUAL'] as const;
export type SegmentReason = (typeof SEGMENT_REASONS)[number];

export type SegmentOverride = 'INCLUDE' | 'EXCLUDE';
export type RegistryMatch = 'DECLARED' | 'MATCHES' | 'MISMATCH';

export const COLLECTION_DOCUMENT_KINDS = [
  'RESTORATION_INVOICES',
  'PROCESS_PHOTOS',
  'MANUAL_AND_TOOLS',
  'REGISTRY',
  'PERIOD_DOCUMENTS',
  'OTHER',
] as const;
export type CollectionDocumentKind = (typeof COLLECTION_DOCUMENT_KINDS)[number];

export const COLLECTION_DOCUMENT_STATUSES = ['PENDING', 'VERIFIED', 'INCLUDED', 'REJECTED'] as const;
export type CollectionDocumentStatus = (typeof COLLECTION_DOCUMENT_STATUSES)[number];

export type HighEndInspectionKind = 'EXTENDED' | 'SPECIALIST';
export type InspectionItemOutcome = 'OK' | 'WARN' | 'FAIL';

export const RESERVATION_STATUSES = ['PENDING_PAYMENT', 'ACTIVE', 'EXPIRED', 'CANCELLED', 'REFUNDED', 'APPLIED'] as const;
export type ReservationStatus = (typeof RESERVATION_STATUSES)[number];

export type AdvisorRequestKind = 'ADVISOR' | 'PRICE';
export const ADVISOR_REQUEST_STATUSES = ['OPEN', 'CONTACTED', 'CLOSED'] as const;
export type AdvisorRequestStatus = (typeof ADVISOR_REQUEST_STATUSES)[number];

export interface HighEndTerms {
  depositAmountCrc: number;
  depositAmountUsd: number;
  reservationDays: number;
  collectionMinAgeYears: number;
  inspectionValidDays: number;
  /** Régimen de placas y RTV de vehículos de colección: vacío mientras el dueño no lo verifique. */
  legalNote: string | null;
}

export interface HighEndBadge {
  listingId: Uuid;
  highEnd: boolean;
  collection: boolean;
  priceOnRequest: boolean;
  verifiedBuyersOnly: boolean;
  extendedInspection: HighEndInspectionKind | null;
  reservedUntil: string | null;
  restorationLevel: RestorationLevel | null;
}

export interface CollectionProfile {
  engineDescription: string | null;
  engineOriginal: boolean | null;
  numbersMatching: boolean | null;
  gearboxDescription: string | null;
  gearboxOriginal: boolean | null;
  factoryPaint: boolean | null;
  paintColor: string | null;
  restorationLevel: RestorationLevel;
  restorationYear: number | null;
  conditionSummary: string | null;
  ownersCount: number | null;
  ownerStory: string | null;
  chassisVinStatus: RegistryMatch;
  chassisVinCheckedAt: string | null;
}

export interface CollectionDocument {
  id: Uuid;
  kind: CollectionDocumentKind;
  title: string;
  detail: string | null;
  status: CollectionDocumentStatus;
  reviewNote: string | null;
  reviewedAt: string | null;
}

export interface SpecialistAppraisal {
  id: Uuid;
  amount: number;
  rangeMin: number;
  rangeMax: number;
  currency: string;
  appraisedOn: string;
  partnerId: Uuid | null;
  partnerName: string;
  notes: string | null;
}

export interface HighEndInspection {
  id: Uuid;
  kind: HighEndInspectionKind;
  partnerId: Uuid | null;
  partnerName: string;
  inspectedOn: string;
  pointsChecked: number;
  summary: string | null;
  inspectionId: Uuid | null;
  current: boolean;
  items: { label: string; outcome: InspectionItemOutcome; note: string | null }[];
}

export interface HighEndListing {
  listingId: Uuid;
  highEnd: boolean;
  collection: boolean;
  /** Solo para el dueño y el backoffice. */
  collectionStatus: CollectionStatus | null;
  priceOnRequest: boolean;
  verifiedBuyersOnly: boolean;
  reservedUntil: string | null;
  reservedByMe: boolean;
  profile: CollectionProfile | null;
  documents: CollectionDocument[];
  appraisal: SpecialistAppraisal | null;
  inspection: HighEndInspection | null;
  terms: HighEndTerms;
  owner: boolean;
}

export interface HighEndSeller {
  listingId: Uuid;
  highEnd: boolean;
  collectionStatus: CollectionStatus;
  collectionNote: string | null;
  priceOnRequest: boolean;
  verifiedBuyersOnly: boolean;
  collectionEligible: boolean;
  collectionMinAgeYears: number;
  profile: CollectionProfile | null;
  documents: CollectionDocument[];
}

export interface CollectionMarkRequest {
  collection: boolean;
  engineDescription?: string | null;
  engineOriginal?: boolean | null;
  numbersMatching?: boolean | null;
  gearboxDescription?: string | null;
  gearboxOriginal?: boolean | null;
  factoryPaint?: boolean | null;
  paintColor?: string | null;
  restorationLevel?: RestorationLevel | null;
  restorationYear?: number | null;
  conditionSummary?: string | null;
  ownersCount?: number | null;
  ownerStory?: string | null;
}

export interface DepositCheckout {
  reservationId: Uuid;
  chargeId: Uuid;
  checkoutUrl: string | null;
  amount: number;
  currency: string;
  reservationDays: number;
}

export interface HighEndReservation {
  id: Uuid;
  listingId: Uuid;
  listingName: string | null;
  publicCode: string | null;
  buyerId: Uuid;
  amount: number;
  currency: string;
  status: ReservationStatus;
  chargeId: Uuid | null;
  paidAt: string | null;
  reservedUntil: string | null;
  decisionReason: string | null;
  decidedBy: string | null;
  decidedAt: string | null;
  createdAt: string;
}

export interface AdvisorRequest {
  id: Uuid;
  listingId: Uuid;
  listingName: string | null;
  publicCode: string | null;
  buyerId: Uuid;
  kind: AdvisorRequestKind;
  message: string | null;
  status: AdvisorRequestStatus;
  handledNote: string | null;
  handledBy: string | null;
  handledAt: string | null;
  createdAt: string;
}

export interface HighEndRules {
  premiumMakes: string[];
  modelRules: string[];
  versionKeywords: string[];
  priceRuleEnabled: boolean;
  priceThresholdCrc: number;
  /** Tipo de cambio del sistema para los precios en dólares (solo lectura). */
  usdCrcRate?: number;
  collectionMinAgeYears: number;
  depositAmountCrc: number;
  depositAmountUsd: number;
  reservationDays: number;
  inspectionValidDays: number;
  legalNote: string | null;
  updatedAt?: string;
  updatedBy?: string;
}

export interface BackofficeSegment {
  listingId: Uuid;
  name: string | null;
  publicCode: string | null;
  listingStatus: string | null;
  price: number | null;
  currency: string | null;
  modelYear: number | null;
  highEnd: boolean;
  reasons: SegmentReason[];
  matchedRule: string | null;
  override: SegmentOverride | null;
  overrideReason: string | null;
  overrideBy: string | null;
  overrideAt: string | null;
  collectionStatus: CollectionStatus;
  collectionNote: string | null;
  priceOnRequest: boolean;
  verifiedBuyersOnly: boolean;
  evaluatedAt: string | null;
}

export interface BackofficeSegmentDetail {
  segment: BackofficeSegment;
  profile: CollectionProfile | null;
  documents: CollectionDocument[];
  appraisals: SpecialistAppraisal[];
  inspections: HighEndInspection[];
}

export interface AppraisalRequest {
  amount: number;
  rangeMin: number;
  rangeMax: number;
  currency: 'CRC' | 'USD';
  appraisedOn: string;
  partnerId?: Uuid | null;
  partnerName?: string | null;
  notes?: string | null;
}

export interface HighEndInspectionRequest {
  kind: HighEndInspectionKind;
  partnerId?: Uuid | null;
  partnerName?: string | null;
  inspectedOn: string;
  pointsChecked: number;
  summary?: string | null;
  inspectionId?: Uuid | null;
  items: { label: string; outcome: InspectionItemOutcome; note?: string | null }[];
}

// ---------- Reglas puras ----------

/** Monto del depósito en la moneda del anuncio (colones por defecto). */
export function depositFor(terms: HighEndTerms, listingCurrency: string | null | undefined): {
  amount: number;
  currency: 'CRC' | 'USD';
} {
  return listingCurrency === 'USD'
    ? { amount: terms.depositAmountUsd, currency: 'USD' }
    : { amount: terms.depositAmountCrc, currency: 'CRC' };
}

/** Un clásico tiene al menos minAge años sobre el año actual. */
export function collectionEligible(modelYear: number | null | undefined, minAge: number, today = new Date()): boolean {
  return typeof modelYear === 'number' && today.getFullYear() - modelYear >= minAge;
}

/** Nivel de restauración como posición del medidor (1 a 4). */
export function restorationStep(level: RestorationLevel | null | undefined): number {
  return level ? RESTORATION_LEVELS.indexOf(level) + 1 : 0;
}

/** Badges por anuncio para cruzarlos con las tarjetas. */
export function badgesById(badges: HighEndBadge[] | undefined): Map<Uuid, HighEndBadge> {
  const map = new Map<Uuid, HighEndBadge>();
  badges?.forEach((badge) => map.set(badge.listingId, badge));
  return map;
}

/** Lista escrita en el backoffice, una por línea o separada por comas. */
export function parseRuleList(text: string): string[] {
  const seen = new Set<string>();
  const result: string[] = [];
  text
    .split(/[\n,]/)
    .map((value) => value.trim())
    .filter(Boolean)
    .forEach((value) => {
      const key = value.toUpperCase();
      if (!seen.has(key)) {
        seen.add(key);
        result.push(value);
      }
    });
  return result;
}

// ---------- Hooks públicos ----------

export const highEndKeys = {
  all: ['highEnd'] as const,
  terms: () => ['highEnd', 'terms'] as const,
  showcase: (segment: ShowcaseSegment, type: ShowcaseType | null, page: number) =>
    ['highEnd', 'showcase', segment, type ?? 'ALL', page] as const,
  counts: (segment: ShowcaseSegment) => ['highEnd', 'counts', segment] as const,
  badges: (ids: Uuid[]) => ['highEnd', 'badges', ids.join(',')] as const,
  listing: (id: Uuid) => ['highEnd', 'listing', id] as const,
  seller: (id: Uuid) => ['highEnd', 'seller', id] as const,
  reservations: () => ['highEnd', 'reservations', 'mine'] as const,
};

export function useHighEndTerms() {
  const client = useApiClient();
  return useQuery({ queryKey: highEndKeys.terms(), queryFn: () => client.get<HighEndTerms>('/high-end/terms') });
}

export function useShowcase(segment: ShowcaseSegment, type: ShowcaseType | null, page = 0, size = 12) {
  const client = useApiClient();
  return useQuery({
    queryKey: highEndKeys.showcase(segment, type, page),
    queryFn: () =>
      client.get<Page<ListingSummary>>('/showcase/listings', { segment, type: type ?? undefined, page, size }),
  });
}

export function useShowcaseCounts(segment: ShowcaseSegment) {
  const client = useApiClient();
  return useQuery({
    queryKey: highEndKeys.counts(segment),
    queryFn: () => client.get<Partial<Record<ShowcaseType, number>>>('/showcase/counts', { segment }),
  });
}

export function useHighEndBadges(ids: Uuid[]) {
  const client = useApiClient();
  const sorted = [...new Set(ids)].sort().slice(0, 60);
  return useQuery({
    queryKey: highEndKeys.badges(sorted),
    queryFn: () => client.get<HighEndBadge[]>('/high-end/badges', { ids: sorted.join(',') }),
    enabled: sorted.length > 0,
  });
}

export function useHighEndListing(id: Uuid | null | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: highEndKeys.listing(id ?? ''),
    queryFn: () => client.get<HighEndListing>('/high-end/listings/' + seg(id ?? '')),
    enabled: Boolean(id),
    retry: false,
  });
}

function useHighEndMutation<A, R>(fn: (args: A) => Promise<R>) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: fn,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: highEndKeys.all }),
  });
}

export function useAskAdvisor() {
  const client = useApiClient();
  return useHighEndMutation(
    ({ listingId, kind, message }: { listingId: Uuid; kind: AdvisorRequestKind; message?: string | null }) =>
      client.post<AdvisorRequest>('/high-end/listings/' + seg(listingId) + '/advisor', { kind, message }),
  );
}

export function useHighEndContact() {
  const client = useApiClient();
  return useMutation({
    mutationFn: (listingId: Uuid) => client.post<{ url: string }>('/high-end/listings/' + seg(listingId) + '/contact'),
  });
}

export function useReserveDeposit() {
  const client = useApiClient();
  return useHighEndMutation((listingId: Uuid) =>
    client.post<DepositCheckout>('/high-end/listings/' + seg(listingId) + '/reservation'),
  );
}

export function useMyReservations(enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: highEndKeys.reservations(),
    queryFn: () => client.get<HighEndReservation[]>('/high-end/reservations/mine'),
    enabled,
  });
}

// ---------- Vendedor ----------

const mine = (listingId: Uuid) => '/high-end/my-listings/' + seg(listingId);

export function useMyHighEnd(listingId: Uuid | null | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: highEndKeys.seller(listingId ?? ''),
    queryFn: () => client.get<HighEndSeller>(mine(listingId ?? '')),
    enabled: Boolean(listingId),
  });
}

export function useUpdateHighEndOptions() {
  const client = useApiClient();
  return useHighEndMutation(
    ({ listingId, priceOnRequest, verifiedBuyersOnly }: { listingId: Uuid; priceOnRequest: boolean; verifiedBuyersOnly: boolean }) =>
      client.put<HighEndSeller>(mine(listingId) + '/options', { priceOnRequest, verifiedBuyersOnly }),
  );
}

export function useMarkCollection() {
  const client = useApiClient();
  return useHighEndMutation(({ listingId, body }: { listingId: Uuid; body: CollectionMarkRequest }) =>
    client.put<HighEndSeller>(mine(listingId) + '/collection', body),
  );
}

export function useAddCollectionDocument() {
  const client = useApiClient();
  return useHighEndMutation(
    ({ listingId, kind, title, detail }: { listingId: Uuid; kind: CollectionDocumentKind; title: string; detail?: string | null }) =>
      client.post<HighEndSeller>(mine(listingId) + '/documents', { kind, title, detail }),
  );
}

export function useRemoveCollectionDocument() {
  const client = useApiClient();
  return useHighEndMutation(({ listingId, documentId }: { listingId: Uuid; documentId: Uuid }) =>
    client.delete<HighEndSeller>(mine(listingId) + '/documents/' + seg(documentId)),
  );
}

// ---------- Backoffice ----------

const BO = '/backoffice/high-end';

export function useHighEndRules() {
  const client = useApiClient();
  return useQuery({ queryKey: ['highEnd', 'bo', 'rules'], queryFn: () => client.get<HighEndRules>(BO + '/rules') });
}

export function useUpdateHighEndRules() {
  const client = useApiClient();
  return useHighEndMutation((body: HighEndRules) => client.put<HighEndRules>(BO + '/rules', body));
}

export interface SegmentFilter {
  highEnd?: boolean;
  collection?: CollectionStatus;
  overridden?: boolean;
  page?: number;
}

export function useHighEndSegments(filter: SegmentFilter) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['highEnd', 'bo', 'segments', filter],
    queryFn: () =>
      client.get<Page<BackofficeSegment>>(BO + '/segments', {
        highEnd: filter.highEnd,
        collection: filter.collection,
        overridden: filter.overridden ? true : undefined,
        page: filter.page ?? 0,
        size: 20,
      }),
  });
}

export function useHighEndSegmentDetail(listingId: Uuid | null | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['highEnd', 'bo', 'segment', listingId ?? ''],
    queryFn: () => client.get<BackofficeSegmentDetail>(BO + '/segments/' + seg(listingId ?? '')),
    enabled: Boolean(listingId),
  });
}

export function useOverrideSegment() {
  const client = useApiClient();
  return useHighEndMutation(
    ({ listingId, override, reason }: { listingId: Uuid; override: SegmentOverride | null; reason: string | null }) =>
      client.put<BackofficeSegmentDetail>(BO + '/segments/' + seg(listingId) + '/override', { override, reason }),
  );
}

export function useReviewCollection() {
  const client = useApiClient();
  return useHighEndMutation(({ listingId, approve, note }: { listingId: Uuid; approve: boolean; note: string | null }) =>
    client.post<BackofficeSegmentDetail>(BO + '/segments/' + seg(listingId) + '/collection-review', { approve, note }),
  );
}

export function useCheckChassisVin() {
  const client = useApiClient();
  return useHighEndMutation(({ listingId, result }: { listingId: Uuid; result: Exclude<RegistryMatch, 'DECLARED'> }) =>
    client.post<BackofficeSegmentDetail>(BO + '/segments/' + seg(listingId) + '/chassis-vin', { result }),
  );
}

export function useReviewCollectionDocument() {
  const client = useApiClient();
  return useHighEndMutation(
    ({ documentId, status, note }: { documentId: Uuid; status: CollectionDocumentStatus; note: string | null }) =>
      client.post<BackofficeSegmentDetail>(BO + '/documents/' + seg(documentId) + '/review', { status, note }),
  );
}

export function useRecordAppraisal() {
  const client = useApiClient();
  return useHighEndMutation(({ listingId, body }: { listingId: Uuid; body: AppraisalRequest }) =>
    client.post<BackofficeSegmentDetail>(BO + '/segments/' + seg(listingId) + '/appraisals', body),
  );
}

export function useRecordHighEndInspection() {
  const client = useApiClient();
  return useHighEndMutation(({ listingId, body }: { listingId: Uuid; body: HighEndInspectionRequest }) =>
    client.post<BackofficeSegmentDetail>(BO + '/segments/' + seg(listingId) + '/inspections', body),
  );
}

export function useHighEndReservations(status: ReservationStatus | null, page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['highEnd', 'bo', 'reservations', status ?? 'ALL', page],
    queryFn: () =>
      client.get<Page<HighEndReservation>>(BO + '/reservations', { status: status ?? undefined, page, size: 20 }),
  });
}

export function useDecideDeposit() {
  const client = useApiClient();
  return useHighEndMutation(
    ({ reservationId, decision, reason }: { reservationId: Uuid; decision: 'refund' | 'apply'; reason: string }) =>
      client.post<HighEndReservation>(BO + '/reservations/' + seg(reservationId) + '/' + decision, { reason }),
  );
}

export function useAdvisorRequests(status: AdvisorRequestStatus | null, page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['highEnd', 'bo', 'advisor', status ?? 'ALL', page],
    queryFn: () =>
      client.get<Page<AdvisorRequest>>(BO + '/advisor-requests', { status: status ?? undefined, page, size: 20 }),
  });
}

export function useHandleAdvisorRequest() {
  const client = useApiClient();
  return useHighEndMutation(
    ({ requestId, status, note }: { requestId: Uuid; status: Exclude<AdvisorRequestStatus, 'OPEN'>; note: string | null }) =>
      client.post<AdvisorRequest>(BO + '/advisor-requests/' + seg(requestId) + '/handle', { status, note }),
  );
}
