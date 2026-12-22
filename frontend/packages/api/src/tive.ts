import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import { DEFAULT_PAGE_SIZE } from './hooks';
import type { IsoDateTime, Page, Uuid } from './types';

// Tarjeta TIVE de DEKRA (add-lectura-tive-dekra): solo el vendedor la sube (al publicar y desde «Mis anuncios");
// Motoria la lee (reglas para el texto de un PDF, IA para una foto), la valida contra el anuncio y un analista del
// backoffice la confirma. Solo la tarjeta confirmada cuenta. El taller la ve como referencia en la inspeccion.

export const TIVE_RATINGS = ['LEVE', 'GRAVE', 'MUY_GRAVE'] as const;
export type TiveRating = (typeof TIVE_RATINGS)[number];

export const TIVE_OUTCOMES = ['FAVORABLE', 'FAVORABLE_MINOR', 'UNFAVORABLE', 'DANGEROUS'] as const;
export type TiveOutcome = (typeof TIVE_OUTCOMES)[number];

export type TiveEffect = 'OBSERVATION' | 'REINSPECTION' | 'SUSPEND_SEAL';
export type TiveCheckLevel = 'OK' | 'ALERT' | 'ERROR';
export const TIVE_CARD_STATUSES = ['PENDING_REVIEW', 'CONFIRMED', 'REJECTED', 'SUPERSEDED'] as const;
export type TiveCardStatus = (typeof TIVE_CARD_STATUSES)[number];
export const TIVE_MEASUREMENT_KINDS = ['OPACITY', 'SUSPENSION', 'ALIGNMENT', 'BRAKES', 'OTHER'] as const;
export type TiveMeasurementKind = (typeof TIVE_MEASUREMENT_KINDS)[number];

/** Foto (JPG, PNG, WEBP, HEIC), PDF o copia en texto de la tarjeta. */
export const TIVE_ACCEPT = '.jpg,.jpeg,.png,.webp,.heic,.pdf,.txt,image/*,application/pdf,text/plain';
export const TIVE_MAX_BYTES = 8 * 1024 * 1024;

export interface TiveDefect {
  code: string | null;
  group: string | null;
  description: string | null;
  rating: TiveRating | null;
}

export interface TiveMeasurement {
  kind: TiveMeasurementKind;
  value: string;
}

/** Datos de la tarjeta; las fechas van como aaaa-mm-dd y «valida hasta» como aaaa-mm. */
export interface TiveData {
  cardNumber: string | null;
  plate: string | null;
  vin: string | null;
  brand: string | null;
  style: string | null;
  model: string | null;
  modelYear: number | null;
  previousOdometerKm: number | null;
  odometerKm: number | null;
  inspectionDate: string | null;
  reinspectionDeadline: string | null;
  validUntil: string | null;
  defects: TiveDefect[];
  measurements: TiveMeasurement[];
  resultText: string | null;
  serviceType: string | null;
  station: string | null;
}

export interface TiveCheck {
  code: string;
  level: TiveCheckLevel;
  message: string;
  params: string[];
}

export interface TiveDefectView extends TiveDefect {
  effect: TiveEffect;
}

export interface TiveAssessment {
  outcome: TiveOutcome;
  worstRating: TiveRating | null;
  requiresReinspection: boolean;
  reinspectionDeadline: string | null;
  suspendsSeal: boolean;
  valid: boolean;
  rtvCurrent: boolean;
  defects: TiveDefectView[];
}

export interface TiveExpected {
  plate: string | null;
  vin: string | null;
  brand: string | null;
  model: string | null;
  modelYear: number | null;
  declaredKm: number | null;
  inspectionKm: number | null;
}

export interface TivePreview {
  fileName: string | null;
  contentType: string;
  sizeBytes: number;
  source: 'RULES' | 'AI';
  aiUsed: boolean;
  aiError: string | null;
  data: TiveData;
  checks: TiveCheck[];
  worstCheck: TiveCheckLevel;
  assessment: TiveAssessment;
  /** Lectura de la IA sellada por el servidor: se reenvían con la tarjeta para que cuente como leída por la IA. */
  inferenceId: Uuid | null;
  previewToken: string | null;
}

