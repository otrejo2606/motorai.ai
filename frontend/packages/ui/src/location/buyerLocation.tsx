import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { geoApi, useApiClient, type GeoPlace, type Province } from '@motoria/api';
import type { LatLng } from './geoMath';

/**
 * Ubicacion del comprador («Cerca de: Escazú, San José»), add-ubicacion-cercania.
 *
 * Que guarda: SOLO el canton y, si se eligio, el distrito, con el punto de referencia publico de ese lugar (cabecera o
 * centroide de la tabla geo). Nunca la posicion del GPS ni una direccion: la geolocalizacion del navegador se usa una
 * vez, con permiso, para encontrar el canton mas cercano y se descarta.
 * Donde: en localStorage (clave {@link BUYER_LOCATION_STORAGE_KEY}) y, con sesion, en la cuenta (PUT /me/location, solo
 * los codigos). Al iniciar sesion: si el navegador ya tiene una ubicacion se sube; si no, se toma la de la cuenta.
 * Borrar: {@link BuyerLocationContextValue.clearLocation} la quita del navegador y de la cuenta.
 *
 * Uso desde otros modulos (busqueda, inicio, talleres, marketplace de accesorios):
 *
 *   const { location } = useBuyerLocation();
 *   const tiendas = sortByDistance(stores, location, (store) => store.point);
 *   const km = roundedDistanceKm(location, listing.place);
 *
 * Sin proveedor (pruebas, backoffice) useBuyerLocation devuelve location null y funciones que no hacen nada.
 */
export interface BuyerLocation extends LatLng {
  province: Province;
  cantonCode: string;
  cantonName: string;
  districtCode: string | null;
  districtName: string | null;
  /** Como se eligio: con la ubicacion del navegador o a mano. */
  source: 'BROWSER' | 'MANUAL';
}

export const BUYER_LOCATION_STORAGE_KEY = 'motoria.buyerLocation';

export interface BuyerLocationContextValue {
  location: BuyerLocation | null;
  /** Codigo mas preciso (distrito o canton), el que va en la URL de la busqueda (near). */
  code: string | null;
  /** Hay sesion: la ubicacion tambien se guarda en la cuenta. */
  signedIn: boolean;
  setLocation: (place: GeoPlace, source: BuyerLocation['source']) => void;
  clearLocation: () => void;
}

const NO_LOCATION: BuyerLocationContextValue = {
  location: null,
  code: null,
  signedIn: false,
  setLocation: () => undefined,
  clearLocation: () => undefined,
};

const BuyerLocationContext = createContext<BuyerLocationContextValue>(NO_LOCATION);

export function useBuyerLocation(): BuyerLocationContextValue {
  return useContext(BuyerLocationContext);
}

/** Codigo mas preciso de una ubicacion: el del distrito si hay, si no el del canton. */
export function locationCode(location: Pick<BuyerLocation, 'cantonCode' | 'districtCode'> | null | undefined): string | null {
  if (!location) return null;
  return location.districtCode ?? location.cantonCode;
}

/** «Escazú, San José» o «San Rafael, Escazú»: el lugar mas preciso y su contenedor. */
export function locationLabel(location: Pick<BuyerLocation, 'cantonName' | 'districtName'>, provinceName: string): string {
  return location.districtName ? location.districtName + ', ' + location.cantonName : location.cantonName + ', ' + provinceName;
}

const CODE = /^[1-7]\d{2}$/;
const DISTRICT_CODE = /^[1-7]\d{4}$/;

function isLocation(value: unknown): value is BuyerLocation {
  if (typeof value !== 'object' || value === null) return false;
  const v = value as Record<string, unknown>;
  return (
    typeof v.cantonCode === 'string' &&
    CODE.test(v.cantonCode) &&
    (v.districtCode === null || (typeof v.districtCode === 'string' && DISTRICT_CODE.test(v.districtCode))) &&
    typeof v.cantonName === 'string' &&
    typeof v.province === 'string' &&
    typeof v.latitude === 'number' &&
    typeof v.longitude === 'number' &&
    Number.isFinite(v.latitude) &&
    Number.isFinite(v.longitude) &&
    (v.source === 'BROWSER' || v.source === 'MANUAL')
  );
}

export function readStoredLocation(): BuyerLocation | null {
  try {
    const raw = window.localStorage.getItem(BUYER_LOCATION_STORAGE_KEY);
    if (!raw) return null;
    const parsed: unknown = JSON.parse(raw);
    return isLocation(parsed) ? { ...parsed, districtName: parsed.districtName ?? null } : null;
  } catch {
    return null;
  }
}

