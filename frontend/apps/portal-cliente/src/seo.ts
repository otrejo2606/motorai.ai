import { useEffect, useLayoutEffect } from 'react';
import { useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';

/**
 * Metadatos de cada pagina para buscadores y para la pestana del navegador (add-seo-portal). Google ejecuta la SPA,
 * asi que el titulo, la descripcion, la URL canonica y el noindex de las areas privadas cuentan tambien aqui, no solo
 * en las paginas que el backend arma para los robots.
 */
export interface PageMeta {
  title: string;
  description?: string;
  /** Ruta canonica (sin dominio); por defecto la ruta actual sin parametros. */
  canonicalPath?: string;
  noindex?: boolean;
}

/** Areas privadas o de un solo uso: nunca se indexan (las mismas que robots.txt). */
export const PRIVATE_PREFIXES = [
  '/callback',
  '/my-listings',
  '/sell',
  '/profile',
  '/identity',
  '/consents',
  '/notifications',
  '/favorites',
  '/alerts',
  '/referrals',
  '/dealer/',
  '/payments/',
  '/assistant',
  '/availability/',
  '/inspections/',
  '/partner/',
  '/notary',
  '/bank',
  '/credit/',
  '/my-appointments',
  '/my-transfers',
  // add-orden-verificacion: la lista de ordenes y el informe compartido por enlace.
  '/mis-verificaciones',
  '/informe/',
  // add-marketplace-accesorios: carrito, pedidos y panel de la tienda.
  '/accesorios/carrito',
  '/accesorios/pedidos',
  '/tienda',
  // add-servicios-carro: reservas, cotizaciones (con fotos privadas) y la solicitud de cotización.
  '/mis-servicios',
  '/servicios/cotizar',
];

export function isPrivatePath(pathname: string): boolean {
  return (
    PRIVATE_PREFIXES.some((prefix) => pathname === prefix.replace(/\/$/, '') || pathname.startsWith(prefix)) ||
    /^\/listings\/[^/]+\/certification/.test(pathname)
  );
}

function upsertMeta(name: string, content: string | null) {
  let element = document.head.querySelector<HTMLMetaElement>(`meta[name="${name}"]`);
  if (content === null) {
    element?.remove();
    return;
  }
  if (!element) {
    element = document.createElement('meta');
    element.setAttribute('name', name);
    document.head.appendChild(element);
  }
  element.setAttribute('content', content);
}

function upsertCanonical(href: string | null) {
  let element = document.head.querySelector<HTMLLinkElement>('link[rel="canonical"]');
  if (href === null) {
    element?.remove();
    return;
  }
  if (!element) {
    element = document.createElement('link');
    element.setAttribute('rel', 'canonical');
    document.head.appendChild(element);
  }
  element.setAttribute('href', href);
}

export function applyMeta(meta: PageMeta, pathname: string) {
  document.title = meta.title;
  upsertMeta('description', meta.description ?? null);
  const noindex = meta.noindex ?? isPrivatePath(pathname);
  upsertMeta('robots', noindex ? 'noindex' : null);
  upsertCanonical(noindex ? null : window.location.origin + (meta.canonicalPath ?? pathname));
}

/**
 * Valores por defecto en cada cambio de ruta. Corre en useLayoutEffect, antes que los useEffect de las paginas, asi
 * que una pagina con usePageMeta siempre gana.
 */
export function RouteMetaDefaults() {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  useLayoutEffect(() => {
    applyMeta({ title: t('seo.defaultTitle'), description: t('seo.defaultDescription') }, pathname);
  }, [pathname, t]);
  return null;
}

/** Metadatos de una pagina publica; null mientras faltan los datos. */
export function usePageMeta(meta: PageMeta | null) {
  const { pathname } = useLocation();
  const key = meta ? JSON.stringify(meta) : '';
  useEffect(() => {
    if (meta) applyMeta(meta, pathname);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key, pathname]);
}

/**
 * Datos estructurados de la pagina (JSON-LD) en el head, identificados por `id`; null los quita. Es un bloque de datos
 * (type="application/ld+json"), no un script ejecutable: la CSP (script-src 'self') no lo bloquea, igual que el de
 * index.html. Se escribe con textContent (sin HTML) y se escapa «<» para que ningun texto cierre la etiqueta.
 */
export function useJsonLd(id: string, data: object | null) {
  const json = data ? JSON.stringify(data).replace(/</g, '\\u003c') : '';
  useEffect(() => {
    const selector = `script[type="application/ld+json"][data-motoria-ld="${id}"]`;
    let element = document.head.querySelector<HTMLScriptElement>(selector);
    if (!json) {
      element?.remove();
      return undefined;
    }
    if (!element) {
      element = document.createElement('script');
      element.type = 'application/ld+json';
      element.dataset.motoriaLd = id;
      document.head.appendChild(element);
    }
    element.textContent = json;
    return undefined;
  }, [id, json]);
  useEffect(
    () => () => document.head.querySelector(`script[type="application/ld+json"][data-motoria-ld="${id}"]`)?.remove(),
    [id],
  );
}

/** Descripcion para buscadores: un solo renglon de 158 caracteres como maximo, cortado en una palabra. */
export function metaDescription(text: string): string {
  const clean = text.replace(/\s+/g, ' ').trim();
  if (clean.length <= 158) return clean;
  const cut = clean.lastIndexOf(' ', 157);
  return clean.slice(0, cut > 80 ? cut : 157) + '…';
}

const PROVINCE_CODES: Record<string, string> = {
  'san-jose': 'SAN_JOSE',
  alajuela: 'ALAJUELA',
  cartago: 'CARTAGO',
  heredia: 'HEREDIA',
  guanacaste: 'GUANACASTE',
  puntarenas: 'PUNTARENAS',
  limon: 'LIMON',
};

export const PROVINCE_SLUGS: Record<string, string> = Object.fromEntries(
  Object.entries(PROVINCE_CODES).map(([slug, code]) => [code, slug]),
);

const SEGMENT = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;

/**
 * Busqueda equivalente a una pagina /carros (add-seo-portal): /carros, /carros/toyota, /carros/toyota/hilux y
 * /carros/provincia/heredia llevan a /search con el mismo filtro que la pagina que ve el buscador.
 */
export function carrosSearchHref(segments: string[]): string {
  const clean = segments.filter((segment) => segment !== '').map((segment) => segment.toLowerCase());
  if (clean.length === 0 || clean.some((segment) => !SEGMENT.test(segment))) return '/search';
  if (clean[0] === 'provincia') {
    const code = clean.length === 2 ? PROVINCE_CODES[clean[1]] : undefined;
    return code ? '/search?province=' + code : '/search';
  }
  if (clean.length === 1) return '/search?make=' + encodeURIComponent(clean[0].toUpperCase());
  if (clean.length === 2) {
    return '/search?modelCode=' + encodeURIComponent(clean[0].toUpperCase() + '.' + clean[1].toUpperCase());
  }
  return '/search';
}
