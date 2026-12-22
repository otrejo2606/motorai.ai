import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import type { ListingDetail, ListingTrustSeal, MileageReviewDecision, Page, SuspendedTrustSeal, TrustSealReview, TrustSealStatus, TrustSealSuspensionReason, Uuid } from './types';

// Sello «Motoria Trust Verified» (add-sello-trust-verified). El backend lo calcula al momento de la consulta; el
// portal vuelve a revisar la fecha para que una pagina abierta mucho tiempo no siga mostrando un sello vencido.

/** El distintivo se muestra solo si el sello esta ACTIVE y su primer vencimiento sigue en el futuro. */
export function isTrustSealActive(seal: ListingTrustSeal | null | undefined, now: Date = new Date()): boolean {
  if (!seal || seal.status !== 'ACTIVE' || !seal.validUntil) return false;
  const until = Date.parse(seal.validUntil);
  return Number.isFinite(until) && until > now.getTime();
}

/** Estado visible de una revision: vigente, vencida o pendiente. */
export type TrustSealReviewState = 'current' | 'expired' | 'missing';

export function trustSealReviewState(review: TrustSealReview | null | undefined, now: Date = new Date()): TrustSealReviewState {
  if (!review || !review.completedAt) return 'missing';
  const until = review.validUntil ? Date.parse(review.validUntil) : NaN;
  return review.current && Number.isFinite(until) && until > now.getTime() ? 'current' : 'expired';
}

/**
 * Clave de i18n de un codigo de observacion o alerta del sello: ALERT_* usa alertCode, DAMAGE_* damageSeverity y
 * REGISTRY_* encumbrance. MECHANICAL_* es el mismo codigo hallado por el taller; NEW_DAMAGE_PANEL.TIPO y
 * NEW_DAMAGE_REPORTED son danos nuevos (D7). Un codigo desconocido usa la etiqueta generica.
 */
export function trustSealCodeKey(code: string): string {
  if (code.startsWith('MECHANICAL_')) return trustSealCodeKey(code.slice('MECHANICAL_'.length));
  if (code.startsWith('NEW_DAMAGE_')) {
    return code === 'NEW_DAMAGE_REPORTED' ? 'trustSeal.code.NEW_DAMAGE_REPORTED' : 'trustSeal.code.NEW_DAMAGE';
  }
  if (code.startsWith('CHECKLIST_')) return 'trustSeal.code.CHECKLIST_FAILED';
  if (code.startsWith('OBD_')) return 'trustSeal.code.OBD_CODE';
  // add-lectura-tive-dekra: defecto muy grave de la tarjeta TIVE confirmada (MECHANICAL_TIVE_6.2).
  if (code.startsWith('TIVE_')) return 'trustSeal.code.TIVE_DEFECT';
  if (code === 'LISTING_VIN_MISMATCH' || code === 'REGISTRY_OWNER_MISMATCH') return 'trustSeal.code.' + code;
  const [prefix, ...rest] = code.split('_');
  const value = rest.join('_');
  if (!value) return 'trustSeal.code.OTHER';
  switch (prefix) {
    case 'ALERT':
      return 'alertCode.' + value;
    case 'DAMAGE':
      return 'trustSeal.damage.' + value;
    case 'REGISTRY':
      return value === 'BLOCKED' ? 'trustSeal.code.REGISTRY_BLOCKED' : 'encumbrance.' + value;
    default:
      return 'trustSeal.code.OTHER';
  }
}

/** Clave de i18n de un motivo de suspension: el motivo o MECHANICAL_RISK_TIVE (defecto de la tarjeta TIVE). */
export type TrustSealSuspensionKey = TrustSealSuspensionReason | 'MECHANICAL_RISK_TIVE';

/** Origen de un riesgo mecanico del sello: el taller aliado o la tarjeta TIVE de DEKRA (sin codigos, es publico). */
export type MechanicalRiskSource = 'WORKSHOP' | 'TIVE_DEKRA';

/** Origen de cada codigo MECHANICAL_*: MECHANICAL_TIVE_* viene de la tarjeta TIVE de DEKRA; el resto, del taller. */
export function mechanicalRiskSourcesOf(codes: readonly string[] | null | undefined): MechanicalRiskSource[] {
  const sources = new Set<MechanicalRiskSource>();
  for (const code of codes ?? []) {
    if (!code.startsWith('MECHANICAL_') || code === 'MECHANICAL_ALERT_VIN_MISMATCH') continue;
    sources.add(code.startsWith('MECHANICAL_TIVE_') ? 'TIVE_DEKRA' : 'WORKSHOP');
  }
  return (['WORKSHOP', 'TIVE_DEKRA'] as const).filter((source) => sources.has(source));
}

