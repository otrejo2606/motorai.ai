import type { ErrorResponse } from './types';

/** Error de API con el codigo estable del backend (ErrorResponse.code) para traducirlo con errors.CODIGO. */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  /** Codigos adicionales (reglas de publicacion y tomas de foto que faltan). */
  readonly details: string[];
  readonly violations: NonNullable<ErrorResponse['violations']>;

  constructor(
    status: number,
    code: string,
    message?: string,
    details?: ErrorResponse['details'],
    violations?: ErrorResponse['violations'],
  ) {
    super(message ?? code);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.details = Array.isArray(details) ? details.filter((item) => typeof item === 'string') : [];
    this.violations = Array.isArray(violations) ? violations : [];
  }
}

export type QueryValue = string | number | boolean | null | undefined;
/** Un valor o una lista; las listas viajan como parametro repetido (?brand=A&brand=B, add-busqueda-dinamica). */
export type QueryParam = QueryValue | readonly QueryValue[];

export interface ApiClientConfig {
  /** URL base del backend, desde VITE_API_BASE_URL. */
  baseUrl: string;
  /** Devuelve el token de acceso vigente, que vive solo en memoria. */
  getAccessToken: () => string | undefined;
  /**
   * Se llama cuando el backend rechaza el token enviado (401): la sesión guardada ya no vale (venció, se revocó o
   * Keycloak cambió sus claves). La app la descarta para que la persona vuelva a navegar como visitante.
   */
  onUnauthorized?: () => void;
  /**
   * Intenta renovar la sesión sin sacar a la persona de la página (signinSilent) cuando el backend rechaza el token.
   * Devuelve el token nuevo, o undefined si no se pudo. Se llama una sola vez por petición rechazada.
   */
  refreshAccessToken?: () => Promise<string | undefined>;
  /**
   * Contador que cambia cuando cambia la identidad de la sesión (otra persona, o de identificada a anónima). Una
   * respuesta pedida con token y recibida con otro valor se rechaza con SESSION_CHANGED en vez de entregarse.
   */
  getSessionEpoch?: () => number;
  /**
   * Tiempo máximo de una petición JSON en milisegundos, de principio a fin: incluye la lectura del cuerpo de la
   * respuesta (60 s por defecto; 0 lo desactiva).
   */
  timeoutMs?: number;
  /** Tiempo máximo cuando el cuerpo es un archivo (audio, etc.): 5 minutos por defecto; 0 lo desactiva. */
  uploadTimeoutMs?: number;
}

export const DEFAULT_TIMEOUT_MS = 60_000;
export const DEFAULT_UPLOAD_TIMEOUT_MS = 5 * 60_000;

/** Límite de tiempo de un intento: sigue activo hasta que se llama a clear(). */
class Deadline {
  readonly signal: AbortSignal | undefined;
  timedOut = false;
  private timer: ReturnType<typeof setTimeout> | undefined;

  constructor(timeoutMs: number) {
    if (!(timeoutMs > 0) || typeof AbortController === 'undefined') return;
    const controller = new AbortController();
    this.signal = controller.signal;
    this.timer = setTimeout(() => {
      this.timedOut = true;
      controller.abort();
    }, timeoutMs);
  }

  clear(): void {
    if (this.timer !== undefined) clearTimeout(this.timer);
    this.timer = undefined;
  }
}

/** Un intento de petición: la respuesta, su límite de tiempo y si viajó con token. */
interface Attempt {
  response: Response;
  deadline: Deadline;
  authenticated: boolean;
}

/** Métodos que se pueden repetir sin token tras un 401: solo lecturas, nunca una escritura. */
const RETRY_ANONYMOUS = new Set(['GET', 'HEAD']);

interface RequestOptions {
  query?: Record<string, QueryParam>;
  body?: unknown;
  /** Cuerpo tal cual (un CSV, o el audio grabado de una escena), con su Content-Type. */
  rawBody?: { text: string | Blob; contentType: string };
}

function statusToCode(status: number): string {
  if (status === 400) return 'VALIDATION_ERROR';
  if (status === 401) return 'UNAUTHORIZED';
  if (status === 403) return 'FORBIDDEN';
  if (status === 404) return 'NOT_FOUND';
  if (status === 409) return 'CONFLICT';
  if (status === 413) return 'MEDIA_TOO_LARGE';
  if (status === 429) return 'RATE_LIMIT_EXCEEDED';
  if (status >= 500) return 'INTERNAL_ERROR';
  return 'UNKNOWN';
}

/** Codifica un segmento de ruta para que un id nunca altere la ruta. */
export function seg(value: string | number): string {
  return encodeURIComponent(String(value));
}

