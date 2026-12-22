import type { HealthyMileage } from './vehicleReport';

/**
 * «Qué está verificado» de un anuncio: UNA sola función de estado para la ficha, el panel de la búsqueda y el
 * comparador, de modo que no se contradigan. Cada punto queda en uno de tres estados y con un código de detalle que
 * la interfaz traduce (`listingChecks.detail.CODIGO`). No calcula nada nuevo: solo ordena lo que la API ya entrega.
 */
export type ListingCheckState = 'VERIFIED' | 'PENDING' | 'NOT_APPLICABLE';

export const LISTING_CHECK_KEYS = ['registry', 'sellerIdentity', 'inspection', 'technicalReview', 'mileage'] as const;
export type ListingCheckKey = (typeof LISTING_CHECK_KEYS)[number];

export type ListingCheckDetail =
  | 'REGISTRY_CHECKED'
  | 'REGISTRY_BLOCKED'
  | 'REGISTRY_PENDING'
  | 'IDENTITY_REQUIRED_TO_PUBLISH'
  | 'IDENTITY_PENDING'
  | 'INSPECTION_CERTIFIED'
  | 'INSPECTION_PENDING'
  | 'CARD_CONFIRMED'
  | 'CARD_PENDING'
  | 'CARD_NEW_VEHICLE'
  | 'MILEAGE_MATCHES_CARD'
  | 'MILEAGE_TO_VERIFY'
  | 'MILEAGE_EXPLAINED'
  | 'MILEAGE_DECLARED'
  | 'MILEAGE_NOT_DECLARED'
  | 'MILEAGE_NEW_VEHICLE';

export interface ListingCheck {
  key: ListingCheckKey;
  state: ListingCheckState;
  detail: ListingCheckDetail;
  /** Fecha del dato (consulta al Registro, vencimiento del certificado, revisión técnica) cuando la hay. */
  date: string | null;
  /** Nivel del certificado, solo en `inspection` verificada. */
  level?: string | null;
}

/** Lo mínimo que necesita la función: lo traen tanto la ficha como la tarjeta del comparador. */
export interface ListingChecksInput {
  trustLevel: string | null | undefined;
  registryCheckedAt?: string | null;
  transferBlocked?: boolean;
  /** Publicado alguna vez: Motoria exige identidad verificada para publicar. */
  published: boolean;
  certificationLevel?: string | null;
  certificationValidUntil?: string | null;
  /** NEW: la revisión técnica y la comparación de kilometraje no aplican a un vehículo nuevo de agencia. */
  stock?: string | null;
  mileage: number | null | undefined;
  /** Kilometraje frente a la tarjeta de revisión técnica y al historial; undefined mientras carga o si no hay. */
  healthy?: HealthyMileage | null;
  /** El analista aceptó la explicación del vendedor sobre la diferencia de kilometraje. */
  mileageExplained?: boolean;
}

/** true si hay algo del kilometraje que una persona debe mirar (misma regla que el chip «por verificar»). */
export function mileageNeedsReview(healthy: HealthyMileage | null | undefined): boolean {
  if (!healthy) return false;
  const review = healthy.review ?? null;
  return (
    Boolean(healthy.verify) ||
    (review !== null && review.confirmed && (review.status === 'DECLARED_BELOW_REVIEW' || review.previousHigher))
  );
}

export function listingChecks(input: ListingChecksInput): ListingCheck[] {
  const isNew = input.stock === 'NEW';
  const review = input.healthy?.review ?? null;
  const cardConfirmed = review !== null && review.confirmed && review.status !== 'NO_CARD';
  const checks: ListingCheck[] = [];

  if (input.transferBlocked) {
    checks.push({ key: 'registry', state: 'PENDING', detail: 'REGISTRY_BLOCKED', date: input.registryCheckedAt ?? null });
  } else if (input.trustLevel === 'REGISTRY_VERIFIED') {
    checks.push({ key: 'registry', state: 'VERIFIED', detail: 'REGISTRY_CHECKED', date: input.registryCheckedAt ?? null });
  } else {
    checks.push({ key: 'registry', state: 'PENDING', detail: 'REGISTRY_PENDING', date: null });
  }

  checks.push(
    input.published
      ? { key: 'sellerIdentity', state: 'VERIFIED', detail: 'IDENTITY_REQUIRED_TO_PUBLISH', date: null }
      : { key: 'sellerIdentity', state: 'PENDING', detail: 'IDENTITY_PENDING', date: null },
  );

  checks.push(
    input.certificationLevel
      ? {
          key: 'inspection',
          state: 'VERIFIED',
          detail: 'INSPECTION_CERTIFIED',
          date: input.certificationValidUntil ?? null,
          level: input.certificationLevel,
        }
      : { key: 'inspection', state: 'PENDING', detail: 'INSPECTION_PENDING', date: null },
  );

  if (isNew) {
    checks.push({ key: 'technicalReview', state: 'NOT_APPLICABLE', detail: 'CARD_NEW_VEHICLE', date: null });
    checks.push({ key: 'mileage', state: 'NOT_APPLICABLE', detail: 'MILEAGE_NEW_VEHICLE', date: null });
    return checks;
  }

  checks.push(
    cardConfirmed
      ? { key: 'technicalReview', state: 'VERIFIED', detail: 'CARD_CONFIRMED', date: review?.inspectionDate ?? null }
      : { key: 'technicalReview', state: 'PENDING', detail: 'CARD_PENDING', date: null },
  );

  if (input.mileage === null || input.mileage === undefined) {
    checks.push({ key: 'mileage', state: 'PENDING', detail: 'MILEAGE_NOT_DECLARED', date: null });
  } else if (mileageNeedsReview(input.healthy)) {
    checks.push({
      key: 'mileage',
      state: 'PENDING',
      detail: input.mileageExplained ? 'MILEAGE_EXPLAINED' : 'MILEAGE_TO_VERIFY',
      date: null,
    });
  } else if (cardConfirmed && review?.status === 'CONSISTENT') {
    checks.push({ key: 'mileage', state: 'VERIFIED', detail: 'MILEAGE_MATCHES_CARD', date: review.inspectionDate ?? null });
  } else {
    checks.push({ key: 'mileage', state: 'PENDING', detail: 'MILEAGE_DECLARED', date: null });
  }
  return checks;
}