export interface TiveCard {
  id: Uuid;
  listingId: Uuid;
  status: TiveCardStatus;
  /** MANUAL: valores enviados por el vendedor que no son la lectura de la IA del servidor (los ve el analista). */
  source: 'RULES' | 'AI' | 'MANUAL' | null;
  fileName: string | null;
  contentType: string | null;
  uploadedAt: IsoDateTime | null;
  reviewedAt: IsoDateTime | null;
  reviewNote: string | null;
  confirmed: boolean;
  data: TiveData;
  checks: TiveCheck[];
  worstCheck: TiveCheckLevel | null;
  assessment: TiveAssessment;
}

export interface ListingTive {
  verified: TiveCard | null;
  pending: TiveCard | null;
  latest: TiveCard | null;
}

export interface TiveCardInput {
  fileName?: string;
  contentBase64: string;
}

export interface TiveQueueItem {
  id: Uuid;
  listingId: Uuid;
  status: TiveCardStatus;
  source: 'RULES' | 'AI' | 'MANUAL';
  uploadedAt: IsoDateTime;
  plate: string | null;
  brand: string | null;
  style: string | null;
  modelYear: number | null;
  outcome: TiveOutcome;
  worstCheck: TiveCheckLevel;
}

export interface TiveReview {
  card: TiveCard;
  extracted: TiveData;
  expected: TiveExpected | null;
  otherConfirmed: boolean;
}

export interface TiveFile {
  url: string;
  expiresAt: IsoDateTime;
  fileName: string | null;
  contentType: string;
}

// ---------- Logica pura ----------

/** Color de una calificacion: LEVE ambar; GRAVE y MUY GRAVE rojo. */
export function tiveRatingTone(rating: TiveRating | null | undefined): 'warning' | 'error' | 'neutral' {
  if (rating === 'LEVE') return 'warning';
  if (rating === 'GRAVE' || rating === 'MUY_GRAVE') return 'error';
  return 'neutral';
}

/** Color del resultado global: favorable verde, con leves ambar, desfavorable y peligroso rojo. */
export function tiveOutcomeTone(outcome: TiveOutcome | null | undefined): 'success' | 'warning' | 'error' | 'neutral' {
  switch (outcome) {
    case 'FAVORABLE':
      return 'success';
    case 'FAVORABLE_MINOR':
      return 'warning';
    case 'UNFAVORABLE':
    case 'DANGEROUS':
      return 'error';
    default:
      return 'neutral';
  }
}

export function tiveCheckTone(level: TiveCheckLevel | null | undefined): 'success' | 'warning' | 'error' | 'neutral' {
  if (level === 'OK') return 'success';
  if (level === 'ALERT') return 'warning';
  if (level === 'ERROR') return 'error';
  return 'neutral';
}

/** Ordena los defectos del mas grave al mas leve (los sin calificacion al final), sin cambiar el orden entre iguales. */
export function sortTiveDefects<T extends Pick<TiveDefect, 'rating'>>(defects: T[]): T[] {
  const rank = (rating: TiveRating | null) => (rating === null ? 3 : 2 - TIVE_RATINGS.indexOf(rating));
  return defects
    .map((defect, index) => ({ defect, index }))
    .sort((a, b) => rank(a.defect.rating) - rank(b.defect.rating) || a.index - b.index)
    .map((item) => item.defect);
}

/** «2028-06» como fecha del primer dia del mes (para formatear mes y año); null si no es valido. */
export function tiveMonth(value: string | null | undefined): Date | null {
  if (!value) return null;
  const match = /^(\d{4})-(\d{2})$/.exec(value);
  if (!match) return null;
  const month = Number(match[2]);
  if (month < 1 || month > 12) return null;
  return new Date(Number(match[1]), month - 1, 1);
}

/** Nombre de mes y año en el idioma activo («junio de 2028», «June 2028»). */
export function formatTiveMonth(value: string | null | undefined, locale: string): string {
  const date = tiveMonth(value);
  return date ? new Intl.DateTimeFormat(locale, { month: 'long', year: 'numeric' }).format(date) : '-';
}

