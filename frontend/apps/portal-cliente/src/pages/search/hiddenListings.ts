import { useCallback, useSyncExternalStore } from 'react';

// «No me interesa»: anuncios que la persona oculto de sus resultados. Todavia no hay backend para esto, asi que se
// guarda en localStorage de este navegador (sin sesion y sin sincronizar entre dispositivos). Se guardan como mucho
// MAX_HIDDEN identificadores, los mas recientes.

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

export function hideListing(id: string) {
  const current = readHidden();
  if (current.includes(id)) return;
  write([...current, id]);
}

export function unhideListings(ids: readonly string[]) {
  const remove = new Set(ids);
  write(readHidden().filter((item) => !remove.has(item)));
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
