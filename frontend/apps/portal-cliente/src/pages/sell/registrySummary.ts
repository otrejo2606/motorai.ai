import type { ListingDetail, VehicleAttributeView } from '@motoria/api';

/** Resultado del registro tal como lo ve el vendedor en «Verificar y enviar»: un solo estado. */
export type RegistryState = 'verified' | 'differences' | 'inReview' | 'rejected' | 'pending';

export interface RegistryDifference {
  field: 'brand' | 'year';
  declared: string;
  registry: string;
}

function fromRegistry(attribute: VehicleAttributeView): boolean {
  return attribute.source === 'REGISTRY_AGREEMENT' || attribute.source === 'REGISTRY_DOCUMENT' || attribute.source === 'ANALYST';
}

function normalize(value: string): string {
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^a-zA-Z0-9]/g, '')
    .toUpperCase();
}

/**
 * Diferencias entre lo que el vendedor declaro (marca y año del anuncio) y lo que dice el registro. Solo compara
 * cuando el anuncio trae los dos valores; el nombre de marca se compara sin tildes, espacios ni guiones, y se acepta
 * que uno contenga al otro («MERCEDES» y «Mercedes-Benz»).
 */
export function registryDifferences(listing: Pick<ListingDetail, 'brand' | 'modelYear' | 'vehicle'>): RegistryDifference[] {
  const vehicle = listing.vehicle;
  if (!vehicle || vehicle.registryDataVisible === false) return [];
  const registry = (key: string) => vehicle.attributes.find((attribute) => attribute.key === key && fromRegistry(attribute))?.value;
  const differences: RegistryDifference[] = [];
  const brand = registry('BRAND');
  if (brand && listing.brand) {
    const a = normalize(brand);
    const b = normalize(listing.brand);
    if (a !== '' && b !== '' && !a.includes(b) && !b.includes(a)) {
      differences.push({ field: 'brand', declared: listing.brand, registry: brand });
    }
  }
  const year = registry('YEAR');
  if (year && listing.modelYear !== null && listing.modelYear !== undefined && /^\d{4}$/.test(year.trim())) {
    if (Number(year.trim()) !== listing.modelYear) {
      differences.push({ field: 'year', declared: String(listing.modelYear), registry: year.trim() });
    }
  }
  return differences;
}

export function registryState(listing: Pick<ListingDetail, 'brand' | 'modelYear' | 'vehicle'>): RegistryState {
  const vehicle = listing.vehicle;
  if (!vehicle) return 'pending';
  if (vehicle.status === 'REGISTRY_IN_REVIEW') return 'inReview';
  if (vehicle.status === 'REGISTRY_REJECTED') return 'rejected';
  if (vehicle.status !== 'REGISTRY_VERIFIED' || vehicle.registryDataVisible === false) return 'pending';
  return registryDifferences(listing).length > 0 || vehicle.transferBlocked ? 'differences' : 'verified';
}
