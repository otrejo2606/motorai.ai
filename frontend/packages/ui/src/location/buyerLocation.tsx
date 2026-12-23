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
 * El navegador y la cuenta son dos pasos distintos: el del navegador es inmediato; el de la cuenta depende del
 * servidor. Las acciones devuelven una promesa con el resultado de la cuenta ({@link AccountSync}) y nunca lo callan:
 * si falla queda en `pendingSync` para avisar y reintentar ({@link BuyerLocationContextValue.retrySync}). Un borrado
 * de la cuenta que fallo se recuerda en el navegador (clave {@link BUYER_LOCATION_PENDING_DELETE_KEY}): al volver a
 * abrir la pagina se termina el borrado en vez de adoptar otra vez la ubicacion de la cuenta.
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
/** Marca de «falta borrar la ubicacion de la cuenta» (sin datos personales: solo '1'). */
export const BUYER_LOCATION_PENDING_DELETE_KEY = 'motoria.buyerLocation.pendingDelete';

/**
 * Resultado de una accion frente a la cuenta: `synced` = el servidor lo confirmo; `local` = no hay sesion, solo vale
 * en este navegador; `failed` = en el navegador si se aplico, pero la cuenta no lo confirmo.
 */
export type AccountSync = 'synced' | 'local' | 'failed';

/** Operacion con la cuenta que fallo y sigue pendiente. */
export type PendingLocationSync = 'SAVE' | 'DELETE';

export interface BuyerLocationContextValue {
  location: BuyerLocation | null;
  /** Codigo mas preciso (distrito o canton), el que va en la URL de la busqueda (near). */
  code: string | null;
  /** Hay sesion: la ubicacion tambien se guarda en la cuenta. */
  signedIn: boolean;
  /** La cuenta no confirmo el ultimo guardado o borrado; null si no hay nada pendiente. */
  pendingSync: PendingLocationSync | null;
  /** Guarda en el navegador de inmediato; la promesa trae el resultado de la cuenta (nunca rechaza). */
  setLocation: (place: GeoPlace, source: BuyerLocation['source']) => Promise<AccountSync>;
  /** Borra del navegador de inmediato; la promesa trae el resultado de la cuenta (nunca rechaza). */
  clearLocation: () => Promise<AccountSync>;
  /** Repite la operacion con la cuenta que quedo pendiente. */
  retrySync: () => Promise<AccountSync>;
}

const NO_LOCATION: BuyerLocationContextValue = {
  location: null,
  code: null,
  signedIn: false,
  pendingSync: null,
  setLocation: () => Promise.resolve('local'),
  clearLocation: () => Promise.resolve('local'),
  retrySync: () => Promise.resolve('local'),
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

function readPendingDelete(): boolean {
  try {
    return window.localStorage.getItem(BUYER_LOCATION_PENDING_DELETE_KEY) === '1';
  } catch {
    return false;
  }
}

function storePendingDelete(pending: boolean): void {
  try {
    if (pending) window.localStorage.setItem(BUYER_LOCATION_PENDING_DELETE_KEY, '1');
    else window.localStorage.removeItem(BUYER_LOCATION_PENDING_DELETE_KEY);
  } catch {
    // Sin almacenamiento: el pendiente vale solo mientras la pagina este abierta.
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

  const [pendingSync, setPendingSync] = useState<PendingLocationSync | null>(null);
  // Solo cuenta el resultado de la ultima operacion: una respuesta vieja no pisa el estado de una mas nueva.
  const operation = useRef(0);

  /** Lleva a la cuenta el guardado o el borrado y deja el resultado a la vista (pendingSync). */
  const syncAccount = useCallback(
    async (kind: PendingLocationSync, target: BuyerLocation | null): Promise<AccountSync> => {
      operation.current += 1;
      const mine = operation.current;
      try {
        if (kind === 'DELETE') await api.deleteMyLocation();
        else if (target) await api.saveMyLocation(target.cantonCode, target.districtCode);
        if (mine === operation.current) {
          if (kind === 'DELETE') storePendingDelete(false);
          setPendingSync(null);
        }
        return 'synced';
      } catch {
        if (mine === operation.current) setPendingSync(kind);
        return 'failed';
      }
    },
    [api],
  );

  // Al cerrar la sesion se olvida lo pendiente: es de esa cuenta y no debe aplicarse a la proxima que entre.
  const wasSignedIn = useRef(signedIn);
  useEffect(() => {
    if (wasSignedIn.current && !signedIn) {
      operation.current += 1;
      storePendingDelete(false);
      setPendingSync(null);
    }
    wasSignedIn.current = signedIn;
  }, [signedIn]);

  // Al iniciar sesion: primero se termina un borrado que quedo pendiente; si no, el navegador manda si ya tiene una
  // ubicacion; si no tiene, se adopta la de la cuenta.
  useEffect(() => {
    if (!signedIn) return;
    let cancelled = false;
    const local = latest.current;
    if (local) {
      // Hay ubicacion nueva en el navegador: reemplaza a la de la cuenta y deja sin efecto un borrado pendiente.
      storePendingDelete(false);
      void syncAccount('SAVE', local);
    } else if (readPendingDelete()) {
      void syncAccount('DELETE', null);
    } else {
      api
        .myLocation()
        .then((saved) => {
          if (!cancelled && saved && !latest.current && !readPendingDelete()) {
            const next = toBuyerLocation(saved, 'MANUAL');
            storeLocation(next);
            setLocationState(next);
          }
        })
        // Sin la ubicacion de la cuenta no hay nada que perder ni que avisar: se sigue sin ubicacion.
        .catch(() => undefined);
    }
    return () => {
      cancelled = true;
    };
  }, [signedIn, api, syncAccount]);

  const setLocation = useCallback(
    (place: GeoPlace, source: BuyerLocation['source']): Promise<AccountSync> => {
      const next = toBuyerLocation(place, source);
      storeLocation(next);
      storePendingDelete(false);
      latest.current = next;
      setLocationState(next);
      if (!signedIn) return Promise.resolve('local');
      return syncAccount('SAVE', next);
    },
    [signedIn, syncAccount],
  );

  const clearLocation = useCallback((): Promise<AccountSync> => {
    storeLocation(null);
    latest.current = null;
    setLocationState(null);
    if (!signedIn) return Promise.resolve('local');
    // Se anota antes de pedirlo: si la pagina se cierra o el servidor falla, el borrado se termina despues.
    storePendingDelete(true);
    return syncAccount('DELETE', null);
  }, [signedIn, syncAccount]);

  const retrySync = useCallback((): Promise<AccountSync> => {
    if (!signedIn) return Promise.resolve('local');
    if (pendingSync === 'DELETE') return syncAccount('DELETE', null);
    if (pendingSync === 'SAVE' && latest.current) return syncAccount('SAVE', latest.current);
    return Promise.resolve('synced');
  }, [pendingSync, signedIn, syncAccount]);

  const value = useMemo<BuyerLocationContextValue>(
    () => ({ location, code: locationCode(location), signedIn, pendingSync, setLocation, clearLocation, retrySync }),
    [location, signedIn, pendingSync, setLocation, clearLocation, retrySync],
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
