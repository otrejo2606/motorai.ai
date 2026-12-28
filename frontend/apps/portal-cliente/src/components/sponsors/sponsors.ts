// Espacios de patrocinantes (columna derecha de la busqueda y tarjetas intercaladas en la cuadricula). Por ahora solo
// hay contenido FICTICIO de demostracion, sin marcas reales; se encienden con VITE_SPONSORS_ENABLED=true.

export type SponsorKey = 'workshop' | 'bank' | 'agency';

export interface Sponsor {
  key: SponsorKey;
  /** Ruta interna del portal a la que lleva el boton. */
  to: string;
}

export const DEMO_SPONSORS: readonly Sponsor[] = [
  { key: 'workshop', to: '/verificar' },
  { key: 'bank', to: '/credit/profile' },
  { key: 'agency', to: '/agencias' },
];

/** Cada cuantos resultados se intercala una tarjeta patrocinada en la cuadricula. */
export const SPONSOR_EVERY = 8;

/**
 * Posiciones (indices de resultado tras los que va una tarjeta) y que patrocinante va en cada una. Nunca al final de
 * la lista ni con menos de `every` resultados antes.
 */
export function sponsorSlots(count: number, every: number = SPONSOR_EVERY, sponsors: readonly Sponsor[] = DEMO_SPONSORS) {
  const slots = new Map<number, Sponsor>();
  if (every <= 0 || sponsors.length === 0) return slots;
  let n = 0;
  for (let after = every - 1; after < count - 1; after += every) {
    slots.set(after, sponsors[n % sponsors.length]);
    n += 1;
  }
  return slots;
}