export function buildQuery(query: Record<string, QueryParam> | undefined): string {
  if (!query) return '';
  const params = new URLSearchParams();
  for (const [key, raw] of Object.entries(query)) {
    const values: readonly QueryValue[] = Array.isArray(raw) ? raw : [raw as QueryValue];
    for (const value of values) {
      if (value === undefined || value === null || value === '') continue;
      params.append(key, String(value));
    }
  }
  const text = params.toString();
  return text ? '?' + text : '';
}

export class ApiClient {
  private readonly baseUrl: string;
  private readonly getAccessToken: () => string | undefined;
  private readonly onUnauthorized: (() => void) | undefined;
  private readonly refreshAccessToken: (() => Promise<string | undefined>) | undefined;
  private readonly timeoutMs: number;
  private readonly uploadTimeoutMs: number;
  private readonly getSessionEpoch: (() => number) | undefined;
  /** Renovación en curso, compartida por las peticiones que fallan a la vez. */
  private refreshing: Promise<string | undefined> | null = null;

  constructor(config: ApiClientConfig) {
    this.baseUrl = config.baseUrl.replace(/[/]+$/, '');
    this.getAccessToken = config.getAccessToken;
    this.onUnauthorized = config.onUnauthorized;
    this.refreshAccessToken = config.refreshAccessToken;
    this.timeoutMs = config.timeoutMs ?? DEFAULT_TIMEOUT_MS;
    this.uploadTimeoutMs = config.uploadTimeoutMs ?? DEFAULT_UPLOAD_TIMEOUT_MS;
    this.getSessionEpoch = config.getSessionEpoch;
  }

  /** Una sola renovación a la vez; nunca lanza: sin token nuevo devuelve undefined. */
  private refreshOnce(): Promise<string | undefined> {
    if (!this.refreshAccessToken) return Promise.resolve(undefined);
    if (!this.refreshing) {
      const refresh = this.refreshAccessToken;
      this.refreshing = (async () => {
        try {
          return await refresh();
        } catch {
          return undefined;
        } finally {
          this.refreshing = null;
        }
      })();
    }
    return this.refreshing;
  }

  /**
   * fetch con límite de tiempo (AbortController). fetch resuelve al llegar las cabeceras, así que el temporizador NO
   * se detiene aquí: sigue corriendo hasta que quien llama termina de leer el cuerpo (consume) o descarta la
   * respuesta (discard). Una petición o un cuerpo colgados terminan en TIMEOUT y no en espera infinita.
   */
  private async fetchWithTimeout(url: string, init: RequestInit, timeoutMs: number, authenticated: boolean): Promise<Attempt> {
    const deadline = new Deadline(timeoutMs);
    try {
      const response = await fetch(url, deadline.signal ? { ...init, signal: deadline.signal } : init);
      return { response, deadline, authenticated };
    } catch (error) {
      deadline.clear();
      if (deadline.timedOut) throw new ApiError(0, 'TIMEOUT');
      throw error;
    }
  }

  /** Lee el cuerpo dentro del mismo límite de la petición y detiene el temporizador al terminar. */
  private async consume<T>(attempt: Attempt, read: (response: Response) => Promise<T>): Promise<T> {
    try {
      return await read(attempt.response);
    } catch (error) {
      if (attempt.deadline.timedOut) throw new ApiError(0, 'TIMEOUT');
      throw error;
    } finally {
      attempt.deadline.clear();
    }
  }

  /** Respuesta que no se va a leer (un 401 que se repite, una sesión que cambió): libera el temporizador y la conexión. */
  private discard(attempt: Attempt): void {
    attempt.deadline.clear();
    void attempt.response.body?.cancel().catch(() => undefined);
  }

  private async errorFrom(attempt: Attempt): Promise<ApiError> {
    const { response } = attempt;
    let payload: Partial<ErrorResponse> | undefined;
    try {
      payload = await this.consume(attempt, (body) => body.json() as Promise<Partial<ErrorResponse>>);
    } catch (error) {
      if (error instanceof ApiError) return error;
      payload = undefined;
    }
    const code = payload && typeof payload.code === 'string' && payload.code ? payload.code : statusToCode(response.status);
    return new ApiError(response.status, code, payload?.message, payload?.details, payload?.violations);
  }

  /**
   * Una respuesta obtenida con el token de una sesión que ya no es la actual (la persona salió o cambió de cuenta
   * mientras la petición viajaba) no se entrega: trae datos de otra identidad y volvería a poblar la caché.
   */
  private assertSameSession(attempt: Attempt, epoch: number | undefined): void {
    if (attempt.authenticated && epoch !== undefined && this.getSessionEpoch?.() !== epoch) {
      throw new ApiError(0, 'SESSION_CHANGED');
    }
  }

