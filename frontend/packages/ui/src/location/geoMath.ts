// Calculos de cercania del portal (add-ubicacion-cercania). Iguales a GeoPoint del backend: haversine con el radio
// medio de la Tierra; solo sirven para el rotulo «a ~12 km» y para ordenar listas cortas (tiendas, talleres).

/** Radio medio de la Tierra (IUGG), en km; el mismo de GeoPoint.EARTH_RADIUS_KM. */
export const EARTH_RADIUS_KM = 6371.0088;

export interface LatLng {
  latitude: number;
  longitude: number;
}

/** Distancia en km sobre la superficie (formula de haversine). */
export function haversineKm(a: LatLng, b: LatLng): number {
  const toRadians = (degrees: number) => (degrees * Math.PI) / 180;
  const deltaPhi = toRadians(b.latitude - a.latitude);
  const deltaLambda = toRadians(b.longitude - a.longitude);
  const h =
    Math.sin(deltaPhi / 2) ** 2 +
    Math.cos(toRadians(a.latitude)) * Math.cos(toRadians(b.latitude)) * Math.sin(deltaLambda / 2) ** 2;
  return 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1, Math.sqrt(h)));
}

/** Kilometros para el rotulo: enteros; null si falta alguno de los dos puntos. */
export function roundedDistanceKm(from: LatLng | null | undefined, to: LatLng | null | undefined): number | null {
  if (!from || !to) return null;
  return Math.round(haversineKm(from, to));
}

/**
 * Ordena por cercania a {@code origin} (copia; estable). Los elementos sin punto van al final, en su orden. Sin origen
 * devuelve la lista tal cual: sirve para talleres aliados, puntos seguros y tiendas del marketplace.
 */
export function sortByDistance<T>(items: readonly T[], origin: LatLng | null | undefined, pointOf: (item: T) => LatLng | null | undefined): T[] {
  if (!origin) return [...items];
  return items
    .map((item, index) => {
      const point = pointOf(item);
      return { item, index, distance: point ? haversineKm(origin, point) : Number.POSITIVE_INFINITY };
    })
    .sort((a, b) => a.distance - b.distance || a.index - b.index)
    .map((entry) => entry.item);
}
