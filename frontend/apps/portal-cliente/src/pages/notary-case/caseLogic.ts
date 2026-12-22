// Reglas de presentacion del expediente notarial (add-modulo-notarios), sin React para poder probarlas.

import type { CaseDetail, CaseDocument, CaseDocumentType, CaseSummary } from '@motoria/api';

export type CaseView = 'all' | 'agenda' | 'fees';

/** Agenda: firmas programadas por fecha. Honorarios: desde el pago de gastos en adelante. */
export function filterCases(items: CaseSummary[], view: CaseView): CaseSummary[] {
  if (view === 'agenda') {
    return items
      .filter((item) => item.scheduledAt != null)
      .sort((a, b) => (a.scheduledAt ?? '').localeCompare(b.scheduledAt ?? ''));
  }
  if (view === 'fees') {
    return items.filter((item) => ['FEES', 'SIGNATURE', 'REGISTRY', 'REGISTERED'].includes(item.stage));
  }
  return items;
}

/** El documento vigente de cada tipo (el ultimo subido). */
export function latestByType(documents: CaseDocument[]): Map<CaseDocumentType, CaseDocument> {
  const map = new Map<CaseDocumentType, CaseDocument>();
  for (const document of documents) {
    const found = map.get(document.type);
    if (!found || found.uploadedAt < document.uploadedAt) map.set(document.type, document);
  }
  return map;
}

/** Tipos a mostrar: los requeridos primero y despues cualquier otro que se haya subido. */
export function documentRows(detail: CaseDetail): CaseDocumentType[] {
  const extra = detail.documents.map((document) => document.type).filter((type) => !detail.requiredDocuments.includes(type));
  return [...detail.requiredDocuments, ...new Set(extra)];
}

/** La parte que ve el expediente (null para el notario o el backoffice). */
export function viewerParty(detail: CaseDetail): 'SELLER' | 'BUYER' | null {
  return detail.viewerRole === 'SELLER' || detail.viewerRole === 'BUYER' ? detail.viewerRole : null;
}

/** Estado de aceptacion de la parte que mira. */
export function myAcceptance(detail: CaseDetail) {
  const party = viewerParty(detail);
  return party ? (detail.acceptance.parties.find((item) => item.party === party) ?? null) : null;
}

/** Segundos que faltan para que venza el codigo (0 si ya vencio). */
export function secondsLeft(expiresAt: string | null | undefined, now: number): number {
  if (!expiresAt) return 0;
  return Math.max(0, Math.floor((Date.parse(expiresAt) - now) / 1000));
}

export function mmss(seconds: number): string {
  const minutes = Math.floor(seconds / 60);
  return minutes + ':' + String(seconds % 60).padStart(2, '0');
}

/** «2026-12-29» desde un input date, o null si esta vacio. */
export function isoDate(value: string): string | null {
  return /^\d{4}-\d{2}-\d{2}$/.test(value) ? value : null;
}

/** Montos escritos con espacios, puntos o comas: «18 500 000» o «18.500.000» → 18500000. */
export function parseAmount(value: string): number | null {
  const clean = value.replace(/[\s.₡¢]/g, '').replace(',', '.');
  if (clean === '') return null;
  const number = Number(clean);
  return Number.isFinite(number) && number >= 0 ? number : null;
}

/** Quien suele aportar cada documento (igual que CaseDocumentType.defaultParty del backend). */
export function defaultParty(type: CaseDocumentType): 'SELLER' | 'BUYER' | 'NOTARY' {
  if (type === 'BUYER_ID' || type === 'PRICE_PAYMENT_PROOF') return 'BUYER';
  if (type === 'SELLER_ID' || type === 'FINES_PAYMENT_PROOF') return 'SELLER';
  return 'NOTARY';
}