  /**
   * Hace la petición; si se envió un token y el backend responde 401, primero intenta renovar la sesión una vez
   * (signinSilent) y repite la petición con el token nuevo. Si no se pudo renovar (o el token nuevo también se
   * rechaza), avisa que la sesión ya no vale y, si es una lectura, la repite una vez sin token: el catálogo público
   * no debe fallar por una sesión vieja guardada. Un 401 significa que el backend no procesó la petición, así que
   * repetir una escritura con el token nuevo no la duplica.
   */
  private async send(method: string, url: string, init: { headers: Record<string, string>; body?: string | Blob }): Promise<Attempt> {
    const token = this.getAccessToken();
    const timeoutMs = typeof init.body === 'string' || init.body === undefined ? this.timeoutMs : this.uploadTimeoutMs;
    const doFetch = (bearer: string | undefined) => {
      const headers = { ...init.headers };
      if (bearer) {
        headers['Authorization'] = 'Bearer ' + bearer;
      }
      return this.fetchWithTimeout(
        url,
        { method, headers, body: init.body, credentials: 'omit', cache: 'no-store' },
        timeoutMs,
        Boolean(bearer),
      );
    };
    let attempt: Attempt;
    try {
      attempt = await doFetch(token);
      if (attempt.response.status === 401 && token) {
        const renewed = await this.refreshOnce();
        if (renewed && renewed !== token) {
          this.discard(attempt);
          attempt = await doFetch(renewed);
        }
        if (attempt.response.status === 401) {
          this.onUnauthorized?.();
          if (RETRY_ANONYMOUS.has(method)) {
            this.discard(attempt);
            attempt = await doFetch(undefined);
          }
        }
      }
    } catch (error) {
      if (error instanceof ApiError) throw error;
      throw new ApiError(0, 'NETWORK_ERROR');
    }
    return attempt;
  }

  /** Lee el cuerpo de una respuesta correcta; un corte a mitad de la descarga es NETWORK_ERROR. */
  private async readBody<T>(attempt: Attempt, epoch: number | undefined, read: (response: Response) => Promise<T>): Promise<T> {
    let value: T;
    try {
      value = await this.consume(attempt, read);
    } catch (error) {
      if (error instanceof ApiError) throw error;
      throw new ApiError(0, 'NETWORK_ERROR');
    }
    this.assertSameSession(attempt, epoch);
    return value;
  }

  get<T>(path: string, query?: Record<string, QueryParam>): Promise<T> {
    return this.request<T>('GET', path, { query });
  }

  post<T>(path: string, body?: unknown): Promise<T> {
    return this.request<T>('POST', path, { body });
  }

  put<T>(path: string, body?: unknown): Promise<T> {
    return this.request<T>('PUT', path, { body });
  }

  patch<T>(path: string, body?: unknown): Promise<T> {
    return this.request<T>('PATCH', path, { body });
  }

  delete<T>(path: string): Promise<T> {
    return this.request<T>('DELETE', path, {});
  }

  /** Envia texto sin convertir a JSON (carga masiva por CSV, add-captacion-mercado). */
  sendText<T>(method: string, path: string, text: string, contentType: string): Promise<T> {
    return this.request<T>(method, path, { rawBody: { text, contentType } });
  }

  /** Envia un archivo binario sin convertir (la voz grabada de una escena, add-videos-redes). */
  sendBlob<T>(method: string, path: string, blob: Blob, contentType: string): Promise<T> {
    return this.request<T>(method, path, { rawBody: { text: blob, contentType } });
  }

  /** Descarga binaria con el token (por ejemplo el PDF del informe de inspeccion, F2). */
  async blob(path: string, query?: Record<string, QueryValue>): Promise<Blob> {
    const headers: Record<string, string> = { Accept: 'application/pdf, application/json' };
    const epoch = this.getSessionEpoch?.();
    const attempt = await this.send('GET', this.baseUrl + path + buildQuery(query), { headers });
    if (!attempt.response.ok) {
      throw await this.errorFrom(attempt);
    }
    return this.readBody(attempt, epoch, (response) => response.blob());
  }

  async request<T>(method: string, path: string, options: RequestOptions): Promise<T> {
    const headers: Record<string, string> = { Accept: 'application/json' };
    let body: string | Blob | undefined;
    if (options.rawBody) {
      headers['Content-Type'] = options.rawBody.contentType;
      body = options.rawBody.text;
    } else if (options.body !== undefined) {
      headers['Content-Type'] = 'application/json';
      body = JSON.stringify(options.body);
    }

    const epoch = this.getSessionEpoch?.();
    const attempt = await this.send(method, this.baseUrl + path + buildQuery(options.query), { headers, body });

    if (!attempt.response.ok) {
      throw await this.errorFrom(attempt);
    }

    if (attempt.response.status === 204) {
      this.discard(attempt);
      this.assertSameSession(attempt, epoch);
      return undefined as T;
    }
    const text = await this.readBody(attempt, epoch, (response) => response.text());
    if (!text) {
      return undefined as T;
    }
    return JSON.parse(text) as T;
  }
}
