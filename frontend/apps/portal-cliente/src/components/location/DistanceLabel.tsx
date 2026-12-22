import { useTranslation } from 'react-i18next';
import type { ListingPlace } from '@motoria/api';
import { roundedDistanceKm, useBuyerLocation } from '@motoria/ui';

/**
 * Kilómetros aproximados entre el lugar del comprador y el del anuncio (ambos son puntos de referencia de cantón o
 * distrito, así que la cifra es orientativa); null sin alguno de los dos.
 */
export function useDistanceKm(place: Pick<ListingPlace, 'latitude' | 'longitude'> | null | undefined): number | null {
  const { location } = useBuyerLocation();
  return roundedDistanceKm(location, place);
}

/** Texto «a ~12 km» (o «a menos de 1 km»); null sin ubicación del comprador o del anuncio. */
export function useDistanceText(place: Pick<ListingPlace, 'latitude' | 'longitude'> | null | undefined): string | null {
  const { t } = useTranslation();
  const km = useDistanceKm(place);
  if (km === null) return null;
  return km < 1 ? t('location.distanceUnder1') : t('location.distance', { km });
}

/** «Escazú · a ~3 km»: el cantón (o distrito) del anuncio y la distancia; cae a la provincia sin cantón. */
export function useListingPlaceText(listing: {
  place?: ListingPlace | null;
  province?: string | null;
}): string | null {
  const { t } = useTranslation();
  const distance = useDistanceText(listing.place);
  const name = listing.place
    ? listing.place.districtName
      ? listing.place.districtName + ', ' + listing.place.cantonName
      : listing.place.cantonName
    : listing.province
      ? t('province.' + listing.province)
      : null;
  if (!name) return null;
  return distance ? name + ' · ' + distance : name;
}

/** Píldora con la distancia («a ~12 km»): anuncios, talleres aliados y, más adelante, tiendas. */
export function DistanceLabel({ place }: { place: Pick<ListingPlace, 'latitude' | 'longitude'> | null | undefined }) {
  const text = useDistanceText(place);
  if (!text) return null;
  return (
    <span className="m-distance">
      <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" aria-hidden="true">
        <path d="M12 21s-7-6.2-7-11a7 7 0 0114 0c0 4.8-7 11-7 11z" />
        <circle cx="12" cy="10" r="2.5" />
      </svg>
      {text}
    </span>
  );
}
