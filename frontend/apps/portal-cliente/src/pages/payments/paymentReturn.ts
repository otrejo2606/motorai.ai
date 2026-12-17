// Regreso desde la pagina de un cobro al flujo que lo origino (por ejemplo, el borrador del anuncio en /sell).
// La ruta viaja en ?returnTo= cuando el pago es interno y, ademas, se guarda en sessionStorage por cobro: el
// proveedor externo devuelve a /payments/{id} sin parametros propios.

const STORAGE_KEY = 'motoria.payment.return.';

/** Solo rutas internas del portal: empiezan por una barra, sin "//", barras invertidas ni caracteres de control. */
export function safeReturnPath(value: string | null | undefined): string | null {
  if (!value || value.length > 1000) return null;
  if (!value.startsWith('/') || value.startsWith('//')) return null;
  // eslint-disable-next-line no-control-regex
  if (/[\\\u0000-\u001f\u007f]/.test(value)) return null;
  try {
    const parsed = new URL(value, 'https://motoria.invalid');
    if (parsed.origin !== 'https://motoria.invalid') return null;
  } catch {
    return null;
  }
  return value;
}

/** Ruta del cobro con el regreso indicado (si es una ruta interna valida). */
export function paymentPath(chargeId: string, returnTo?: string): string {
  const base = '/payments/' + encodeURIComponent(chargeId);
  const safe = safeReturnPath(returnTo);
  return safe ? base + '?returnTo=' + encodeURIComponent(safe) : base;
}

/** Agrega returnTo a una ruta interna de pago que ya puede traer parametros. */
export function withReturnTo(path: string, returnTo: string): string {
  const safe = safeReturnPath(returnTo);
  if (!safe) return path;
  const url = new URL(path, 'https://motoria.invalid');
  url.searchParams.set('returnTo', safe);
  return url.pathname + url.search + url.hash;
}

export function rememberPaymentReturn(chargeId: string, returnTo: string): void {
  const safe = safeReturnPath(returnTo);
  if (!safe) return;
  try {
    window.sessionStorage.setItem(STORAGE_KEY + chargeId, safe);
  } catch {
    // Sin almacenamiento: queda el parametro de la URL, si lo hay.
  }
}

export function recallPaymentReturn(chargeId: string): string | null {
  try {
    return safeReturnPath(window.sessionStorage.getItem(STORAGE_KEY + chargeId));
  } catch {
    return null;
  }
}
