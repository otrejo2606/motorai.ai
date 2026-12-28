import { useCallback, useEffect, useMemo, useRef } from 'react';
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom';

// Vista «lista + carro abierto al lado» (busqueda tipo Indeed). El carro abierto vive en el query string (v=<id>) junto
// a los filtros: compartir la URL abre la misma busqueda con el mismo carro, y Atras del navegador cierra el panel.

export const OPEN_PARAM = 'v';

/** Identificador aceptado en la URL: UUID u otro codigo corto sin caracteres raros. */
export function isListingId(value: unknown): value is string {
  return typeof value === 'string' && /^[0-9A-Za-z-]{1,64}$/.test(value);
}

/** Carro abierto en estos parametros, o null. */
export function readOpenId(params: URLSearchParams): string | null {
  const value = params.get(OPEN_PARAM);
  return isListingId(value) ? value : null;
}

/** Los mismos parametros con el carro abierto cambiado (o quitado con null); el resto de la busqueda se conserva. */
export function withOpenId(params: URLSearchParams, id: string | null): URLSearchParams {
  const next = new URLSearchParams(params);
  next.delete(OPEN_PARAM);
  if (id !== null) next.set(OPEN_PARAM, id);
  return next;
}

/** Anterior (step -1) o siguiente (step 1) en la lista visible; null en los extremos o si el actual no esta. */
export function neighborId(ids: readonly string[], current: string | null, step: -1 | 1): string | null {
  if (ids.length === 0) return null;
  if (current === null) return step === 1 ? ids[0] : null;
  const index = ids.indexOf(current);
  if (index === -1) return ids[0];
  const next = index + step;
  return next >= 0 && next < ids.length ? ids[next] : null;
}

/** Al ocultar el carro abierto, el panel pasa al siguiente (o al anterior si era el ultimo). */
export function afterRemoval(ids: readonly string[], removed: string): string | null {
  const index = ids.indexOf(removed);
  if (index === -1) return null;
  return ids[index + 1] ?? ids[index - 1] ?? null;
}

/** El foco esta en un campo de texto o lista: las flechas son de ese control, no de la lista de resultados. */
export function isTypingTarget(target: EventTarget | null): boolean {
  if (!target || typeof (target as Element).closest !== 'function') return false;
  const element = target as HTMLElement;
  if (element.isContentEditable) return true;
  return Boolean(element.closest('input, textarea, select, [contenteditable="true"], [role="listbox"], [role="slider"]'));
}

/** Contenedor de la vista dividida: la lista de resultados y el panel del carro abierto. */
export const SPLIT_SCOPE = '.m-split';

/**
 * Las flechas son de los resultados solo si el foco esta en la lista o en el panel, o si no hay foco en ningun
 * control (body). Con el foco en la cabecera, el pie o la barra de filtros se deja el desplazamiento nativo.
 */
export function isResultsContext(target: EventTarget | null, scope: string = SPLIT_SCOPE): boolean {
  if (!target || typeof (target as Element).closest !== 'function') return true;
  const element = target as HTMLElement;
  if (element === document.body || element === document.documentElement) return true;
  return Boolean(element.closest(scope));
}

/** Estado de navegacion que marca la entrada del historial creada al abrir el panel. */
const PANEL_STATE = { searchPanel: true } as const;

function pushedByPanel(state: unknown): boolean {
  return typeof state === 'object' && state !== null && (state as Record<string, unknown>).searchPanel === true;
}

/**
 * Carro abierto en la busqueda. Abrir desde el panel cerrado agrega una entrada al historial (Atras lo cierra); pasar
 * a otro carro con el panel abierto la reemplaza (Atras no recorre cada carro visto). Cerrar vuelve atras si la entrada
 * la creo el panel y, si no (enlace compartido), quita v reemplazando la entrada.
 */
export function useOpenListing() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const location = useLocation();
  const openId = useMemo(() => readOpenId(searchParams), [searchParams]);

  const go = useCallback(
    (id: string | null, replace: boolean, state: unknown) => {
      const query = withOpenId(new URLSearchParams(window.location.search), id).toString();
      navigate({ pathname: location.pathname, search: query ? '?' + query : '' }, { replace, state });
    },
    [navigate, location.pathname],
  );

  const open = useCallback(
    (id: string) => {
      if (id === openId) return;
      if (openId === null) go(id, false, PANEL_STATE);
      else go(id, true, location.state);
    },
    [openId, go, location.state],
  );

  const close = useCallback(() => {
    if (openId === null) return;
    if (pushedByPanel(location.state)) navigate(-1);
    else go(null, true, null);
  }, [openId, location.state, navigate, go]);

  return { openId, open, close };
}

/**
 * Teclado de la vista dividida: ↑/↓ abren el anterior/siguiente de `ids` y Esc cierra el panel. No actua si el foco
 * esta en un campo, con teclas modificadoras o si hay un dialogo modal abierto (visor de fotos, cajon de filtros).
 * Las flechas solo actuan con el foco en la lista o el panel (isResultsContext); Esc cierra desde toda la pagina.
 */
export function useSplitKeyboard(
  enabled: boolean,
  ids: readonly string[],
  openId: string | null,
  open: (id: string) => void,
  close: () => void,
) {
  const latest = useRef({ ids, openId, open, close });
  latest.current = { ids, openId, open, close };
  useEffect(() => {
    if (!enabled) return undefined;
    const onKey = (event: KeyboardEvent) => {
      if (event.defaultPrevented || event.altKey || event.ctrlKey || event.metaKey) return;
      if (document.querySelector('[aria-modal="true"]')) return;
      const current = latest.current;
      if (event.key === 'Escape') {
        event.preventDefault();
        current.close();
        return;
      }
      if (event.key !== 'ArrowDown' && event.key !== 'ArrowUp') return;
      if (isTypingTarget(event.target) || !isResultsContext(event.target)) return;
      event.preventDefault();
      const next = neighborId(current.ids, current.openId, event.key === 'ArrowDown' ? 1 : -1);
      if (next) current.open(next);
    };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [enabled]);
}
