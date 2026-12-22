import {
  createContext,
  useContext,
  useEffect,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation } from 'react-router-dom';

/**
 * Cambio de sección: arriba y foco al contenido.
 *
 * Cada vez que cambia la RUTA (pathname) la ventana vuelve al inicio sin animación y el foco pasa al contenido principal (`#main`, con tabIndex=-1) para que
 * el lector de pantalla empiece por la página nueva. El foco va con preventScroll y el contenido principal no dibuja
 * contorno (no es un control), así el usuario de ratón no ve ningún recuadro.
 *
 * Excepciones:
 * - Cambios solo de parámetros o de ancla dentro de la misma ruta (filtros de la búsqueda, la vista dividida ?v=,
 *   pestañas ?seccion=, ?view=): no se mueve nada.
 * - Enlace con #ancla a otra ruta: se va al ancla (cuando aparece; las páginas cargan datos) en vez de arriba.
 * - La primera carga de la página la maneja el navegador (no se roba el foco al entrar).
 * - Las páginas pueden reposicionar después por su cuenta: la búsqueda recupera la posición donde iba el usuario
 *   cuando se vuelve con Atrás/Adelante del navegador, con «← N resultados» o con «Volver a la búsqueda». Toda
 *   navegación nueva (PUSH) sigue subiendo arriba y enfocando el contenido.
 */
export function ScrollToTopOnNavigate({ mainId = 'main' }: { mainId?: string }) {
  const { pathname, hash } = useLocation();
  const previous = useRef<string | null>(null);

  // El navegador no debe reponer por su cuenta la posición al ir Atrás/Adelante: lo decide esta función.
  useEffect(() => {
    if (typeof window === 'undefined' || !('scrollRestoration' in window.history)) return undefined;
    const before = window.history.scrollRestoration;
    window.history.scrollRestoration = 'manual';
    return () => {
      window.history.scrollRestoration = before;
    };
  }, []);

  useLayoutEffect(() => {
    const before = previous.current;
    previous.current = pathname;
    if (before === null || before === pathname) return undefined;
    const main = document.getElementById(mainId);
    if (hash.length > 1) return scrollToAnchor(hash.slice(1), main);
    scrollTop();
    focusQuietly(main);
    return undefined;
  }, [pathname, hash, mainId]);

  return null;
}

function scrollTop() {
  try {
    window.scrollTo({ top: 0, left: 0, behavior: 'instant' as ScrollBehavior });
  } catch {
    // jsdom y navegadores viejos: sin opciones.
    try {
      window.scrollTo(0, 0);
    } catch {
      // Sin ventana desplazable (pruebas).
    }
  }
}

function focusQuietly(element: HTMLElement | null) {
  if (!element) return;
  if (!element.hasAttribute('tabindex')) element.setAttribute('tabindex', '-1');
  element.focus({ preventScroll: true });
}

/** Va al ancla en cuanto existe (hasta ~2 s); si no aparece, queda arriba con el foco en el contenido. */
function scrollToAnchor(rawId: string, main: HTMLElement | null): () => void {
  let id = rawId;
  try {
    id = decodeURIComponent(rawId);
  } catch {
    // Ancla mal codificada: se usa tal cual.
  }
  scrollTop();
  let frames = 0;
  let handle = 0;
  const attempt = () => {
    const target = document.getElementById(id);
    if (target) {
      target.scrollIntoView({ block: 'start' });
      return;
    }
    frames += 1;
    if (frames > 120 || typeof window.requestAnimationFrame !== 'function') {
      focusQuietly(main);
      return;
    }
    handle = window.requestAnimationFrame(attempt);
  };
  attempt();
  return () => {
    if (handle && typeof window.cancelAnimationFrame === 'function') window.cancelAnimationFrame(handle);
  };
}

/** Un paso de las migas de pan. Sin `to` es un rótulo (por ejemplo «Comprar», que agrupa vitrinas) o la página actual. */
export interface Crumb {
  label: string;
  to?: string;
  /** Estado de navegación del enlace (por ejemplo, pedir a la búsqueda que recupere su posición). */
  state?: Record<string, unknown>;
}

