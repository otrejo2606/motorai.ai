// «Verificar otro carro» (modelo comercial, punto 6). add-orden-verificacion: la via principal es una orden pagada en
// el portal (validateOrder); WhatsApp queda como alternativa (validateVerify y whatsappHref).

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

// ---------- Orden pagada (add-orden-verificacion) ----------

export interface OrderInput {
  plate: string;
  link: string;
  level: 'BASIC' | 'FULL';
  contactName: string;
  contactPhone: string;
  contactEmail: string;
  ownerConsent: boolean;
}

export type OrderField = 'plate' | 'link' | 'name' | 'phone' | 'email' | 'consent';

/** Mismas reglas que el backend (VerificationPlate y VerificationOrderService). Devuelve los campos con error. */
export function validateOrder(input: OrderInput): OrderField[] {
  const errors: OrderField[] = [];
  const plate = normalizePlate(input.plate);
  if (plate.length < 3 || !/\d/.test(plate)) errors.push('plate');
  const link = input.link.trim();
  if (link && (!/^https?:\/\/\S+$/i.test(link) || link.length > MAX_LINK)) errors.push('link');
  if (input.contactName.trim().length < 2) errors.push('name');
  if (input.contactPhone.replace(/\D/g, '').length < 8) errors.push('phone');
  const email = input.contactEmail.trim();
  if (email && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) errors.push('email');
  if (input.level === 'FULL' && !input.ownerConsent) errors.push('consent');
  return errors;
}
