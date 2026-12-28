import { useCallback, useEffect, useSyncExternalStore } from 'react';
import { useAuth } from 'react-oidc-context';
import { hiddenListingsApi, useApiClient, type HiddenListingsApi } from '@motoria/api';

// «No me interesa»: anuncios que la persona oculto de sus resultados. Siempre se guarda en localStorage de este
// navegador (respuesta inmediata y funciona sin sesion). Con sesion, ademas se sincroniza con el backend
// (/me/hidden-listings): al iniciar sesion se fusiona la lista del navegador con la de la cuenta, y cada ocultar o
// deshacer se envia tambien al backend. Se guardan como mucho MAX_HIDDEN identificadores, los mas recientes.

export const HIDDEN_STORAGE_KEY = 'motoria.hiddenListings';
export const MAX_HIDDEN = 500;

const listeners = new Set<() => void>();
let cache: { raw: string | null; ids: readonly string[] } = { raw: null, ids: [] };

export function parseHidden(raw: string | null): string[] {
  if (!raw) return [];
  try {
    const parsed: unknown = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    return parsed.filter((item): item is string => typeof item === 'string' && item.length > 0 && item.length <= 64);
  } catch {
    return [];
  }
}

function readRaw(): string | null {
  try {
    return window.localStorage.getItem(HIDDEN_STORAGE_KEY);
  } catch {
    return null;
  }
}

/** Identificadores ocultos; la misma referencia mientras no cambie lo guardado (para useSyncExternalStore). */
export function readHidden(): readonly string[] {
  const raw = readRaw();
  if (raw !== cache.raw) cache = { raw, ids: parseHidden(raw) };
  return cache.ids;
}

function write(ids: string[]) {
  try {
    window.localStorage.setItem(HIDDEN_STORAGE_KEY, JSON.stringify(ids.slice(-MAX_HIDDEN)));
  } catch {
    // Sin almacenamiento (modo privado o lleno): el anuncio vuelve a aparecer al recargar.
  }
  listeners.forEach((listener) => listener());
}

/** Backend de la cuenta con sesion; null sin sesion. Los errores de red no deshacen lo local. */
let remote: Pick<HiddenListingsApi, 'hide' | 'show'> | null = null;

export function setHiddenRemote(next: Pick<HiddenListingsApi, 'hide' | 'show'> | null) {
  remote = next;
}

export function hideListing(id: string) {
  const current = readHidden();
  if (current.includes(id)) return;
  write([...current, id]);
  remote?.hide(id).catch(() => undefined);
}

export function unhideListings(ids: readonly string[]) {
  const remove = new Set(ids);
  write(readHidden().filter((item) => !remove.has(item)));
  for (const id of remove) remote?.show(id).catch(() => undefined);
}

/** Lista de la cuenta mas lo que se oculto en este navegador mientras llegaba (sin repetidos, la cuenta primero). */
export function mergeHidden(account: readonly string[], local: readonly string[]): string[] {
  const seen = new Set<string>();
  const merged: string[] = [];
  for (const id of [...account, ...local]) {
    if (!seen.has(id)) {
      seen.add(id);
      merged.push(id);
    }
  }
  return merged;
}

/** Usuario cuya lista ya se fusiono en esta pestana (una vez por inicio de sesion). */
let syncedFor: string | null = null;

/**
 * Sincroniza «No me interesa» con la cuenta: al iniciar sesion envia la lista del navegador (PUT, se fusiona en el
 * backend) y guarda localmente la lista completa de la cuenta. Sin sesion, solo localStorage.
 */
export function useHiddenListingsSync() {
  const auth = useAuth();
  const client = useApiClient();
  const userId = auth.isAuthenticated ? auth.user?.profile.sub ?? null : null;
  useEffect(() => {
    if (!userId) {
      setHiddenRemote(null);
      syncedFor = null;
      return;
    }
    const api = hiddenListingsApi(client);
    setHiddenRemote(api);
    if (syncedFor === userId) return;
    syncedFor = userId;
    api
      .merge(readHidden())
      .then((account) => write(mergeHidden(account, readHidden())))
      .catch(() => {
        // Sin conexion o backend caido: se reintenta en la proxima visita a la busqueda.
        syncedFor = null;
      });
  }, [client, userId]);
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  const onStorage = (event: StorageEvent) => {
    if (event.key === HIDDEN_STORAGE_KEY) listener();
  };
  window.addEventListener('storage', onStorage);
  return () => {
    listeners.delete(listener);
    window.removeEventListener('storage', onStorage);
  };
}

const EMPTY: readonly string[] = [];

/** Anuncios ocultos en este navegador, con las acciones para ocultar y volver a mostrar. */
export function useHiddenListings() {
  const ids = useSyncExternalStore(subscribe, readHidden, () => EMPTY);
  const isHidden = useCallback((id: string) => ids.includes(id), [ids]);
  return { ids, isHidden, hide: hideListing, unhide: unhideListings };
}
