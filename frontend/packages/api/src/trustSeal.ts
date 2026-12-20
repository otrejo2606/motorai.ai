import { useMutation, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import type { ListingTrustSeal, TrustSealReview, TrustSealStatus, Uuid } from './types';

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
 * REGISTRY_* encumbrance. Un codigo desconocido usa la etiqueta generica.
 */
export function trustSealCodeKey(code: string): string {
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

/** Tono del estado en el backoffice. */
export function trustSealTone(status: TrustSealStatus): 'success' | 'warning' | 'error' | 'neutral' {
  switch (status) {
    case 'ACTIVE':
      return 'success';
    case 'EXPIRED':
      return 'warning';
    case 'BLOCKED':
      return 'error';
    default:
      return 'neutral';
  }
}

/** Backoffice: vuelve a leer la evidencia del sello ahora, sin esperar la tarea programada. */
export function useRefreshTrustSeal() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (listingId: Uuid) =>
      client.post<ListingTrustSeal>('/backoffice/listings/' + seg(listingId) + '/trust-seal/refresh'),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['listing'] }),
  });
}