/**
 * Claves de i18n (bajo trustSeal.suspension) de los motivos de la suspension. MECHANICAL_RISK dice de donde viene:
 * MECHANICAL_RISK_TIVE cuando la tarjeta TIVE de DEKRA reporta un defecto muy grave, y ambas si tambien hay riesgo
 * del taller. Usa mechanicalRiskSources (publico) o, en su defecto, los codigos criticos (vendedor y backoffice).
 */
export function trustSealSuspensionKeys(seal: {
  suspensionReasons?: readonly TrustSealSuspensionReason[] | null;
  criticalReasons?: readonly string[] | null;
  mechanicalRiskSources?: readonly MechanicalRiskSource[] | null;
}): TrustSealSuspensionKey[] {
  const sources = seal.mechanicalRiskSources?.length ? seal.mechanicalRiskSources : mechanicalRiskSourcesOf(seal.criticalReasons);
  const keys: TrustSealSuspensionKey[] = [];
  for (const reason of seal.suspensionReasons ?? []) {
    if (reason === 'MECHANICAL_RISK' && sources.includes('TIVE_DEKRA')) {
      if (sources.includes('WORKSHOP')) keys.push(reason);
      keys.push('MECHANICAL_RISK_TIVE');
    } else {
      keys.push(reason);
    }
  }
  return keys;
}

/** Tono del estado en el backoffice. */
export function trustSealTone(status: TrustSealStatus): 'success' | 'warning' | 'error' | 'neutral' {
  switch (status) {
    case 'ACTIVE':
      return 'success';
    case 'EXPIRED':
      return 'warning';
    case 'SUSPENDED':
      return 'error';
    default:
      return 'neutral';
  }
}

/** Panel y tipo de un dano nuevo (NEW_DAMAGE_FRONT_RIGHT_DOOR.DENT), o null si el codigo no lo trae. */
export function newDamageParts(code: string): { panel: string; damageType: string } | null {
  const base = code.startsWith('MECHANICAL_') ? code.slice('MECHANICAL_'.length) : code;
  if (!base.startsWith('NEW_DAMAGE_') || base === 'NEW_DAMAGE_REPORTED') return null;
  const [panel, damageType] = base.slice('NEW_DAMAGE_'.length).split('.');
  return panel && damageType ? { panel, damageType } : null;
}

/** Backoffice: cola de revision profesional, anuncios con el sello suspendido (D7). */
export function useSuspendedTrustSeals(page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['trust-seals', 'suspended', page],
    queryFn: () => client.get<Page<SuspendedTrustSeal>>('/backoffice/listings/trust-seals/suspended', { page, size: 20 }),
  });
}

/** Backoffice: reporta un dano nuevo despues de la ultima revision (suspende el sello hasta otra inspeccion). */
export function useReportTrustSealDamage() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ listingId, note }: { listingId: Uuid; note: string }) =>
      client.post<ListingTrustSeal>('/backoffice/listings/' + seg(listingId) + '/trust-seal/damage-report', { note }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['listing'] });
      void queryClient.invalidateQueries({ queryKey: ['trust-seals'] });
    },
  });
}

/** Backoffice: levanta la suspension con una nota despues de la revision profesional. */
export function useLiftTrustSeal() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ listingId, note }: { listingId: Uuid; note: string }) =>
      client.post<ListingTrustSeal>('/backoffice/listings/' + seg(listingId) + '/trust-seal/lift', { note }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['listing'] });
      void queryClient.invalidateQueries({ queryKey: ['trust-seals'] });
    },
  });
}

/** Backoffice: vuelve a leer la evidencia del sello ahora, sin esperar la tarea programada. */
export function useRefreshTrustSeal() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (listingId: Uuid) =>
      client.post<ListingTrustSeal>('/backoffice/listings/' + seg(listingId) + '/trust-seal/refresh'),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['listing'] });
      void queryClient.invalidateQueries({ queryKey: ['trust-seals'] });
    },
  });
}

/** El vendedor explica la diferencia de kilometraje de su anuncio (solo la lee el analista). */
export function useExplainMileage() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ listingId, explanation }: { listingId: Uuid; explanation: string }) =>
      client.put<ListingDetail>('/listings/' + seg(listingId) + '/mileage-explanation', { explanation }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['listing'] });
    },
  });
}

/** Backoffice: acepta o rechaza la explicación del vendedor, o cierra la inconsistencia con una nota. */
export function useReviewMileage() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ listingId, decision, note }: { listingId: Uuid; decision: MileageReviewDecision; note: string | null }) =>
      client.post<ListingDetail>('/backoffice/listings/' + seg(listingId) + '/mileage-review', { decision, note }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['listing'] });
      void queryClient.invalidateQueries({ queryKey: ['trust-seals'] });
    },
  });
}
