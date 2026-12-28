// Codigo de referido (add-captacion-mercado, design D7). ?ref=CODIGO en cualquier URL del portal se guarda en
// localStorage hasta que el usuario inicia sesion; entonces se envia una vez a POST /me/referral y se borra. Solo se
// guarda el codigo (no es un dato personal ni un token).

export const REFERRAL_STORAGE_KEY = 'motoria.referralCode';

const REFERRAL_CODE = /^[A-Z0-9]{6,12}$/i;

/** Codigo valido en mayusculas, o null. */
export function normalizeReferralCode(value: string | null | undefined): string | null {
  if (typeof value !== 'string') return null;
  const code = value.trim();
  return REFERRAL_CODE.test(code) ? code.toUpperCase() : null;
}

function storage(): Storage | null {
  try {
    return typeof window !== 'undefined' ? window.localStorage : null;
  } catch {
    return null;
  }
}

/** Lee ?ref= de la URL y lo guarda si es valido. Devuelve el codigo guardado o null. */
export function captureReferralCode(search: string): string | null {
  const code = normalizeReferralCode(new URLSearchParams(search).get('ref'));
  if (!code) return null;
  try {
    storage()?.setItem(REFERRAL_STORAGE_KEY, code);
  } catch {
    // Sin almacenamiento: el codigo no se conserva.
  }
  return code;
}

/** Codigo pendiente (validado otra vez: el almacenamiento pudo cambiar). */
export function pendingReferralCode(): string | null {
  try {
    return normalizeReferralCode(storage()?.getItem(REFERRAL_STORAGE_KEY));
  } catch {
    return null;
  }
}

export function clearReferralCode(): void {
  try {
    storage()?.removeItem(REFERRAL_STORAGE_KEY);
  } catch {
    // Nada que borrar.
  }
}

/** Enlace de WhatsApp para compartir el enlace de referido. */
export function whatsappShareUrl(text: string): string {
  return 'https://wa.me/?text=' + encodeURIComponent(text);
}