function storeLocation(location: BuyerLocation | null): void {
  try {
    if (location) window.localStorage.setItem(BUYER_LOCATION_STORAGE_KEY, JSON.stringify(location));
    else window.localStorage.removeItem(BUYER_LOCATION_STORAGE_KEY);
  } catch {
    // Sin almacenamiento (modo privado estricto): la ubicacion vale solo mientras la pagina este abierta.
  }
}

export function toBuyerLocation(place: GeoPlace, source: BuyerLocation['source']): BuyerLocation {
  return {
    province: place.province,
    cantonCode: place.cantonCode,
    cantonName: place.cantonName,
    districtCode: place.districtCode,
    districtName: place.districtName,
    latitude: place.latitude,
    longitude: place.longitude,
    source,
  };
}

export interface BuyerLocationProviderProps {
  /** Hay sesion: la ubicacion se sincroniza con la cuenta (solo canton y distrito). */
  signedIn: boolean;
  children: ReactNode;
}

export function BuyerLocationProvider({ signedIn, children }: BuyerLocationProviderProps) {
  const client = useApiClient();
  const api = useMemo(() => geoApi(client), [client]);
  const [location, setLocationState] = useState<BuyerLocation | null>(() => readStoredLocation());
  const latest = useRef(location);
  latest.current = location;

  // Otra pestaña cambio o borro la ubicacion: esta la sigue.
  useEffect(() => {
    const onStorage = (event: StorageEvent) => {
      if (event.key === BUYER_LOCATION_STORAGE_KEY) setLocationState(readStoredLocation());
    };
    window.addEventListener('storage', onStorage);
    return () => window.removeEventListener('storage', onStorage);
  }, []);

  // Al iniciar sesion: el navegador manda si ya tiene una ubicacion; si no, se adopta la de la cuenta.
  useEffect(() => {
    if (!signedIn) return;
    let cancelled = false;
    const local = latest.current;
    const sync = local
      ? api.saveMyLocation(local.cantonCode, local.districtCode).then(() => undefined)
      : api.myLocation().then((saved) => {
          if (!cancelled && saved && !latest.current) {
            const next = toBuyerLocation(saved, 'MANUAL');
            storeLocation(next);
            setLocationState(next);
          }
        });
    sync.catch(() => undefined);
    return () => {
      cancelled = true;
    };
  }, [signedIn, api]);

  const setLocation = useCallback(
    (place: GeoPlace, source: BuyerLocation['source']) => {
      const next = toBuyerLocation(place, source);
      storeLocation(next);
      setLocationState(next);
      if (signedIn) api.saveMyLocation(next.cantonCode, next.districtCode).catch(() => undefined);
    },
    [api, signedIn],
  );

  const clearLocation = useCallback(() => {
    storeLocation(null);
    setLocationState(null);
    if (signedIn) api.deleteMyLocation().catch(() => undefined);
  }, [api, signedIn]);

  const value = useMemo<BuyerLocationContextValue>(
    () => ({ location, code: locationCode(location), signedIn, setLocation, clearLocation }),
    [location, signedIn, setLocation, clearLocation],
  );
  return <BuyerLocationContext.Provider value={value}>{children}</BuyerLocationContext.Provider>;
}

/** Errores de la geolocalizacion del navegador, para un mensaje claro y la opcion manual. */
export type BrowserPositionError = 'UNSUPPORTED' | 'DENIED' | 'UNAVAILABLE' | 'TIMEOUT';

export const BROWSER_POSITION_TIMEOUT_MS = 15000;

/**
 * Pide la posicion al navegador UNA vez (el navegador la obtiene por GPS, Wi-Fi o red, solo con el permiso de la
 * persona). Sin seguimiento: nunca watchPosition. Precision baja: basta para el canton y gasta menos bateria.
 */
export function requestBrowserPosition(): Promise<LatLng> {
  return new Promise((resolve, reject: (reason: BrowserPositionError) => void) => {
    if (typeof navigator === 'undefined' || !navigator.geolocation) {
      reject('UNSUPPORTED');
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (position) => resolve({ latitude: position.coords.latitude, longitude: position.coords.longitude }),
      (error) => reject(error.code === 1 ? 'DENIED' : error.code === 3 ? 'TIMEOUT' : 'UNAVAILABLE'),
      { enableHighAccuracy: false, timeout: BROWSER_POSITION_TIMEOUT_MS, maximumAge: 10 * 60 * 1000 },
    );
  });
}