/**
 * Lo que una página aporta a las migas: `current` cambia solo el nombre de la página actual (el título real del anuncio,
 * del producto o del expediente cuando ya cargó); `items` reemplaza la ruta completa después de «Inicio» (el último
 * elemento es la página actual).
 */
export interface BreadcrumbOverride {
  current?: string;
  items?: Crumb[];
}

interface StoredOverride extends BreadcrumbOverride {
  pathname: string;
}

interface BreadcrumbContextValue {
  override: StoredOverride | null;
  setOverride: (value: StoredOverride | null) => void;
}

const BreadcrumbContext = createContext<BreadcrumbContextValue | null>(null);

export function BreadcrumbProvider({ children }: { children: ReactNode }) {
  const [override, setOverride] = useState<StoredOverride | null>(null);
  const value = useMemo(() => ({ override, setOverride }), [override]);
  return <BreadcrumbContext.Provider value={value}>{children}</BreadcrumbContext.Provider>;
}

/**
 * Una página ajusta sus migas (null mientras carga: se ve la etiqueta genérica de la ruta). Vale solo para la ruta
 * actual y se descarta al salir de la página. Sin BreadcrumbProvider no hace nada.
 */
export function useBreadcrumbs(override: BreadcrumbOverride | null) {
  const context = useContext(BreadcrumbContext);
  const setOverride = context?.setOverride;
  const { pathname } = useLocation();
  const key = override ? JSON.stringify(override) : '';
  useEffect(() => {
    if (!setOverride) return undefined;
    if (!key) {
      setOverride(null);
      return undefined;
    }
    setOverride({ ...(JSON.parse(key) as BreadcrumbOverride), pathname });
    return () => setOverride(null);
  }, [key, pathname, setOverride]);
}

/** Ajuste de la página para la ruta actual (null si no hay o si quedó de otra ruta). */
export function useBreadcrumbOverride(): BreadcrumbOverride | null {
  const context = useContext(BreadcrumbContext);
  const { pathname } = useLocation();
  const override = context?.override ?? null;
  return override && override.pathname === pathname ? override : null;
}

/** Aplica el ajuste de la página a las migas de la ruta (`items` sin «Inicio»). */
export function applyBreadcrumbOverride(items: Crumb[], override: BreadcrumbOverride | null): Crumb[] {
  if (!override) return items;
  let result = override.items && override.items.length > 0 ? override.items : items;
  if (override.current && result.length > 0) {
    result = [...result.slice(0, -1), { label: override.current }];
  }
  return result;
}

/**
 * Migas de pan accesibles: nav con nombre «Ruta de navegación», lista ordenada, el último elemento es la página actual
 * (aria-current="page", sin enlace) y los separadores son decorativos. En pantallas angostas se muestra solo
 * «‹ Sección anterior» (el último paso con enlace) para no romper el diseño.
 */
export function Breadcrumbs({ items, className }: { items: Crumb[]; className?: string }) {
  const { t } = useTranslation();
  if (items.length < 2) return null;
  const lastIndex = items.length - 1;
  let parentIndex = -1;
  for (let index = lastIndex - 1; index >= 0; index -= 1) {
    if (items[index].to) {
      parentIndex = index;
      break;
    }
  }
  return (
    <nav className={'m-crumbs' + (className ? ' ' + className : '')} aria-label={t('common.breadcrumb')}>
      <ol className="m-crumbs__list">
        {items.map((item, index) => {
          const current = index === lastIndex;
          const classes =
            'm-crumbs__item' +
            (current ? ' m-crumbs__item--current' : '') +
            (index === parentIndex ? ' m-crumbs__item--parent' : '');
          return (
            <li key={index + ':' + item.label} className={classes}>
              {index > 0 ? (
                <span className="m-crumbs__sep" aria-hidden="true">
                  ›
                </span>
              ) : null}
              {current ? (
                <span className="m-crumbs__current" aria-current="page">
                  {item.label}
                </span>
              ) : item.to ? (
                <Link className="m-crumbs__link" to={item.to} state={item.state}>
                  <span className="m-crumbs__back" aria-hidden="true">
                    ‹{' '}
                  </span>
                  {item.label}
                </Link>
              ) : (
                <span className="m-crumbs__text">{item.label}</span>
              )}
            </li>
          );
        })}
      </ol>
    </nav>
  );
}
