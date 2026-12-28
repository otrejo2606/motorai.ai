/**
 * Canal para pedir la eliminación de la cuenta y de los datos (página /eliminar-mis-datos, Ley 8968; es también la URL
 * de «instrucciones de eliminación de datos» que piden Meta y Google).
 *
 * La página debe dar un contacto accionable: un correo (VITE_MOTORIA_PRIVACY_EMAIL) o el WhatsApp de Motoria
 * (VITE_MOTORIA_WHATSAPP). Este módulo valida esos valores y lo usan la página (config.ts) y el build (vite.config.ts):
 * la imagen de producción no se construye sin al menos un canal válido. No depende de Vite ni del navegador.
 */
export interface PrivacyChannelEnv {
  VITE_MOTORIA_PRIVACY_EMAIL?: string;
  VITE_MOTORIA_WHATSAPP?: string;
}

export interface PrivacyChannels {
  /** Correo válido o null. */
  email: string | null;
  /** Número de WhatsApp en formato internacional, solo dígitos, o null. */
  whatsapp: string | null;
}

// Un correo sencillo y seguro para un enlace mailto: sin espacios ni caracteres que alteren la URL (?, &, #, %).
const EMAIL = /^[A-Za-z0-9._+-]+@[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)+$/;
// E.164: de 8 a 15 dígitos con el código de país.
const WHATSAPP = /^[1-9]\d{7,14}$/;

export function privacyChannels(env: PrivacyChannelEnv): PrivacyChannels {
  const email = (env.VITE_MOTORIA_PRIVACY_EMAIL ?? '').trim();
  const whatsapp = (env.VITE_MOTORIA_WHATSAPP ?? '').replace(/\D/g, '');
  return {
    email: EMAIL.test(email) ? email : null,
    whatsapp: WHATSAPP.test(whatsapp) ? whatsapp : null,
  };
}

export function hasPrivacyChannel(channels: PrivacyChannels): boolean {
  return channels.email !== null || channels.whatsapp !== null;
}

export const PRIVACY_CHANNEL_MISSING =
  'La página /eliminar-mis-datos no tiene un canal para pedir la eliminación de datos: defina ' +
  'VITE_MOTORIA_PRIVACY_EMAIL (un correo válido) o VITE_MOTORIA_WHATSAPP (número internacional, solo dígitos). ' +
  'En deploy/prod son MOTORIA_PRIVACY_EMAIL y MOTORIA_WHATSAPP.';

export type PrivacyChannelCheck = { level: 'ok' } | { level: 'warn' | 'error'; message: string };

/**
 * Comprobación del build. Con `strict` (MOTORIA_REQUIRE_PRIVACY_CHANNEL=true, lo que pone el Dockerfile de la imagen
 * que se despliega) la falta de canal es un error y el build no termina; sin él (desarrollo, CI) es un aviso visible.
 */
export function checkPrivacyChannel(env: PrivacyChannelEnv, strict: boolean): PrivacyChannelCheck {
  if (hasPrivacyChannel(privacyChannels(env))) return { level: 'ok' };
  return { level: strict ? 'error' : 'warn', message: PRIVACY_CHANNEL_MISSING };
}
