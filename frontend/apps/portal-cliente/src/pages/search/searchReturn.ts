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

// ¿Ya se mostró la búsqueda en este documento? La entrada inicial del historial lleva siempre la clave «default»: con
// esta marca se distingue la primera carga (empieza arriba) de volver a esa misma entrada con Atrás.
let searchLeftInThisDocument = false;

/**
 * ¿Debe la búsqueda volver a la posición donde iba el usuario? Sí cuando lo pide un enlace («← N resultados», «Volver
 * a la búsqueda», la miga «Buscar») y también con Atrás/Adelante del navegador (navegación POP). Una navegación nueva
 * (PUSH o REPLACE) y la primera carga de la página (clave `default` sin haber pasado antes por la búsqueda) empiezan
 * arriba. `returning`: en este documento ya se salió de la búsqueda (quien entró directo a /search y vuelve con Atrás).
 */
export function shouldRestoreSearchScroll(
  state: unknown,
  navigationType: string,
  locationKey: string,
  returning: boolean = searchLeftInThisDocument,
): boolean {
  if (wantsScrollRestore(state)) return true;
  return navigationType === 'POP' && (locationKey !== 'default' || returning);
}

/** ¿Sigue la ventana en la búsqueda? Al salir, la página nueva sube arriba y ese desplazamiento no es de la búsqueda. */
function onSearchPage(): boolean {
  return window.location.pathname === SEARCH_PATH;
}

const RESTORE_FRAMES = 90;
const USER_INPUT = ['wheel', 'touchstart', 'pointerdown', 'keydown'] as const;

/**
 * Lleva la ventana a `top` y lo sostiene unos cuadros (~1,5 s como máximo): cuando llegan los resultados la página
 * todavía puede ser más corta que la posición guardada (fotos y panel sin cargar) y el navegador la recorta. Se detiene
 * en cuanto la posición queda firme o el usuario toca algo (y avisa con `done`). Devuelve la función que lo cancela.
 */
function restoreScroll(top: number, done: () => void): () => boolean {
  let frame = 0;
  let frames = 0;
  let steady = 0;
  let finished = false;
  const stop = () => {
    if (finished) return false;
    finished = true;
    if (frame) window.cancelAnimationFrame(frame);
    for (const type of USER_INPUT) window.removeEventListener(type, finish);
    return true;
  };
  const finish = () => {
    if (stop()) done();
  };
  const step = () => {
    frame = 0;
    frames += 1;
    if (Math.abs(window.scrollY - top) > 1) {
      steady = 0;
      window.scrollTo({ top });
    } else {
      steady += 1;
    }
    if (steady >= 3 || frames >= RESTORE_FRAMES) finish();
    else frame = window.requestAnimationFrame(step);
  };
  for (const type of USER_INPUT) window.addEventListener(type, finish, { passive: true });
  frame = window.requestAnimationFrame(step);
  // Cancelar (el efecto se repite o la página se desmonta) no da la restauración por hecha.
  return stop;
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
      // Al abrir una ficha la ventana sube arriba antes de que esta página se desmonte: eso no se guarda.
      if (frame || !onSearchPage()) return;
      frame = window.requestAnimationFrame(() => {
        frame = 0;
        if (target.current !== null || !onSearchPage()) return;
        saveSearchReturn({ url: currentUrl.current, scrollY: window.scrollY });
      });
    };
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => {
      searchLeftInThisDocument = true;
      window.removeEventListener('scroll', onScroll);
      if (frame) window.cancelAnimationFrame(frame);
    };
  }, []);

  useEffect(() => {
    if (!ready || target.current === null || target.current === undefined) return;
    const top = target.current;
    const cancel = restoreScroll(top, () => {
      target.current = null;
    });
    return () => {
      cancel();
    };
  }, [ready]);
}

// Vista dividida (pantallas anchas): al abrir un carro en el panel la lista pasa de cuadrícula a columna y la ventana
// se mueve. Se guarda dónde iba la cuadrícula para volver ahí al cerrar el panel (botón, Esc o Atrás del navegador),
// también si entre tanto se abrió la ficha completa y se regresó.

const GRID_KEY = 'motoria.searchGridScroll';

/** Se llama justo antes de abrir el panel desde la cuadrícula. `gridUrl`: la búsqueda sin el carro abierto. */
export function rememberGridScroll(gridUrl: string) {
  saveGridScroll({ url: gridUrl, scrollY: window.scrollY });
}

function saveGridScroll(value: SearchReturn | null) {
  try {
    if (value) window.sessionStorage.setItem(GRID_KEY, JSON.stringify(value));
    else window.sessionStorage.removeItem(GRID_KEY);
  } catch {
    // Sin almacenamiento: al cerrar el panel la lista queda donde la deje el navegador.
  }
}

function readGridScroll(): SearchReturn | null {
  try {
    return parseSearchReturn(window.sessionStorage.getItem(GRID_KEY));
  } catch {
    return null;
  }
}

/** Al cerrarse el panel (`panelOpen` pasa a false) vuelve a la posición que tenía la cuadrícula de esa búsqueda. */
export function useGridScrollMemory(gridUrl: string, panelOpen: boolean) {
  const wasOpen = useRef(panelOpen);
  useEffect(() => {
    const closed = wasOpen.current && !panelOpen;
    wasOpen.current = panelOpen;
    if (!closed) return undefined;
    const saved = readGridScroll();
    saveGridScroll(null);
    if (!saved || saved.url !== gridUrl) return undefined;
    const cancel = restoreScroll(saved.scrollY, () => undefined);
    return () => {
      cancel();
    };
  }, [panelOpen, gridUrl]);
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
