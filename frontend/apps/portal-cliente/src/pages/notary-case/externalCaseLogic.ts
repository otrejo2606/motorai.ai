// Trámite externo (add-tramite-notarial-externo): reglas del formulario y de la invitación, sin React para probarlas.
// El servidor valida lo mismo (ExternalCaseService); aquí solo se evita un viaje con errores evidentes.

import {
  normalizeExternalPlate,
  type ExternalCaseRequest,
  type ExternalIdType,
  type ExternalPartyRequest,
  type TransferCostPayer,
} from '@motoria/api';
import { parseAmount } from './caseLogic';

/** Valor de la opción «No está en la lista» de marca y modelo. */
export const OTHER = '__other__';

export interface ExternalPartyDraft {
  fullName: string;
  idType: ExternalIdType;
  idNumber: string;
  email: string;
  phone: string;
}

export interface ExternalCaseDraft {
  plate: string;
  make: string;
  makeText: string;
  model: string;
  modelText: string;
  year: string;
  price: string;
  currency: 'CRC' | 'USD';
  costPayer: TransferCostPayer;
  seller: ExternalPartyDraft;
  buyer: ExternalPartyDraft;
  partiesAuthorized: boolean;
}

export type ExternalPartyField = 'fullName' | 'idNumber' | 'email' | 'phone';
export type ExternalCaseField =
  | 'plate'
  | 'make'
  | 'model'
  | 'year'
  | 'price'
  | 'partiesAuthorized'
  | 'sameParty'
  | `seller.${ExternalPartyField}`
  | `buyer.${ExternalPartyField}`;

const emptyParty = (): ExternalPartyDraft => ({ fullName: '', idType: 'NATIONAL_ID', idNumber: '', email: '', phone: '' });

export function emptyExternalCase(): ExternalCaseDraft {
  return {
    plate: '',
    make: '',
    makeText: '',
    model: '',
    modelText: '',
    year: '',
    price: '',
    currency: 'CRC',
    costPayer: 'BUYER',
    seller: emptyParty(),
    buyer: emptyParty(),
    partiesAuthorized: false,
  };
}

/** Número de identificación sin espacios ni guiones, en mayúsculas (como lo compara el servidor). */
export function normalizeIdNumber(value: string): string {
  return value.toUpperCase().replace(/[^A-Z0-9]/g, '');
}

export function isIdNumber(type: ExternalIdType, value: string): boolean {
  const number = normalizeIdNumber(value);
  if (type === 'NATIONAL_ID') return /^[1-9][0-9]{8}$/.test(number);
  if (type === 'RESIDENT_ID') return /^[0-9]{11,12}$/.test(number);
  return /^[A-Z0-9]{5,20}$/.test(number);
}

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const PHONE = /^\+?[0-9][0-9 ()-]{6,18}[0-9]$/;

function partyErrors(party: ExternalPartyDraft): ExternalPartyField[] {
  const errors: ExternalPartyField[] = [];
  if (party.fullName.trim().length < 3) errors.push('fullName');
  if (!isIdNumber(party.idType, party.idNumber)) errors.push('idNumber');
  if (!EMAIL.test(party.email.trim())) errors.push('email');
  if (party.phone.trim() !== '' && !PHONE.test(party.phone.trim())) errors.push('phone');
  return errors;
}

/** Campos con error. `sameParty`: vendedor y comprador con la misma identificación. */
export function validateExternalCase(draft: ExternalCaseDraft, maxYear: number): ExternalCaseField[] {
  const errors: ExternalCaseField[] = [];
  if (!/^[A-Z0-9]{3,12}$/.test(normalizeExternalPlate(draft.plate))) errors.push('plate');
  if (draft.make === '' || (draft.make === OTHER && draft.makeText.trim() === '')) errors.push('make');
  if (draft.model === '' || (draft.model === OTHER && draft.modelText.trim() === '')) errors.push('model');
  const year = Number(draft.year);
  if (!/^\d{4}$/.test(draft.year.trim()) || year < 1900 || year > maxYear) errors.push('year');
  const price = parseAmount(draft.price);
  if (price == null || price <= 0) errors.push('price');
  for (const field of partyErrors(draft.seller)) errors.push(`seller.${field}`);
  for (const field of partyErrors(draft.buyer)) errors.push(`buyer.${field}`);
  if (
    isIdNumber(draft.seller.idType, draft.seller.idNumber) &&
    draft.seller.idType === draft.buyer.idType &&
    normalizeIdNumber(draft.seller.idNumber) === normalizeIdNumber(draft.buyer.idNumber)
  ) {
    errors.push('sameParty');
  }
  if (!draft.partiesAuthorized) errors.push('partiesAuthorized');
  return errors;
}

function partyRequest(party: ExternalPartyDraft): ExternalPartyRequest {
  return {
    fullName: party.fullName.trim(),
    idType: party.idType,
    idNumber: normalizeIdNumber(party.idNumber),
    email: party.email.trim(),
    phone: party.phone.trim() || null,
  };
}

/** Cuerpo de la petición; `makeName` y `modelName` son los nombres del catálogo de la marca y el modelo elegidos. */
export function externalCaseRequest(draft: ExternalCaseDraft, makeName: string, modelName: string): ExternalCaseRequest {
  return {
    plate: normalizeExternalPlate(draft.plate),
    brand: (draft.make === OTHER ? draft.makeText : makeName).trim(),
    model: (draft.model === OTHER ? draft.modelText : modelName).trim(),
    year: Number(draft.year),
    declaredPrice: parseAmount(draft.price) ?? 0,
    currency: draft.currency,
    costPayer: draft.costPayer,
    seller: partyRequest(draft.seller),
    buyer: partyRequest(draft.buyer),
    partiesAuthorized: draft.partiesAuthorized,
  };
}

/** Enlace para compartir la invitación desde el WhatsApp del propio notario (Motoria no escribe a quien no lo pidió). */
export function whatsAppShareUrl(text: string, url: string): string {
  return 'https://wa.me/?text=' + encodeURIComponent(text + ' ' + url);
}

// ---------- Invitación: el token del enlace ----------

const TOKEN_KEY = 'motoria.transferInvite';

interface TokenStore {
  getItem(key: string): string | null;
  setItem(key: string, value: string): void;
  removeItem(key: string): void;
}

/**
 * El token llega en el fragmento (`/transfers/invite#<token>`). Se guarda en sessionStorage —solo esta pestaña, se borra
 * al cerrarla— para sobrevivir al inicio de sesión, y se quita de la dirección para que no quede en el historial.
 */
export function rememberInviteToken(token: string, store: TokenStore): void {
  if (token) store.setItem(TOKEN_KEY, token);
}

export function storedInviteToken(store: TokenStore): string {
  const token = store.getItem(TOKEN_KEY) ?? '';
  return /^[A-Za-z0-9_-]{20,100}$/.test(token) ? token : '';
}

export function forgetInviteToken(store: TokenStore): void {
  store.removeItem(TOKEN_KEY);
}
