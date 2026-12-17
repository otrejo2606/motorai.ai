/** Resultado de "Usar mi ubicacion" en el registro de aliados; cada estado tiene su mensaje en partnerApply.location. */
export type LocationLookupState = 'idle' | 'locating' | 'located' | 'unsupported' | 'denied' | 'unavailable' | 'timeout';

/** Espera maxima de la ubicacion del navegador antes de pedir que la escriba a mano. */
export const LOCATION_TIMEOUT_MS = 15000;

/**
 * Traduce el codigo de GeolocationPositionError (1 permiso denegado, 2 posicion no disponible, 3 tiempo agotado) al
 * estado que se muestra. Codigos desconocidos cuentan como "no disponible".
 */
export function locationErrorState(code: number): LocationLookupState {
  if (code === 1) return 'denied';
  if (code === 3) return 'timeout';
  return 'unavailable';
}
