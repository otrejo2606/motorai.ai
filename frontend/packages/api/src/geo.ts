import { useQuery } from '@tanstack/react-query';
import type { ApiClient } from './client';
import { useApiClient } from './context';
import type { Province } from './types';

// Ubicacion del comprador y cercania (add-ubicacion-cercania). Cantones y distritos de Costa Rica con un punto de
// referencia APROXIMADO (cabecera o centroide; fuente y licencia en backend/src/main/resources/geo/ATTRIBUTION.md).
// Nunca se envia ni se guarda la posicion exacta de nadie: el portal redondea a ~1 km antes de llamar a /geo/nearest y
// en la cuenta solo se guarda el canton y el distrito.

export interface GeoDistrict {
  /** Codigo oficial de 5 digitos (10201). */
  code: string;
  name: string;
  latitude: number;
  longitude: number;
}

export interface GeoCanton {
  /** Codigo oficial de 3 digitos: provincia y canton (102 = Escazu). */
  code: string;
  province: Province;
  name: string;
  latitude: number;
  longitude: number;
  /** Distritos con punto de referencia conocido; puede estar vacio. */
  districts: GeoDistrict[];
}

export interface GeoPlaces {
  cantons: GeoCanton[];
}

/** Un lugar: canton (campos de distrito nulos) o distrito con su canton. */
export interface GeoPlace {
  province: Province;
  cantonCode: string;
  cantonName: string;
  districtCode: string | null;
  districtName: string | null;
  latitude: number;
  longitude: number;
}

/** Decimales de las coordenadas que salen del navegador: 0,01 grados son ~1,1 km. */
export const COARSE_DECIMALS = 2;

/** Redondea una coordenada a ~1 km (COARSE_DECIMALS). */
export function coarseCoordinate(value: number): number {
  const factor = 10 ** COARSE_DECIMALS;
  return Math.round(value * factor) / factor;
}

export const geoApi = (client: ApiClient) => ({
  places: () => client.get<GeoPlaces>('/geo/places'),
  /** Lugar mas cercano a un punto; el punto se redondea a ~1 km aqui mismo, antes de salir del navegador. */
  nearest: (latitude: number, longitude: number) =>
    client.get<GeoPlace>('/geo/nearest', { lat: coarseCoordinate(latitude), lng: coarseCoordinate(longitude) }),
  /** Ubicacion guardada en la cuenta; undefined si no hay (204). */
  myLocation: () => client.get<GeoPlace | undefined>('/me/location'),
  saveMyLocation: (cantonCode: string, districtCode: string | null) =>
    client.put<GeoPlace>('/me/location', { cantonCode, districtCode }),
  deleteMyLocation: () => client.delete<void>('/me/location'),
});

export type GeoApi = ReturnType<typeof geoApi>;

/** Cantones y distritos (datos de referencia, se guardan en cache todo el dia). */
export function useGeoPlaces(enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['geo', 'places'] as const,
    queryFn: () => geoApi(client).places(),
    staleTime: 24 * 60 * 60 * 1000,
    gcTime: 24 * 60 * 60 * 1000,
    enabled,
  });
}
