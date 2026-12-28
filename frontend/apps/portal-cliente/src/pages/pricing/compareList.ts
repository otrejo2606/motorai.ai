import { useCallback, useSyncExternalStore } from 'react';

// Lista para comparar (add-comparador-precio, design D8): hasta 4 anuncios guardados en el navegador (localStorage),
// compartida entre la busqueda, el detalle y la pagina del comparador. No sale del equipo del usuario.

export const COMPARE_MAX = 4;
const STORAGE_KEY = 'motoria.compare';
const CHANGE_EVENT = 'motoria-compare-change';
const UUID_PATTERN = /^[0-9a-fA-F-]{36}$/;

let cachedRaw: string | null = null;
let cachedList: readonly string[] = [];

function read(): readonly string[] {
  let raw: string | null = null;
  try {
    raw = window.localStorage.getItem(STORAGE_KEY);
  } catch {
    raw = null;
  }
  if (raw === cachedRaw) return cachedList;
  cachedRaw = raw;
  let parsed: unknown = [];
  try {
    parsed = raw ? JSON.parse(raw) : [];
  } catch {
    parsed = [];
  }
  cachedList = Array.isArray(parsed)
    ? parsed.filter((item): item is string => typeof item === 'string' && UUID_PATTERN.test(item)).slice(0, COMPARE_MAX)
    : [];
  return cachedList;
}

function write(ids: readonly string[]) {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(ids.slice(0, COMPARE_MAX)));
  } catch {
    // Sin almacenamiento (modo privado): la lista no se conserva.
  }
  window.dispatchEvent(new Event(CHANGE_EVENT));
}

function subscribe(onChange: () => void) {
  window.addEventListener(CHANGE_EVENT, onChange);
  window.addEventListener('storage', onChange);
  return () => {
    window.removeEventListener(CHANGE_EVENT, onChange);
    window.removeEventListener('storage', onChange);
  };
}

const EMPTY: readonly string[] = [];

export function useCompareList() {
  const ids = useSyncExternalStore(subscribe, read, () => EMPTY);
  const toggle = useCallback((id: string) => {
    const current = read();
    if (current.includes(id)) {
      write(current.filter((item) => item !== id));
    } else if (current.length < COMPARE_MAX) {
      write([...current, id]);
    }
  }, []);
  const remove = useCallback((id: string) => write(read().filter((item) => item !== id)), []);
  const clear = useCallback(() => write([]), []);
  return { ids, toggle, remove, clear, full: ids.length >= COMPARE_MAX };
}
