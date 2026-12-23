import { DEFAULT_PAYMENT_FORM_ORIGINS, parseOriginList, type PaymentDestinations, type UploadLimits } from '@motoria/api';
import { DEFAULT_ROLES_CLAIM, type OidcSettings } from '@motoria/ui';
import { PRIVACY_CHANNEL_MISSING, hasPrivacyChannel, privacyChannels } from './privacyChannel';

const env = import.meta.env;

// Canal para pedir la eliminación de datos (página /eliminar-mis-datos): solo valores válidos llegan a la página.
const privacy = privacyChannels(env);
if (!hasPrivacyChannel(privacy) && env.MODE !== 'test') {
  // La imagen de producción no se construye sin canal (vite.config.ts); esto avisa en desarrollo y en builds sueltos.
  console.warn(PRIVACY_CHANNEL_MISSING);
}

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

// La tarifa de "que Motoria lo obtenga" (Vehicle.registryRequestFee) y la version de los textos de
// consentimiento (Consent.currentTextVersion) vienen del backend; no se configuran aqui.
export const appConfig = {
  apiBaseUrl: env.VITE_API_BASE_URL ?? '',
  /** Tiempo máximo de una petición al backend, en milisegundos (VITE_API_TIMEOUT_MS; 60 s si no se indica). */
  requestTimeoutMs: Number(env.VITE_API_TIMEOUT_MS) > 0 ? Number(env.VITE_API_TIMEOUT_MS) : 60_000,
  defaultLanguage: env.VITE_DEFAULT_LANGUAGE ?? 'es',
  country: env.VITE_DEFAULT_COUNTRY ?? 'CR',
  currency: env.VITE_CURRENCY === 'USD' ? 'USD' : 'CRC',
  pageSize: 12,
  /** Numero de WhatsApp de Motoria para «Verificar otro carro», solo digitos con codigo de pais (p. ej. 506XXXXXXXX). */
  whatsappNumber: (env.VITE_MOTORIA_WHATSAPP ?? '').replace(/\D/g, ''),
  /** Espacios de patrocinantes en la busqueda (columna derecha y tarjetas intercaladas); apagado por defecto. */
  sponsorsEnabled: env.VITE_SPONSORS_ENABLED === 'true',
  /**
   * Correo para solicitudes de eliminacion de datos (pagina /eliminar-mis-datos); vacio si no se definio o no es un
   * correo valido. La pagina necesita este correo o el WhatsApp de arriba (ver privacyChannel.ts).
   */
  privacyEmail: privacy.email ?? '',
  /** Aviso tecnico de configuracion incompleta: solo fuera del build de produccion. */
  showConfigWarnings: !env.PROD,
} as const;

/**
 * Reporte de errores de la interfaz (S03; packages/ui/src/errorReporting.ts). Apagado si VITE_ERROR_REPORT_URL está
 * vacía. Valor habitual: /api/client-errors (el backend de Motoria los escribe en su registro). Si se apunta a otro
 * colector propio (URL https), su origen debe estar en connect-src de la CSP (MOTORIA_CSP_EXTRA_CONNECT).
 * VITE_APP_VERSION es la versión de despliegue que acompaña a cada reporte.
 */
export const errorReporting = {
  endpoint: (env.VITE_ERROR_REPORT_URL ?? '').trim(),
  app: 'portal-cliente',
  release: (env.VITE_APP_VERSION ?? '').trim() || 'dev',
} as const;

/**
 * Destinos de pago permitidos (S01), por finalidad. Orígenes https separados por espacios:
 *   - VITE_PAYMENT_FORM_ORIGINS: destino del formulario firmado de la tarjeta. Debe ser la misma lista de `form-action`
 *     en la CSP (MOTORIA_CSP_PAYMENT_ORIGINS; deploy/prod/docker-compose.yml pasa esa misma variable al build). Vacía:
 *     CyberSource Secure Acceptance, pruebas y producción.
 *   - VITE_PAYMENT_CHECKOUT_ORIGINS: páginas de cobro externas (proveedor de redirección). Vacía: solo el propio portal.
 *   - VITE_PAYMENT_DOCUMENT_ORIGINS: comprobantes electrónicos alojados fuera del portal. Vacía: solo el propio portal.
 */
const paymentFormOrigins = parseOriginList(env.VITE_PAYMENT_FORM_ORIGINS);
export const paymentDestinations: PaymentDestinations = {
  form: paymentFormOrigins.length > 0 ? paymentFormOrigins : DEFAULT_PAYMENT_FORM_ORIGINS,
  checkout: parseOriginList(env.VITE_PAYMENT_CHECKOUT_ORIGINS),
  document: parseOriginList(env.VITE_PAYMENT_DOCUMENT_ORIGINS),
};

/** Pagina publica de eliminacion de datos (URL que piden Meta y Google para el inicio de sesion con redes sociales). */
export const DATA_DELETION_PATH = '/eliminar-mis-datos';
/** Documentos legales del portal (el tema de registro de Keycloak los enlaza por estas rutas). */
export const PRIVACY_PATH = '/privacidad';
export const TERMS_PATH = '/terminos';

export const SELLER_ROLES = ['SELLER', 'DEALER', 'ADMIN'];

/** Carga masiva por CSV (add-captacion-mercado, design D6). */
export const DEALER_ROLES = ['DEALER', 'ADMIN'];

/** Operador de un aliado (F2): agenda del dia y captura certificada. */
export const PARTNER_ROLES = ['PARTNER'];

/** Operador de un banco aliado (add-estudio-crediticio): solicitudes de precalificacion y condiciones de credito. */
export const BANK_ROLES = ['BANK'];

/**
 * Captura guiada de fotos (add-captura-guiada-fotos, design D8 y D9). MediaPipe Tasks Vision (paquete npm
 * @mediapipe/tasks-vision, version fija) y el modelo se sirven desde el propio origen (/assets/mediapipe/...; los copia
 * el build, ver vite.config.ts), asi la CSP del portal no admite CDN de terceros (solo 'self' y 'wasm-unsafe-eval').
 * VITE_MEDIAPIPE_BASE_URL vacia apaga la deteccion en el dispositivo (queda la silueta con captura manual). Si
 * VITE_MEDIAPIPE_MODEL_URL apunta a otro origen, la CSP debe admitir esa ruta exacta en connect-src
 * (MOTORIA_CSP_MEDIAPIPE_ORIGINS, por ejemplo https://storage.googleapis.com/mediapipe-models/).
 */
const DEFAULT_MEDIAPIPE_BASE_URL = '/assets/mediapipe/tasks-vision-0.10.14';
const DEFAULT_MEDIAPIPE_MODEL_URL = '/assets/mediapipe/models/efficientdet_lite0/float16/1/efficientdet_lite0.tflite';

export const captureConfig = {
  mediaPipe: {
    baseUrl: env.VITE_MEDIAPIPE_BASE_URL ?? DEFAULT_MEDIAPIPE_BASE_URL,
    modelUrl: env.VITE_MEDIAPIPE_MODEL_URL ?? DEFAULT_MEDIAPIPE_MODEL_URL,
  },
  /** La realidad aumentada (WebXR immersive-ar) solo se ofrece con esta bandera y si el navegador la soporta. */
  arEnabled: env.VITE_AR_ENABLED === 'true',
} as const;
