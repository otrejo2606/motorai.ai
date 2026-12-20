// «Verificar otro carro» (modelo comercial, punto 6): arma el mensaje de WhatsApp para el numero oficial de Motoria.
// No hay llamada al backend: la solicitud la atiende el equipo (o el asistente) desde la API oficial de WhatsApp.

export type VerifyPlan = 'DIGITAL' | 'FULL';

export interface VerifyInput {
  link: string;
  plate: string;
}

export type VerifyError = 'needOne' | 'invalidLink' | null;

const MAX_LINK = 500;
const MAX_PLATE = 12;

export function normalizePlate(value: string): string {
  return value.toUpperCase().replace(/[^A-Z0-9-]/g, '').slice(0, MAX_PLATE);
}

export function validateVerify(input: VerifyInput): VerifyError {
  const link = input.link.trim();
  const plate = normalizePlate(input.plate);
  if (!link && !plate) return 'needOne';
  if (link && (!/^https?:\/\/\S+$/i.test(link) || link.length > MAX_LINK)) return 'invalidLink';
  return null;
}

/** Enlace wa.me con el texto prellenado; null si el numero no esta configurado. */
export function whatsappHref(number: string, lines: string[]): string | null {
  const digits = number.replace(/\D/g, '');
  if (digits.length < 8) return null;
  return 'https://wa.me/' + digits + '?text=' + encodeURIComponent(lines.filter(Boolean).join('\n'));
}