/** Tarjeta vacia para que el analista la complete a mano. */
export function emptyTiveData(): TiveData {
  return {
    cardNumber: null,
    plate: null,
    vin: null,
    brand: null,
    style: null,
    model: null,
    modelYear: null,
    previousOdometerKm: null,
    odometerKm: null,
    inspectionDate: null,
    reinspectionDeadline: null,
    validUntil: null,
    defects: [],
    measurements: [],
    resultText: null,
    serviceType: null,
    station: null,
  };
}

// ---------- Vendedor, ficha y taller ----------

export const tiveKeys = {
  listing: (listingId: Uuid) => ['tive', 'listing', listingId] as const,
  inspection: (inspectionId: Uuid) => ['tive', 'inspection', inspectionId] as const,
  queue: (status: TiveCardStatus, page: number) => ['backoffice', 'tive-cards', status, page] as const,
  review: (id: Uuid) => ['backoffice', 'tive-cards', 'review', id] as const,
};

export function useListingTive(listingId: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: tiveKeys.listing(listingId ?? ''),
    queryFn: () => client.get<ListingTive>('/listings/' + seg(listingId ?? '') + '/tive'),
    enabled: Boolean(listingId),
  });
}

export function useInspectionTive(inspectionId: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: tiveKeys.inspection(inspectionId ?? ''),
    queryFn: () => client.get<ListingTive>('/inspections/' + seg(inspectionId ?? '') + '/tive'),
    enabled: Boolean(inspectionId),
  });
}

export function usePreviewTive() {
  const client = useApiClient();
  return useMutation({
    mutationFn: ({ listingId, body }: { listingId: Uuid; body: TiveCardInput }) =>
      client.post<TivePreview>('/listings/' + seg(listingId) + '/tive/preview', body),
  });
}

export function useSubmitTive() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      listingId,
      card,
      proposed,
      inferenceId,
      previewToken,
    }: {
      listingId: Uuid;
      card: TiveCardInput;
      proposed?: TiveData | null;
      inferenceId?: Uuid | null;
      previewToken?: string | null;
    }) =>
      client.post<TiveCard>('/listings/' + seg(listingId) + '/tive', {
        card,
        proposed: proposed ?? null,
        inferenceId: inferenceId ?? null,
        previewToken: previewToken ?? null,
      }),
    onSuccess: (_card, variables) => queryClient.invalidateQueries({ queryKey: tiveKeys.listing(variables.listingId) }),
  });
}

// ---------- Backoffice ----------

export function useTiveQueue(status: TiveCardStatus, page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: tiveKeys.queue(status, page),
    queryFn: () => client.get<Page<TiveQueueItem>>('/backoffice/tive-cards', { status, page, size: DEFAULT_PAGE_SIZE }),
    placeholderData: (previous) => previous,
  });
}

export function useTiveReview(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: tiveKeys.review(id ?? ''),
    queryFn: () => client.get<TiveReview>('/backoffice/tive-cards/' + seg(id ?? '')),
    enabled: Boolean(id),
  });
}

export function useTiveFile(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['backoffice', 'tive-cards', 'file', id ?? ''],
    queryFn: () => client.get<TiveFile>('/backoffice/tive-cards/' + seg(id ?? '') + '/file'),
    enabled: Boolean(id),
    staleTime: 60_000,
  });
}

export function useCheckTive() {
  const client = useApiClient();
  return useMutation({
    mutationFn: ({ id, data }: { id: Uuid; data: TiveData }) =>
      client.post<TivePreview>('/backoffice/tive-cards/' + seg(id) + '/check', { data }),
  });
}

export function useConfirmTive() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, data, note }: { id: Uuid; data: TiveData; note?: string }) =>
      client.post<TiveReview>('/backoffice/tive-cards/' + seg(id) + '/confirm', { data, note: note || null }),
    onSuccess: (review) => {
      queryClient.setQueryData(tiveKeys.review(review.card.id), review);
      void queryClient.invalidateQueries({ queryKey: ['backoffice', 'tive-cards'] });
    },
  });
}

export function useRejectTive() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, note }: { id: Uuid; note: string }) =>
      client.post<TiveReview>('/backoffice/tive-cards/' + seg(id) + '/reject', { note }),
    onSuccess: (review) => {
      queryClient.setQueryData(tiveKeys.review(review.card.id), review);
      void queryClient.invalidateQueries({ queryKey: ['backoffice', 'tive-cards'] });
    },
  });
}
