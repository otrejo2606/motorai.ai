import type { UploadLimits } from '@motoria/api';
import { DEFAULT_ROLES_CLAIM, type OidcSettings } from '@motoria/ui';

const env = import.meta.env;

function megabytes(value: string | undefined, fallback: number): number {
  const parsed = Number(value);
  return Number.isFinite(parsed) && parsed > 0 ? parsed * 1024 * 1024 : fallback * 1024 * 1024;
}

const origin = window.location.origin;

export const oidcSettings: OidcSettings = {
  authority: env.VITE_OIDC_AUTHORITY ?? '',
  clientId: env.VITE_OIDC_CLIENT_ID ?? '',
  redirectUri: env.VITE_OIDC_REDIRECT_URI ?? origin + '/callback',
  postLogoutRedirectUri: env.VITE_OIDC_POST_LOGOUT_REDIRECT_URI ?? origin + '/',
  scope: env.VITE_OIDC_SCOPE ?? 'openid profile email',
  rolesClaim: env.VITE_OIDC_ROLES_CLAIM ?? DEFAULT_ROLES_CLAIM,
};

export const uploadLimits: UploadLimits = {
  maxDocumentBytes: megabytes(env.VITE_MAX_DOCUMENT_MB, 10),
  maxPhotoBytes: megabytes(env.VITE_MAX_PHOTO_MB, 15),
};

const threshold = Number(env.VITE_CONFIDENCE_WARNING);

export const appConfig = {
  environmentLabel: env.VITE_ENVIRONMENT_LABEL ?? '',
  apiBaseUrl: env.VITE_API_BASE_URL ?? '',
  /** Tiempo máximo de una petición al backend, en milisegundos (VITE_API_TIMEOUT_MS; 60 s si no se indica). */
  requestTimeoutMs: Number(env.VITE_API_TIMEOUT_MS) > 0 ? Number(env.VITE_API_TIMEOUT_MS) : 60_000,
  defaultLanguage: env.VITE_DEFAULT_LANGUAGE ?? 'es',
  country: env.VITE_DEFAULT_COUNTRY ?? 'CR',
  currency: env.VITE_CURRENCY ?? 'CRC',
  confidenceWarning: Number.isFinite(threshold) && threshold > 0 && threshold <= 1 ? threshold : 0.85,
};

/**
 * Reporte de errores de la interfaz (S03; packages/ui/src/errorReporting.ts). Apagado si VITE_ERROR_REPORT_URL está
 * vacía. Valor habitual: /api/client-errors (el backend de Motoria los escribe en su registro). Si se apunta a otro
 * colector propio (URL https), su origen debe estar en connect-src de la CSP (MOTORIA_CSP_EXTRA_CONNECT).
 * VITE_APP_VERSION es la versión de despliegue que acompaña a cada reporte.
 */
export const errorReporting = {
  endpoint: (env.VITE_ERROR_REPORT_URL ?? '').trim(),
  app: 'backoffice',
  release: (env.VITE_APP_VERSION ?? '').trim() || 'dev',
} as const;

function httpsUrl(value: string | undefined, fallback: string): string {
  try {
    const url = new URL(value ?? fallback);
    return url.protocol === 'https:' ? url.toString() : fallback;
  } catch {
    return fallback;
  }
}

/**
 * Consultas publicas con las que el administrador verifica a mano a cada notario (add-inscripcion-notarios, design D3):
 * Direccion Nacional de Notariado, Colegio de Abogados y Abogadas de Costa Rica y la consulta publica de certificados
 * de firma digital (BCCR, Soporte Firma Digital). Las direcciones exactas de la consulta estan por confirmar por el
 * dueno (tasks 0.1); se configuran con VITE_DNN_LOOKUP_URL, VITE_BAR_LOOKUP_URL y VITE_SIGNATURE_LOOKUP_URL.
 */
export const notaryLookups = {
  dnn: httpsUrl(env.VITE_DNN_LOOKUP_URL, 'https://www.dnn.go.cr/'),
  bar: httpsUrl(env.VITE_BAR_LOOKUP_URL, 'https://www.abogados.or.cr/'),
  digitalSignature: httpsUrl(env.VITE_SIGNATURE_LOOKUP_URL, 'https://www.soportefirmadigital.com/'),
};

export const STAFF_ROLES = ['BACKOFFICE', 'ADMIN'];
export const ADMIN_ROLES = ['ADMIN'];
