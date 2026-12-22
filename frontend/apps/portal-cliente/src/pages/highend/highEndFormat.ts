import type { HighEndBadge, ListingSummary } from '@motoria/api';

/** «₡24 M» para montos en colones de un millón o más; si no, null (se usa el precio completo). */
export function compactMillions(amount: number | null | undefined, currency: string | null | undefined, locale: string) {
  if (typeof amount !== 'number' || currency === 'USD' || amount < 1_000_000) return null;
  const millions = new Intl.NumberFormat(locale, { maximumFractionDigits: 1 }).format(amount / 1_000_000);
  return '₡' + millions + ' M';
}

/** Hasta tres etiquetas de la tarjeta: la primera dorada (la más distintiva). */
export function cardChips(listing: ListingSummary, badge: HighEndBadge | undefined): string[] {
  const chips: string[] = [];
  if (typeof listing.mileage === 'number' && listing.mileage < 30000) chips.push('lowMileage');
  if (listing.trustLevel === 'REGISTRY_VERIFIED') chips.push('registryVerified');
  if (badge?.verifiedBuyersOnly) chips.push('verifiedBuyers');
  if (listing.sellerKind === 'DEALER') chips.push(listing.stock === 'NEW' ? 'newCar' : 'dealer');
  if (listing.negotiable) chips.push('negotiable');
  return chips.slice(0, 3);
}

/** El precio público es null cuando el vendedor eligió «Precio a consultar». */
export function hasPublicPrice(price: number | null | undefined): price is number {
  return typeof price === 'number';
}
