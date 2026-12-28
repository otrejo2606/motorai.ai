// Reporte de errores del frontend (S03). Mínimo y opcional: sin endpoint configurado no hace nada y los errores quedan
// solo en la consola, como antes. Con endpoint, envía a un servicio PROPIO (por defecto el backend de Motoria,
// POST /api/client-errors) el error, la versión de despliegue y un id de correlación, sin datos personales:
//
//   - no viaja el token ni ningún identificador de la persona (la petición va sin credenciales);
//   - mensaje y traza pasan por redactText: tokens, correos, números largos (cédulas, teléfonos, tarjetas) y los
//     parámetros de cualquier URL se reemplazan;
//   - de la página solo viaja la ruta, sin parámetros, y con identificadores y tokens de enlace reemplazados.
//
// Cubre los errores de pintado (ErrorBoundary), los errores globales, las promesas rechazadas sin atender y los
// fallos de carga de código (chunks) tras un despliegue.

export type ErrorReportKind = 'render' | 'error' | 'unhandledrejection' | 'chunk';

export interface ErrorReport {
  app: string;
  /** Versión de despliegue (VITE_APP_VERSION). */
  release: string;
  /** Igual en todos los reportes de una misma visita (una carga de la página): permite agruparlos. */
  correlationId: string;
  /** Único por reporte: el soporte lo usa para encontrar la línea del registro. */
  reportId: string;
  kind: ErrorReportKind;
  name: string;
  message: string;
  stack: string;
  componentStack: string;
  /** Ruta de la página, sin parámetros ni identificadores. */
  path: string;
  language: string;
  userAgent: string;
  occurredAt: string;
}

export interface ErrorReportingConfig {
  /** Ruta propia («/api/client-errors») o URL https de un colector propio. Vacío: reporte apagado. */
  endpoint: string;
  app: string;
  release: string;
  /** Máximo de reportes por visita (20 por defecto): un error en bucle no inunda el servicio. */
  maxReportsPerSession?: number;
  /** Solo para pruebas: reemplaza el envío por red. */
  transport?: (url: string, body: string) => void;
}

const DEFAULT_MAX_REPORTS = 20;

interface State {
  endpoint: string;
  app: string;
  release: string;
  max: number;
  transport: (url: string, body: string) => void;
  sent: number;
  seen: Set<string>;
}

let state: State | null = null;
let correlation: string | null = null;

function uuid(): string {
  const source = typeof crypto !== 'undefined' ? crypto : undefined;
  if (source && typeof source.randomUUID === 'function') return source.randomUUID();
  const bytes = new Uint8Array(16);
  if (source && typeof source.getRandomValues === 'function') source.getRandomValues(bytes);
  else for (let index = 0; index < bytes.length; index += 1) bytes[index] = Math.floor(Math.random() * 256);
  bytes[6] = ((bytes[6] ?? 0) & 0x0f) | 0x40;
  bytes[8] = ((bytes[8] ?? 0) & 0x3f) | 0x80;
  const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
  return [hex.slice(0, 8), hex.slice(8, 12), hex.slice(12, 16), hex.slice(16, 20), hex.slice(20)].join('-');
}

/** Solo una ruta del propio sitio o una URL https: nunca http, «//host» ni otro esquema. */
function safeEndpoint(endpoint: string): string {
  const value = endpoint.trim();
  if (!value || /[\u0000-\u001f\u007f\\]/.test(value)) return '';
  if (value.startsWith('/')) return value.startsWith('//') ? '' : value;
  try {
    return new URL(value).protocol === 'https:' ? value : '';
  } catch {
    return '';
  }
}

