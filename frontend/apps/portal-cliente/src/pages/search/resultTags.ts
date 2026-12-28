import { hasRecentPriceDrop, isTrustSealActive, type ListingSummary } from '@motoria/api';

// Etiquetas de la tarjeta compacta de la busqueda, en orden de prioridad. Solo con datos que ya trae la API del
// listado: «Precio justo» no esta en el resumen (se calcula por anuncio) y por eso solo aparece en el panel.

export const NEW_LISTING_DAYS = 7;

export type ResultTagKind = 'new' | 'priceDrop' | 'seal' | 'inspected';

export interface ResultTag {
  kind: ResultTagKind;
  /** Rebaja en la moneda del anuncio (solo priceDrop). */
  amount?: number;
}

type TagSource = Pick<
  ListingSummary,
  'publishedAt' | 'price' | 'previousPrice' | 'priceDroppedAt' | 'trustSeal' | 'certificationLevel'
>;

export function isNewListing(publishedAt: string | null | undefined, now: Date = new Date()): boolean {
  if (!publishedAt) return false;
  const at = Date.parse(publishedAt);
  if (!Number.isFinite(at)) return false;
  const days = (now.getTime() - at) / 86_400_000;
  return days >= 0 && days <= NEW_LISTING_DAYS;
}

export function resultTags(listing: TagSource, now: Date = new Date()): ResultTag[] {
  const tags: ResultTag[] = [];
  if (isNewListing(listing.publishedAt, now)) tags.push({ kind: 'new' });
  if (hasRecentPriceDrop(listing, now) && typeof listing.previousPrice === 'number') {
    tags.push({ kind: 'priceDrop', amount: listing.previousPrice - listing.price });
  }
  if (isTrustSealActive(listing.trustSeal, now)) tags.push({ kind: 'seal' });
  else if (listing.certificationLevel) tags.push({ kind: 'inspected' });
  return tags;
}

/** Dias completos desde la publicacion (0 = hoy); null sin fecha. */
export function daysSincePublished(publishedAt: string | null | undefined, now: Date = new Date()): number | null {
  if (!publishedAt) return null;
  const at = Date.parse(publishedAt);
  if (!Number.isFinite(at)) return null;
  return Math.max(0, Math.floor((now.getTime() - at) / 86_400_000));
}
