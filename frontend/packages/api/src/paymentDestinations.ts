// Destinos de pago permitidos (S01). La API entrega URL a las que el navegador debe ir (página de cobro), enviar un
// formulario (tarjeta) o enlazar (comprobante). Ninguna se usa sin pasar por aquí: una respuesta alterada o una
// configuración equivocada no debe poder llevar a la persona, con sus datos de pago, a otro sitio.
//
// Hay una lista por finalidad y entorno (variables VITE_PAYMENT_*_ORIGINS del build del portal):
//   - form:     destino del formulario firmado de la tarjeta. Debe coincidir con `form-action` de la CSP
//               (MOTORIA_CSP_PAYMENT_ORIGINS, frontend/nginx/18-motoria-csp.envsh). Por defecto, CyberSource.
//   - checkout: página de cobro externa de un proveedor de redirección. Vacía por defecto: el proveedor de
//               desarrollo y CyberSource cobran en una página del propio portal (/payments/<id>).
//   - document: comprobantes electrónicos alojados fuera del portal. Vacía por defecto.
// El propio origen del portal siempre vale para checkout y document, y se devuelve como ruta interna normalizada.

export type PaymentDestinationPurpose = 'checkout' | 'form' | 'document';

export type PaymentDestinations = Record<PaymentDestinationPurpose, readonly string[]>;

/**
 * Secure Acceptance de CyberSource, pruebas y producción: los mismos valores por defecto de `form-action` en
 * frontend/nginx/18-motoria-csp.envsh (una prueba del portal verifica que no se separen).
 */
export const DEFAULT_PAYMENT_FORM_ORIGINS: readonly string[] = [
  'https://testsecureacceptance.cybersource.com',
  'https://secureacceptance.cybersource.com',
];

const DEFAULTS: PaymentDestinations = { checkout: [], form: DEFAULT_PAYMENT_FORM_ORIGINS, document: [] };

let configured: PaymentDestinations = DEFAULTS;

/** Caracteres de control y barra invertida: el analizador de URL los descarta o los trata como «/». */
const UNSAFE_CHARACTERS = /[\u0000-\u001f\u007f\\]/;

/**
 * Lee una lista de orígenes separados por espacios o comas (el formato de MOTORIA_CSP_PAYMENT_ORIGINS). Solo quedan
 * orígenes https exactos: se descartan comodines, otros esquemas y texto que no sea una URL. De una URL con ruta se
 * toma su origen.
 */
export function parseOriginList(value: string | null | undefined): string[] {
  const origins: string[] = [];
  for (const entry of (value ?? '').split(/[\s,]+/)) {
    if (!entry || entry.includes('*')) continue;
    try {
      const parsed = new URL(entry);
      if (parsed.protocol === 'https:' && !parsed.username && !parsed.password && !origins.includes(parsed.origin)) {
        origins.push(parsed.origin);
      }
    } catch {
      // No es una URL: se ignora.
    }
  }
  return origins;
}

/**
 * Fija las listas del entorno (el portal la llama una vez al arrancar, con sus variables VITE_). Una finalidad que no
 * se indica conserva su valor por defecto. Cada entrada se valida como en parseOriginList.
 */
export function configurePaymentDestinations(config: Partial<PaymentDestinations>): void {
  const list = (purpose: PaymentDestinationPurpose) =>
    config[purpose] === undefined ? DEFAULTS[purpose] : parseOriginList(config[purpose].join(' '));
  configured = { checkout: list('checkout'), form: list('form'), document: list('document') };
}

/** Vuelve a los valores por defecto (pruebas). */
export function resetPaymentDestinations(): void {
  configured = DEFAULTS;
}

export function paymentDestinations(): PaymentDestinations {
  return configured;
}

function rejected(purpose: PaymentDestinationPurpose, where: string): null {
  // Solo el origen: la ruta y los parámetros de una URL de pago pueden llevar identificadores o firmas.
  console.warn('[motoria] destino de pago no permitido (' + purpose + '): ' + where);
  return null;
}

/**
 * Valida un destino de pago. Devuelve:
 *   - una ruta interna normalizada («/payments/abc?x=1») si apunta al propio portal (checkout y document);
 *   - la URL https completa si su origen está en la lista de esa finalidad;
 *   - null en cualquier otro caso (otro sitio, otro esquema, credenciales en la URL, «//host», barra invertida).
 *
 * `appOrigin` es window.location.origin. Todos los puntos de salida usan este mismo validador.
 */
export function safePaymentDestination(
  purpose: PaymentDestinationPurpose,
  url: string | null | undefined,
  appOrigin: string | null | undefined,
): string | null {
  if (!url) return null;
  if (UNSAFE_CHARACTERS.test(url)) return rejected(purpose, 'caracteres no permitidos');
  let parsed: URL;
  let own: string | null = null;
  try {
    own = appOrigin ? new URL(appOrigin).origin : null;
    parsed = own ? new URL(url, own) : new URL(url);
  } catch {
    return rejected(purpose, 'no es una URL');
  }
  if (parsed.username || parsed.password) return rejected(purpose, 'credenciales en la URL');

  if (own !== null && parsed.origin === own) {
    // El formulario de la tarjeta nunca se envía al propio portal: va al procesador.
    if (purpose === 'form') return rejected(purpose, 'el propio sitio');
    // «https://portal//otro.sitio/x» tiene la ruta «//otro.sitio/x», que al navegar es otro sitio.
    if (!parsed.pathname.startsWith('/') || parsed.pathname.startsWith('//')) return rejected(purpose, 'ruta interna no válida');
    return parsed.pathname + parsed.search + parsed.hash;
  }
  if (parsed.protocol !== 'https:') return rejected(purpose, parsed.protocol);
  if (!configured[purpose].includes(parsed.origin)) return rejected(purpose, parsed.origin);
  return parsed.href;
}