const REDACTIONS: ReadonlyArray<[RegExp, string]> = [
  [/\bBearer\s+[A-Za-z0-9._~+/=-]+/gi, 'Bearer [token]'],
  // JWT (cabecera en base64url que empieza por «eyJ»), completo o cortado.
  [/\beyJ[A-Za-z0-9_-]{4,}(?:\.[A-Za-z0-9_-]+){0,2}/g, '[token]'],
  // Parámetros de una URL: pueden llevar code, state, correos o filtros de búsqueda. Se conserva «:línea:columna».
  [/\?(?:[^\s"'`<>():]|:(?!\d+(?::\d+)?(?:[)\s]|$)))+/g, '?[redactado]'],
  [/#[^\s"'`<>()]*=[^\s"'`<>()]*/g, '#[redactado]'],
  [/\b(access_token|id_token|refresh_token|token|code|state|session_state|password|secret|api_?key|authorization)=[^\s&"']+/gi, '$1=[redactado]'],
  [/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g, '[correo]'],
  // Siete dígitos o más, con o sin separadores: cédulas, DIMEX, teléfonos, tarjetas.
  [/\b\d(?:[\s.-]?\d){6,}\b/g, '[número]'],
];

/** Quita de un texto libre (mensaje, traza) lo que puede identificar a una persona o dar acceso, y lo recorta. */
export function redactText(text: string | null | undefined, maxLength: number): string {
  let value = String(text ?? '');
  for (const [pattern, replacement] of REDACTIONS) value = value.replace(pattern, replacement);
  return value.length > maxLength ? value.slice(0, maxLength) : value;
}

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Ruta de la página con los segmentos variables reemplazados: ids, números y tokens de enlaces de un solo uso. */
export function redactPath(pathname: string): string {
  return pathname
    .split('/')
    .map((segment) => {
      if (UUID.test(segment)) return ':id';
      if (/^\d+$/.test(segment)) return ':n';
      // Un segmento largo que no es una palabra de ruta («listing-availability») es un token de enlace.
      if ((segment.length >= 20 && !/^[a-z]+(?:-[a-z]+)*$/.test(segment)) || segment.includes('@')) return ':token';
      return segment;
    })
    .join('/')
    .slice(0, 200);
}

const CHUNK_ERROR =
  /Failed to fetch dynamically imported module|error loading dynamically imported module|Importing a module script failed|ChunkLoadError|Loading (?:CSS )?chunk|Unable to preload CSS/i;

/** El navegador no pudo descargar el código de una pantalla (típico tras un despliegue con la pestaña abierta). */
export function isChunkLoadError(error: unknown): boolean {
  const name = error instanceof Error ? error.name : '';
  const message = error instanceof Error ? error.message : typeof error === 'string' ? error : '';
  return CHUNK_ERROR.test(name + ' ' + message);
}

function describe(error: unknown): { name: string; message: string; stack: string } {
  if (error instanceof Error) return { name: error.name, message: error.message, stack: error.stack ?? '' };
  if (typeof error === 'string') return { name: 'Error', message: error, stack: '' };
  // Un objeto cualquiera puede traer datos de la persona: solo se anota su tipo.
  return { name: 'NonError', message: 'Se rechazó o lanzó un valor de tipo ' + typeof error, stack: '' };
}

function sendWithFetch(url: string, body: string): void {
  if (typeof fetch !== 'function') return;
  // keepalive: el envío termina aunque la persona recargue o cierre la pestaña. Sin credenciales ni Referer.
  void fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body,
    credentials: 'omit',
    cache: 'no-store',
    keepalive: true,
    referrerPolicy: 'no-referrer',
  }).catch(() => undefined);
}

/**
 * Envía un error al servicio configurado. No hace nada si el reporte está apagado, si el mismo error ya se envió en
 * esta visita o si se alcanzó el máximo. Nunca lanza: reportar un error no puede causar otro.
 */
export function reportError(error: unknown, context: { kind: ErrorReportKind; componentStack?: string | null }): void {
  const current = state;
  if (!current) return;
  try {
    const { name, message, stack } = describe(error);
    const kind: ErrorReportKind = isChunkLoadError(error) ? 'chunk' : context.kind;
    const key = kind + '|' + name + '|' + message;
    if (current.seen.has(key) || current.sent >= current.max) return;
    current.seen.add(key);
    current.sent += 1;
    correlation = correlation ?? uuid();
    const report: ErrorReport = {
      app: current.app,
      release: current.release,
      correlationId: correlation,
      reportId: uuid(),
      kind,
      name: redactText(name, 100),
      message: redactText(message, 500),
      stack: redactText(stack, 4000),
      componentStack: redactText(context.componentStack, 2000),
      path: typeof window !== 'undefined' ? redactPath(window.location.pathname) : '',
      language: typeof document !== 'undefined' ? document.documentElement.lang.slice(0, 10) : '',
      userAgent: typeof navigator !== 'undefined' ? String(navigator.userAgent).slice(0, 300) : '',
      occurredAt: new Date().toISOString(),
    };
    current.transport(current.endpoint, JSON.stringify(report));
  } catch {
    // El reporte es de mejor esfuerzo.
  }
}

/**
 * Activa el reporte (cada app la llama una vez al arrancar, con sus variables VITE_ERROR_REPORT_URL y
 * VITE_APP_VERSION) y escucha los errores globales. Con endpoint vacío o no válido queda apagado. Devuelve la función
 * que lo desactiva.
 */
export function configureErrorReporting(config: ErrorReportingConfig): () => void {
  const endpoint = safeEndpoint(config.endpoint);
  if (!endpoint || typeof window === 'undefined') {
    state = null;
    return () => undefined;
  }
  const installed: State = {
    endpoint,
    app: config.app,
    // Mismo formato que valida el backend: letras, dígitos y . _ + -
    release: config.release.replace(/[^A-Za-z0-9._+-]/g, '').slice(0, 64) || 'unknown',
    max: config.maxReportsPerSession ?? DEFAULT_MAX_REPORTS,
    transport: config.transport ?? sendWithFetch,
    sent: 0,
    seen: new Set(),
  };
  state = installed;

  const onError = (event: Event) => {
    const detail = event as ErrorEvent;
    reportError(detail.error ?? detail.message, { kind: 'error' });
  };
  const onRejection = (event: Event) => {
    reportError((event as Event & { reason?: unknown }).reason, { kind: 'unhandledrejection' });
  };
  // Vite lo emite cuando falla la descarga de un módulo o de su CSS (import() de una ruta).
  const onPreloadError = (event: Event) => {
    reportError((event as Event & { payload?: unknown }).payload ?? 'Unable to preload', { kind: 'chunk' });
  };
  window.addEventListener('error', onError);
  window.addEventListener('unhandledrejection', onRejection);
  window.addEventListener('vite:preloadError', onPreloadError);
  return () => {
    window.removeEventListener('error', onError);
    window.removeEventListener('unhandledrejection', onRejection);
    window.removeEventListener('vite:preloadError', onPreloadError);
    if (state === installed) state = null;
  };
}
