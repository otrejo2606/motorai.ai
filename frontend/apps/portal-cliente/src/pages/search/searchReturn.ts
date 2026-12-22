import { useEffect, useRef } from 'react';

// Vuelta a la busqueda desde el detalle de un anuncio: la ultima busqueda (filtros y pagina, es decir su URL) y la
// posicion de desplazamiento se guardan en sessionStorage (por pestaña). El detalle enlaza a esa URL y la busqueda
// recupera la posicion cuando llegan los resultados.

const STORAGE_KEY = 'motoria.searchReturn';
export const SEARCH_PATH = '/search';

export interface SearchReturn {
  url: string;
  scrollY: number;
}

/** Solo se aceptan rutas de la busqueda propia (nada de URL externas guardadas o manipuladas). */
export function isSearchUrl(value: unknown): value is string {
  return typeof value === 'string' && /^\/search(?:\?[^#]*)?$/.test(value);
}

export function parseSearchReturn(raw: string | null): SearchReturn | null {
  if (!raw) return null;
  try {
    const parsed: unknown = JSON.parse(raw);
    if (typeof parsed !== 'object' || parsed === null) return null;
    const { url, scrollY } = parsed as Record<string, unknown>;
    if (!isSearchUrl(url)) return null;
    return { url, scrollY: typeof scrollY === 'number' && Number.isFinite(scrollY) && scrollY > 0 ? scrollY : 0 };
  } catch {
    return null;
  }
}

export function readSearchReturn(): SearchReturn | null {
  try {
    return parseSearchReturn(window.sessionStorage.getItem(STORAGE_KEY));
  } catch {
    return null;
  }
}

function saveSearchReturn(value: SearchReturn) {
  try {
    window.sessionStorage.setItem(STORAGE_KEY, JSON.stringify(value));
  } catch {
    // Sin almacenamiento (modo privado): «Volver a la búsqueda» lleva a /search sin filtros.
  }
}

/** Destino de «Volver a la búsqueda»: la ultima busqueda de esta pestaña o, si no hay, la busqueda vacia. */
export function searchBackHref(saved: SearchReturn | null = readSearchReturn()): string {
  return saved?.url ?? SEARCH_PATH;
}

/** Estado de navegacion que pide a la busqueda recuperar la posicion guardada. */
export const RESTORE_SCROLL_STATE = { restoreSearchScroll: true } as const;

export function wantsScrollRestore(state: unknown): boolean {
  return typeof state === 'object' && state !== null && (state as Record<string, unknown>).restoreSearchScroll === true;
}

/**
 * ¿Debe la búsqueda volver a la posición donde iba el usuario? Sí cuando lo pide un enlace («← N resultados», «Volver
 * a la búsqueda», la miga «Buscar») y también con Atrás/Adelante del navegador (navegación POP). Una navegación nueva
 * (PUSH o REPLACE) y la primera carga de la página (clave `default`) empiezan arriba.
 */
export function shouldRestoreSearchScroll(state: unknown, navigationType: string, locationKey: string): boolean {
  if (wantsScrollRestore(state)) return true;
  return navigationType === 'POP' && locationKey !== 'default';
}

/**
 * Recuerda la URL de la busqueda y su desplazamiento; con `restore`, al montar y en cuanto `ready` (resultados listos)
 * vuelve a la posicion guardada para esa misma URL.
 */
export function useSearchReturnMemory(url: string, ready: boolean, restore: boolean) {
  const target = useRef<number | null | undefined>(undefined);
  const initialUrl = useRef(url);
  if (target.current === undefined) {
    const saved = readSearchReturn();
    target.current = restore && saved && saved.url === url && saved.scrollY > 0 ? saved.scrollY : null;
  }
  const currentUrl = useRef(url);
  currentUrl.current = url;

  useEffect(() => {
    // Otra busqueda (filtros, pagina): se descarta una restauracion pendiente y se guarda la nueva URL.
    if (url !== initialUrl.current) target.current = null;
    if (target.current !== null) return;
    const saved = readSearchReturn();
    saveSearchReturn({ url, scrollY: saved && saved.url === url ? saved.scrollY : window.scrollY });
  }, [url]);

  useEffect(() => {
    let frame = 0;
    const onScroll = () => {
      if (frame) return;
      frame = window.requestAnimationFrame(() => {
        frame = 0;
        if (target.current !== null) return;
        saveSearchReturn({ url: currentUrl.current, scrollY: window.scrollY });
      });
    };
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => {
      window.removeEventListener('scroll', onScroll);
      if (frame) window.cancelAnimationFrame(frame);
    };
  }, []);

  useEffect(() => {
    if (!ready || target.current === null || target.current === undefined) return;
    const top = target.current;
    const frame = window.requestAnimationFrame(() => {
      window.scrollTo({ top });
      target.current = null;
    });
    return () => window.cancelAnimationFrame(frame);
  }, [ready]);
}

// Navegacion entre resultados desde la ficha («← N resultados» y «‹ Anterior · k de N · Siguiente ›»): la busqueda
// guarda los anuncios visibles de su pagina, su desplazamiento (offset) y el total. Solo aparece si se llego desde una
// busqueda (estado de navegacion FROM_SEARCH_STATE); un enlace compartido abre la ficha sin esa barra.

const RESULTS_KEY = 'motoria.searchResults';

export interface SearchResults {
  url: string;
  ids: string[];
  /** Posicion (desde 0) del primer anuncio de la pagina en el total de resultados. */
  offset: number;
  total: number;
}

export function parseSearchResults(raw: string | null): SearchResults | null {
  if (!raw) return null;
  try {
    const parsed: unknown = JSON.parse(raw);
    if (typeof parsed !== 'object' || parsed === null) return null;
    const { url, ids, offset, total } = parsed as Record<string, unknown>;
    if (!isSearchUrl(url) || !Array.isArray(ids)) return null;
    const cleanIds = ids.filter((id): id is string => typeof id === 'string' && /^[0-9A-Za-z-]{1,64}$/.test(id));
    const safeOffset = typeof offset === 'number' && Number.isInteger(offset) && offset >= 0 ? offset : 0;
    const safeTotal = typeof total === 'number' && Number.isInteger(total) && total >= 0 ? total : cleanIds.length;
    return { url, ids: cleanIds, offset: safeOffset, total: Math.max(safeTotal, safeOffset + cleanIds.length) };
  } catch {
    return null;
  }
}

export function saveSearchResults(value: SearchResults) {
  try {
    window.sessionStorage.setItem(RESULTS_KEY, JSON.stringify(value));
  } catch {
    // Sin almacenamiento: la ficha no muestra la barra de navegacion entre resultados.
  }
}

export function readSearchResults(): SearchResults | null {
  try {
    return parseSearchResults(window.sessionStorage.getItem(RESULTS_KEY));
  } catch {
    return null;
  }
}

export interface ResultPosition {
  /** Posicion (desde 1) del anuncio en el total. */
  index: number;
  total: number;
  previousId: string | null;
  nextId: string | null;
  url: string;
}

/** Posicion del anuncio en la ultima busqueda; null si no esta en la pagina guardada. */
export function resultPosition(saved: SearchResults | null, id: string | undefined): ResultPosition | null {
  if (!saved || !id) return null;
  const at = saved.ids.indexOf(id);
  if (at === -1) return null;
  return {
    index: saved.offset + at + 1,
    total: saved.total,
    previousId: saved.ids[at - 1] ?? null,
    nextId: saved.ids[at + 1] ?? null,
    url: saved.url,
  };
}

/** Estado de navegacion de los enlaces de la busqueda a la ficha. */
export const FROM_SEARCH_STATE = { fromSearch: true } as const;

export function cameFromSearch(state: unknown): boolean {
  return typeof state === 'object' && state !== null && (state as Record<string, unknown>).fromSearch === true;
}
