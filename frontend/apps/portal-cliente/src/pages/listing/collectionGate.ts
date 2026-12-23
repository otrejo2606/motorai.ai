import { useEffect, useState } from 'react';

// La ficha de un anuncio tiene dos diseños: el estándar y el de colección (CollectionListingView). Cuál toca lo dice
// la consulta complementaria de gama alta, que puede tardar o fallar. Antes la ficha completa esperaba a esa consulta
// (hasta el tiempo máximo del cliente API, 60 s); ahora:
//  - si el vehículo no puede ser de colección por su edad, la ficha estándar se pinta con los datos esenciales y lo
//    de gama alta llega después (carga progresiva);
//  - si puede serlo, se espera un máximo acotado con el esqueleto a la vista, para no pintar el diseño estándar y
//    cambiarlo enseguida por el de colección (parpadeo de diseño). Si la consulta falla o no llega a tiempo, se
//    muestra la ficha estándar; si llega tarde y es de colección, se cambia entonces.

/**
 * Edad mínima que la configuración del backend admite para «colección» (HighEndRequests.Rules: @Min(10)). El valor
 * vigente puede ser mayor, pero nunca menor: por debajo de esta edad un anuncio no puede ser de colección.
 */
export const COLLECTION_MIN_AGE_FLOOR = 10;

/** Espera máxima por la consulta de gama alta antes de pintar la ficha estándar de un posible vehículo de colección. */
export const HIGH_END_WAIT_MS = 2500;

/** Si el anuncio puede ser de colección con lo que ya se sabe (año modelo). Sin año no se puede descartar. */
export function mayBeCollection(modelYear: number | null | undefined, now: Date = new Date()): boolean {
  if (typeof modelYear !== 'number') return true;
  return now.getFullYear() - modelYear >= COLLECTION_MIN_AGE_FLOOR;
}

/**
 * true mientras conviene seguir con el esqueleto: la ficha ya cargó, la consulta de gama alta sigue en curso, el
 * vehículo puede ser de colección y no se agotó la espera (contada desde que se abrió esta ficha).
 */
export function useAwaitingCollection(
  listingId: string | undefined,
  modelYear: number | null | undefined,
  listingLoaded: boolean,
  highEndLoading: boolean,
): boolean {
  const [expiredFor, setExpiredFor] = useState<string | null>(null);
  useEffect(() => {
    if (!listingId) return undefined;
    const timer = window.setTimeout(() => setExpiredFor(listingId), HIGH_END_WAIT_MS);
    return () => window.clearTimeout(timer);
  }, [listingId]);
  return listingLoaded && highEndLoading && expiredFor !== listingId && mayBeCollection(modelYear);
}
