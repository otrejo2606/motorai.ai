/**
 * Orden público de las fotos de un anuncio. El backend entrega las fotos de la ficha ordenadas por el nombre de la
 * toma, y así la portada resultaba ser «Tablero y odómetro». La galería empieza por el frente, igual que la portada de las
 * tarjetas y las vistas previas del backend (toma FRONT), y sigue con las esquinas delanteras, el resto del exterior,
 * el interior y al final los detalles (tablero, motor, llantas, VIN).
 */
export const PUBLIC_PHOTO_ORDER: readonly string[] = [
  'FRONT',
  'FRONT_LEFT',
  'FRONT_RIGHT',
  'LEFT',
  'RIGHT',
  'REAR',
  'REAR_LEFT',
  'REAR_RIGHT',
  'INTERIOR_FRONT',
  'INTERIOR_REAR',
  'DASHBOARD_ODOMETER',
  'ENGINE',
  'TIRES',
  'VIN',
];

function position(slot: string): number {
  const index = PUBLIC_PHOTO_ORDER.indexOf(slot);
  return index < 0 ? PUBLIC_PHOTO_ORDER.length : index;
}

/** Copia ordenada (estable): las tomas desconocidas van al final en el orden en que llegaron. */
export function sortPhotosForGallery<T extends { slot: string }>(photos: readonly T[]): T[] {
  return photos
    .map((photo, index) => ({ photo, index }))
    .sort((a, b) => position(a.photo.slot) - position(b.photo.slot) || a.index - b.index)
    .map((entry) => entry.photo);
}
