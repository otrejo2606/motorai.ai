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
