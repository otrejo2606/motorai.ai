// Expediente notarial del traspaso (add-modulo-notarios): tipos alineados con
// backend/src/main/java/ai/motoria/notary/dto/NotaryCaseDtos.java y llamadas del notario (/notary/cases), de las partes
// (/transfers/{id}/case), de las plantillas de escritura y del backoffice (/backoffice/notary-cases).
//
// Aceptar el borrador con un codigo de un solo uso NO es firmar la escritura (Ley 8454): solo deja constancia de que la
// parte leyo y acepto esa version del borrador.

import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import type { TransferCostPayer, TransferNotary, TransferStatus } from './appointments';
import type { IsoDate, IsoDateTime, Uuid } from './types';

// ---------- Catalogos ----------

/** Las ocho etapas del expediente, en orden. */
export const CASE_STAGES = [
  'FILE',
  'DOCUMENTS',
  'DRAFT',
  'ACCEPTANCE',
  'FEES',
  'SIGNATURE',
  'REGISTRY',
  'REGISTERED',
] as const;
export type CaseStage = (typeof CASE_STAGES)[number];

export const CHECK_KINDS = [
  'SELLER_IDENTITY',
  'BUYER_IDENTITY',
  'LIENS',
  'MARCHAMO',
  'FINES',
  'VIN',
  'TIVE',
  'PRICE_PAYMENT',
] as const;
export type CheckKind = (typeof CHECK_KINDS)[number];

export const CHECK_STATUSES = ['OK', 'WARNING', 'PENDING'] as const;
export type CheckStatus = (typeof CHECK_STATUSES)[number];

export const CASE_DOCUMENT_TYPES = [
  'SELLER_ID',
  'BUYER_ID',
  'REGISTRY_CERTIFICATE',
  'PRICE_PAYMENT_PROOF',
  'LEGAL_ENTITY_CERTIFICATE',
  'SPECIAL_POWER',
  'FINES_PAYMENT_PROOF',
  'OTHER',
] as const;
export type CaseDocumentType = (typeof CASE_DOCUMENT_TYPES)[number];

export const OTP_CHANNELS = ['SMS', 'WHATSAPP', 'EMAIL'] as const;
export type OtpChannel = (typeof OTP_CHANNELS)[number];

export const SIGNING_MODES = ['IN_PERSON', 'DIGITAL'] as const;
export type SigningMode = (typeof SIGNING_MODES)[number];

export const CASE_ACTIONS = [
  'VIEWED',
  'DOWNLOADED_DRAFT',
  'DOWNLOADED_DOCUMENT',
  'TERMS_UPDATED',
  'CHECK_UPDATED',
  'DOCUMENT_UPLOADED',
  'DOCUMENT_REVIEWED',
  'DRAFT_VERSION_CREATED',
  'DRAFT_SENT',
  'ACCEPTANCES_INVALIDATED',
  'CODE_SENT',
  'CODE_FAILED',
  'DRAFT_ACCEPTED',
  'CHANGE_REQUESTED',
  'CHANGE_RESOLVED',
  'FEES_CHECKOUT_OPENED',
  'FEES_PAID',
  'INVOICE_RECORDED',
  'SIGNING_SCHEDULED',
  'DEED_SIGNED',
  'REGISTRY_PRESENTED',
  'REGISTRY_DEFECTIVE',
  'REGISTRY_REGISTERED',
  'NOTARY_REASSIGNED',
  'CANCELLED',
  'EXTERNAL_CASE_OPENED',
  'PARTY_INVITED',
  'PARTY_LINKED',
] as const;
export type CaseAction = (typeof CASE_ACTIONS)[number];

export const CASE_ROLES = ['SELLER', 'BUYER', 'NOTARY', 'MOTORIA'] as const;
export type CaseRole = (typeof CASE_ROLES)[number];

export type CaseParty = 'SELLER' | 'BUYER';
export type DocumentReview = 'PENDING' | 'APPROVED' | 'REJECTED';
export type AcceptanceState = 'ACCEPTED' | 'CHANGES_REQUESTED' | 'PENDING';
/**
 * DUE/PENDING/PAID: cuota del expediente en curso. Tras una cancelación: REFUNDED (devuelta), HELD (honorarios
 * retenidos a la espera de la decisión de Motoria) y RETAINED (honorarios que conserva la notaría).
 */
export type FeeShareStatus = 'DUE' | 'PENDING' | 'PAID' | 'REFUNDED' | 'HELD' | 'RETAINED';
/** PENDING: honorarios fuera del rango del arancel a la espera de Motoria; APPROVED: aprobados. */
export type FeeReviewStatus = 'PENDING' | 'APPROVED';
export type RegistryAction = 'PRESENT' | 'DEFECTIVE' | 'REGISTER';

/** Acciones que la vista permite al usuario actual (las decide el servidor por rol y estado). */
export type CaseActionKey =
  | 'EDIT_TERMS'
  | 'CHECKS'
  | 'DOCUMENTS'
  | 'EDIT_DRAFT'
  | 'SEND_DRAFT'
  | 'RECORD_PAYMENT'
  | 'INVOICE'
  | 'SCHEDULE'
  | 'SIGN'
  | 'PRESENT'
  | 'DEFECTIVE'
  | 'REGISTER'
  | 'REASSIGN'
  | 'CANCEL'
  | 'ACCEPT'
  | 'REQUEST_CHANGE'
  | 'PAY_FEES'
  | 'REVIEW_FEES'
  | 'DECIDE_HELD_FEES'
  | 'RESEND_INVITE';

/**
 * Origen del expediente (add-tramite-notarial-externo). LISTING: nació de una venta en Motoria. EXTERNAL: lo abrió el
 * notario para un vehículo que no se vendió en Motoria; el vehículo y las partes son lo que el notario declaró y
 * Motoria no verificó nada de ese vehículo.
 */
export const TRANSFER_ORIGINS = ['LISTING', 'EXTERNAL'] as const;
export type TransferOrigin = (typeof TRANSFER_ORIGINS)[number];

export const EXTERNAL_ID_TYPES = ['NATIONAL_ID', 'RESIDENT_ID', 'PASSPORT'] as const;
export type ExternalIdType = (typeof EXTERNAL_ID_TYPES)[number];

export type InviteState = 'PENDING' | 'EXPIRED' | 'LINKED';

// ---------- Vistas ----------

export interface CaseSummary {
  id: Uuid;
  caseNumber: string | null;
  title: string | null;
  plate: string | null;
  status: TransferStatus;
  stage: CaseStage;
  scheduledAt: IsoDateTime | null;
  acceptedCount: number;
  reviewVersion: number | null;
  openChangeRequests: number;
  documentsToReview: number;
  sellerName: string | null;
  buyerName: string | null;
  notaryName: string | null;
  statusChangedAt: IsoDateTime | null;
  createdAt: IsoDateTime;
  /** Ausente equivale a LISTING. */
  origin?: TransferOrigin;
  /** Cuántas de las dos partes ya entraron al expediente (siempre 2 en uno nacido de una venta en Motoria). */
  partiesLinked?: number;
}

export interface CaseVehicle {
  plate: string | null;
  brand: string | null;
  style: string | null;
  model: string | null;
  year: string | null;
  vin: string | null;
  color: string | null;
  listingPrice: number | null;
  listingCurrency: string | null;
}

export interface CaseContact {
  fullName: string | null;
  phone: string | null;
  email: string | null;
}

export interface CasePartyView {
  role: CaseParty;
  fullName: string | null;
  idType: string | null;
  /** Completo solo para el notario con consentimiento vigente; para los demas, enmascarado. */
  idNumber: string | null;
  identityVerified: boolean;
  consentInForce: boolean;
  contact: CaseContact | null;
  /** false: parte de un expediente externo que aún no acepta la invitación (sus datos son los que declaró el notario). */
  linked?: boolean;
}

/** Invitación de una parte de un expediente externo; solo la ven la notaría y Motoria. */
export interface CaseInvite {
  party: CaseParty;
  state: InviteState;
  email: string | null;
  phone: string | null;
  lastSentAt: IsoDateTime | null;
  expiresAt: IsoDateTime;
  sendsLeft: number;
  linkedAt: IsoDateTime | null;
}

/** Enlace de una invitación: el servidor lo entrega una sola vez (guarda solo su huella). */
export interface InviteLink {
  party: CaseParty;
  url: string;
  expiresAt: IsoDateTime;
  /** Motoria también lo envió al correo de la parte. */
  emailed: boolean;
}

export interface ExternalCaseCreated {
  id: Uuid;
  caseNumber: string | null;
  invites: InviteLink[];
}

/** Lo que una persona ve de una invitación antes de aceptarla. LINKED: esta misma cuenta ya la usó. */
export interface InvitePreview {
  state: 'OPEN' | 'LINKED';
  transferId: Uuid | null;
  caseNumber: string | null;
  party: CaseParty;
  invitedName: string | null;
  maskedIdNumber: string | null;
  notaryName: string | null;
  officeName: string | null;
  plate: string | null;
  brand: string | null;
  model: string | null;
  year: number | null;
  consentVersion: string;
  expiresAt: IsoDateTime | null;
}

export interface InviteAccepted {
  transferId: Uuid;
  party: CaseParty;
}

export interface CaseTerms {
  agreedPrice: number | null;
  fiscalValue: number | null;
  costPayer: TransferCostPayer;
  feeOverride: number | null;
  feeOverrideReason: string | null;
  feeReviewStatus: FeeReviewStatus | null;
  feeReviewNote: string | null;
  /** Aviso de precio pactado muy por debajo del valor fiscal (add-valor-fiscal-estadisticas); solo notaría y Motoria. */
  fiscalCheck?: FiscalPriceCheck | null;
}

export type FiscalPriceCheckStatus = 'OK' | 'BELOW_FLOOR' | 'BELOW_EXPECTED';

export interface FiscalPriceCheck {
  status: FiscalPriceCheckStatus;
  /** Precio pactado / valor fiscal. */
  ratio: number;
  expectedMedianRatio: number | null;
  expectedP25Ratio: number | null;
  samples: number | null;
  scope: string | null;
}

export interface CaseCheck {
  kind: CheckKind;
  status: CheckStatus;
  source: string | null;
  detail: string | null;
  evidenceDocumentId: Uuid | null;
  checkedAt: IsoDateTime | null;
}

export interface CaseDocument {
  id: Uuid;
  type: CaseDocumentType;
  party: CaseParty | 'NOTARY';
  reviewStatus: DocumentReview;
  rejectionReason: string | null;
  uploadedAt: IsoDateTime;
  reviewedAt: IsoDateTime | null;
  mine: boolean;
}

export interface DraftVersion {
  version: number;
  createdAt: IsoDateTime;
  changeNote: string | null;
  pdfSha256: string;
  pdfSize: number;
  sent: boolean;
}

export interface CaseDraft {
  latestVersion: number | null;
  reviewVersion: number | null;
  reviewSentAt: IsoDateTime | null;
  body: string | null;
  bodyVersion: number | null;
  pendingFields: string[];
  versions: DraftVersion[];
  editable: boolean;
}

export interface PartyAcceptance {
  party: CaseParty;
  state: AcceptanceState;
  at: IsoDateTime | null;
  channel: OtpChannel | null;
  maskedDestination: string | null;
  pdfSha256: string | null;
  comment: string | null;
}

export interface CodeChallenge {
  channel: OtpChannel;
  maskedDestination: string | null;
  expiresAt: IsoDateTime;
  remainingAttempts: number;
  remainingSends: number;
}

export interface ChannelOption {
  channel: OtpChannel;
  maskedDestination: string | null;
}

export interface CaseAcceptance {
  version: number | null;
  pdfSha256: string | null;
  parties: PartyAcceptance[];
  code: CodeChallenge | null;
  channels: OtpChannel[];
  options: ChannelOption[];
}

export interface FeeShare {
  party: CaseParty;
  amount: number;
  status: FeeShareStatus;
  /** Cuota cobrada en línea (para la decisión sobre honorarios retenidos); null si aún no hay cobro. */
  feeChargeId: Uuid | null;
  retainedAmount: number | null;
}

export interface CaseFees {
  base: number | null;
  referenceFees: number | null;
  notaryFees: number | null;
  vatPct: number | null;
  vat: number | null;
  transferTaxPct: number | null;
  transferTax: number | null;
  registryAndStamps: number | null;
  total: number | null;
  currency: string;
  payer: TransferCostPayer;
  feeOverrideReason: string | null;
  source: string | null;
  shares: FeeShare[];
  myShare: number | null;
  paidAt: IsoDateTime | null;
  paidVia: string | null;
  invoiceNumber: string | null;
}

export interface CaseSigning {
  mode: SigningMode;
  scheduledAt: IsoDateTime | null;
  place: string | null;
  deedNumber: string | null;
  protocolRef: string | null;
  signedOn: IsoDate | null;
  /** La firma digital (GAUDI) solo se habilita cuando el convenio con el BCCR y la normativa lo permitan. */
  digitalAvailable: boolean;
}

export interface CaseRegistry {
  presentationNumber: string | null;
  presentedOn: IsoDate | null;
  defects: string | null;
  defectNotedOn: IsoDate | null;
  registeredOn: IsoDate | null;
}

export interface ChangeRequest {
  id: Uuid;
  version: number;
  party: CaseParty;
  comment: string;
  createdAt: IsoDateTime;
  resolvedAt: IsoDateTime | null;
  resolution: string | null;
}

export interface CaseDetail {
  id: Uuid;
  caseNumber: string | null;
  title: string | null;
  status: TransferStatus;
  stage: CaseStage;
  viewerRole: CaseRole;
  createdAt: IsoDateTime;
  statusChangedAt: IsoDateTime | null;
  cancellationReason: string | null;
  vehicle: CaseVehicle;
  seller: CasePartyView;
  buyer: CasePartyView;
  notary: TransferNotary | null;
  terms: CaseTerms;
  checks: CaseCheck[];
  documents: CaseDocument[];
  requiredDocuments: CaseDocumentType[];
  draft: CaseDraft;
  acceptance: CaseAcceptance;
  fees: CaseFees;
  signing: CaseSigning;
  registry: CaseRegistry;
  changeRequests: ChangeRequest[];
  eventCount: number;
  actions: CaseActionKey[];
  /** Ausente equivale a LISTING. */
  origin?: TransferOrigin;
  /** Invitaciones de un expediente externo (vacío para las partes y para los expedientes de una venta en Motoria). */
  invites?: CaseInvite[];
}

export interface CaseEvent {
  occurredAt: IsoDateTime;
  actorRole: CaseRole | 'SYSTEM';
  action: CaseAction;
  detail: string | null;
  mine: boolean;
}

export interface DiffPart {
  op: 'SAME' | 'ADDED' | 'REMOVED';
  text: string;
}

export interface DraftDiff {
  from: number;
  to: number;
  parts: DiffPart[];
}

export interface SignedUrl {
  url: string;
  expiresAt: IsoDateTime;
}

export interface FeesCheckout {
  chargeId: Uuid;
  checkoutUrl: string;
  amount: number;
  currency: string;
}

export interface DeedTemplate {
  id: Uuid;
  name: string;
  description: string | null;
  body: string;
  global: boolean;
  active: boolean;
  revision: number;
  mine: boolean;
  updatedAt: IsoDateTime;
}

// ---------- Peticiones ----------

export interface TermsRequest {
  agreedPrice?: number | null;
  fiscalValue?: number | null;
  costPayer?: TransferCostPayer | null;
  feeOverride?: number | null;
  feeOverrideReason?: string | null;
}

export interface CheckRequest {
  status: CheckStatus;
  detail?: string;
  evidenceDocumentId?: Uuid | null;
}

export interface CaseDocumentRequest {
  type: CaseDocumentType;
  party?: CaseParty | 'NOTARY';
  mediaId: Uuid;
}

export interface DraftRequest {
  body: string;
  templateId?: Uuid | null;
  changeNote?: string;
}

export interface ScheduleRequest {
  scheduledAt: IsoDateTime;
  place?: string;
}

export interface SignRequest {
  deedNumber: string;
  protocolRef?: string;
  signedOn: IsoDate;
}

export interface RegistryRequest {
  action: RegistryAction;
  presentationNumber?: string;
  date: IsoDate;
  defects?: string;
}

export interface ExternalPartyRequest {
  fullName: string;
  idType: ExternalIdType;
  idNumber: string;
  email: string;
  phone?: string | null;
}

export interface ExternalCaseRequest {
  plate: string;
  brand: string;
  model: string;
  year: number;
  declaredPrice: number;
  currency: 'CRC' | 'USD';
  costPayer: TransferCostPayer;
  seller: ExternalPartyRequest;
  buyer: ExternalPartyRequest;
  /** El notario declara que las partes le encargaron el trámite y autorizaron compartir sus datos con Motoria. */
  partiesAuthorized: boolean;
}

export interface TemplateRequest {
  name: string;
  description?: string;
  body: string;
  active?: boolean;
}

// ---------- Utilidades puras ----------

/** Placa como la guarda el servidor: mayúsculas, sin espacios ni guiones. */
export function normalizeExternalPlate(value: string): string {
  return value.toUpperCase().replace(/[^A-Z0-9]/g, '');
}

/**
 * Token de una invitación tomado del fragmento de la dirección (`#<token>`): el fragmento no viaja al servidor ni queda
 * en sus bitácoras. Devuelve '' si no tiene la forma de un token.
 */
export function inviteTokenFromHash(hash: string): string {
  const token = hash.replace(/^#/, '').trim();
  return /^[A-Za-z0-9_-]{20,100}$/.test(token) ? token : '';
}

/** true si el expediente lo abrió un notario para un vehículo que no se vendió en Motoria. */
export function isExternalCase(item: { origin?: TransferOrigin } | null | undefined): boolean {
  return item?.origin === 'EXTERNAL';
}

/** Posicion de la etapa (0 a 7) para el indicador de avance. */
export function stageIndex(stage: CaseStage): number {
  return CASE_STAGES.indexOf(stage);
}

/** Cuantas partes aceptaron la version en revision. */
export function acceptedCount(acceptance: CaseAcceptance): number {
  return acceptance.parties.filter((party) => party.state === 'ACCEPTED').length;
}

/** Huella corta para mostrar: los primeros 8 y los ultimos 4 caracteres del SHA-256. */
export function shortHash(sha: string | null | undefined): string {
  if (!sha) return '';
  return sha.length <= 14 ? sha : sha.slice(0, 8) + '…' + sha.slice(-4);
}

/** Solo seis digitos; lo demas se descarta (pegar «482 913» funciona). */
export function normalizeCode(value: string): string {
  return value.replace(/\D/g, '').slice(0, 6);
}

// ---------- Claves ----------

export const notaryCaseKeys = {
  list: (stage: CaseStage | '', due: boolean) => ['notary', 'cases', stage, due] as const,
  detail: (id: Uuid) => ['notary', 'case', id] as const,
  events: (id: Uuid) => ['notary', 'case', id, 'events'] as const,
  diff: (id: Uuid, from: number, to: number) => ['notary', 'case', id, 'diff', from, to] as const,
  party: (transferId: Uuid) => ['transfer-case', transferId] as const,
  partyDiff: (transferId: Uuid, version: number | null) => ['transfer-case', transferId, 'diff', version] as const,
  partyEvents: (transferId: Uuid) => ['transfer-case', transferId, 'events'] as const,
  templates: (scope: 'notary' | 'backoffice') => [scope, 'deed-templates'] as const,
  variables: () => ['deed-template-variables'] as const,
  backofficeCase: (id: Uuid) => ['backoffice', 'notary-case', id] as const,
  backofficeEvents: (id: Uuid) => ['backoffice', 'notary-case', id, 'events'] as const,
};

function caseUrl(id: Uuid): string {
  return '/notary/cases/' + seg(id);
}

function partyUrl(transferId: Uuid): string {
  return '/transfers/' + seg(transferId) + '/case';
}

// ---------- Notario ----------

export function useNotaryCases(stage: CaseStage | '', due: boolean) {
  const client = useApiClient();
  return useQuery({
    queryKey: notaryCaseKeys.list(stage, due),
    queryFn: () => client.get<CaseSummary[]>('/notary/cases', { stage: stage || undefined, due: due || undefined }),
    placeholderData: (previous) => previous,
  });
}

export function useNotaryCase(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: notaryCaseKeys.detail(id ?? ''),
    enabled: Boolean(id),
    queryFn: () => client.get<CaseDetail>(caseUrl(id as Uuid)),
  });
}

export function useNotaryCaseEvents(id: Uuid | undefined, enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: notaryCaseKeys.events(id ?? ''),
    enabled: Boolean(id) && enabled,
    queryFn: () => client.get<CaseEvent[]>(caseUrl(id as Uuid) + '/events'),
  });
}

export function useNotaryDraftDiff(id: Uuid | undefined, from: number | null, to: number | null) {
  const client = useApiClient();
  return useQuery({
    queryKey: notaryCaseKeys.diff(id ?? '', from ?? 0, to ?? 0),
    enabled: Boolean(id) && from != null && to != null && from > 0 && to > from,
    queryFn: () => client.get<DraftDiff>(caseUrl(id as Uuid) + '/drafts/diff', { from: from ?? 0, to: to ?? 0 }),
  });
}

/** Todas las acciones del notario devuelven el expediente actualizado y lo guardan en la cache. */
export function useNotaryCaseAction(id: Uuid) {
  const client = useApiClient();
  const queryClient = useQueryClient();
  const done = (detail: CaseDetail) => {
    queryClient.setQueryData(notaryCaseKeys.detail(id), detail);
    void queryClient.invalidateQueries({ queryKey: ['notary', 'cases'] });
    void queryClient.invalidateQueries({ queryKey: notaryCaseKeys.events(id) });
  };
  const url = caseUrl(id);
  return {
    terms: useMutation({ mutationFn: (body: TermsRequest) => client.put<CaseDetail>(url + '/terms', body), onSuccess: done }),
    check: useMutation({
      mutationFn: ({ kind, body }: { kind: CheckKind; body: CheckRequest }) =>
        client.post<CaseDetail>(url + '/checks/' + seg(kind), body),
      onSuccess: done,
    }),
    upload: useMutation({
      mutationFn: (body: CaseDocumentRequest) => client.post<CaseDetail>(url + '/documents', body),
      onSuccess: done,
    }),
    review: useMutation({
      mutationFn: ({ documentId, approved, reason }: { documentId: Uuid; approved: boolean; reason?: string }) =>
        client.post<CaseDetail>(url + '/documents/' + seg(documentId) + '/review', { approved, reason }),
      onSuccess: done,
    }),
    generate: useMutation({
      mutationFn: (templateId: Uuid) => client.post<{ body: string }>(url + '/drafts/generate', { templateId }),
    }),
    saveDraft: useMutation({
      mutationFn: (body: DraftRequest) => client.post<CaseDetail>(url + '/drafts', body),
      onSuccess: done,
    }),
    sendDraft: useMutation({
      mutationFn: (version: number) => client.post<CaseDetail>(url + '/drafts/' + version + '/send'),
      onSuccess: done,
    }),
    resolveChange: useMutation({
      mutationFn: ({ requestId, resolution }: { requestId: Uuid; resolution?: string }) =>
        client.post<CaseDetail>(url + '/change-requests/' + seg(requestId) + '/resolve', { resolution }),
      onSuccess: done,
    }),
    offlinePayment: useMutation({
      mutationFn: (reference: string) => client.post<CaseDetail>(url + '/fees/offline', { reference }),
      onSuccess: done,
    }),
    invoice: useMutation({
      mutationFn: (invoiceNumber: string) => client.put<CaseDetail>(url + '/invoice', { invoiceNumber }),
      onSuccess: done,
    }),
    schedule: useMutation({
      mutationFn: (body: ScheduleRequest) => client.post<CaseDetail>(url + '/signing', body),
      onSuccess: done,
    }),
    sign: useMutation({ mutationFn: (body: SignRequest) => client.post<CaseDetail>(url + '/deed', body), onSuccess: done }),
    registry: useMutation({
      mutationFn: (body: RegistryRequest) => client.post<CaseDetail>(url + '/registry', body),
      onSuccess: done,
    }),
    /** Solo expedientes externos: el notario cancela el que abrió. */
    cancel: useMutation({
      mutationFn: (reason: string) => client.post<CaseDetail>(url + '/cancel', { reason }),
      onSuccess: done,
    }),
    /** Enlace nuevo para una parte que aún no entra; el anterior deja de servir. */
    resendInvite: useMutation({
      mutationFn: ({ party, email, phone }: { party: CaseParty; email?: string; phone?: string }) =>
        client.post<InviteLink>(url + '/invites/' + seg(party) + '/resend', { email: email || null, phone: phone || null }),
      onSuccess: () => {
        void queryClient.invalidateQueries({ queryKey: notaryCaseKeys.detail(id) });
        void queryClient.invalidateQueries({ queryKey: notaryCaseKeys.events(id) });
      },
    }),
  };
}

/** Abre un expediente para un vehículo que no se vendió en Motoria (add-tramite-notarial-externo). */
export function useOpenExternalCase() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: ExternalCaseRequest) => client.post<ExternalCaseCreated>('/notary/cases/external', body),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['notary', 'cases'] }),
  });
}

// ---------- Invitación de una parte (expediente externo) ----------

/** El token viaja en el cuerpo, nunca en la dirección de la petición. */
export function useInvitePreview(token: string, enabled: boolean) {
  const client = useApiClient();
  return useQuery({
    // La clave no lleva el token: basta su largo para distinguir «sin token».
    queryKey: ['transfer-invite', 'preview', token.length] as const,
    enabled: enabled && token !== '',
    retry: false,
    staleTime: 0,
    gcTime: 0,
    queryFn: () => client.post<InvitePreview>('/transfer-invites/preview', { token }),
  });
}

export function useAcceptInvite() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: { token: string; consentVersion: string }) =>
      client.post<InviteAccepted>('/transfer-invites/accept', {
        token: input.token,
        consent: true,
        consentVersion: input.consentVersion,
      }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['transfers'] }),
  });
}

/** URL firmada y de vida corta; se abre al momento y no se guarda. */
export function useNotaryCaseLinks(id: Uuid) {
  const client = useApiClient();
  return {
    draftPdf: (version: number) => client.get<SignedUrl>(caseUrl(id) + '/drafts/' + version + '/pdf'),
    document: (documentId: Uuid) => client.get<SignedUrl>(caseUrl(id) + '/documents/' + seg(documentId) + '/url'),
  };
}

// ---------- Partes (vendedor y comprador) ----------

export function usePartyCase(transferId: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: notaryCaseKeys.party(transferId ?? ''),
    enabled: Boolean(transferId),
    queryFn: () => client.get<CaseDetail>(partyUrl(transferId as Uuid)),
  });
}

export function usePartyDraftDiff(transferId: Uuid | undefined, version: number | null) {
  const client = useApiClient();
  return useQuery({
    queryKey: notaryCaseKeys.partyDiff(transferId ?? '', version),
    enabled: Boolean(transferId) && version != null && version > 1,
    queryFn: () => client.get<DraftDiff>(partyUrl(transferId as Uuid) + '/draft/diff'),
  });
}

export function usePartyCaseEvents(transferId: Uuid | undefined, enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: notaryCaseKeys.partyEvents(transferId ?? ''),
    enabled: Boolean(transferId) && enabled,
    queryFn: () => client.get<CaseEvent[]>(partyUrl(transferId as Uuid) + '/events'),
  });
}

export function usePartyCaseAction(transferId: Uuid) {
  const client = useApiClient();
  const queryClient = useQueryClient();
  const url = partyUrl(transferId);
  const done = (detail: CaseDetail) => {
    queryClient.setQueryData(notaryCaseKeys.party(transferId), detail);
    void queryClient.invalidateQueries({ queryKey: notaryCaseKeys.partyEvents(transferId) });
  };
  return {
    /** El código y la aceptación llevan la versión y la huella del PDF que la parte está viendo. */
    requestCode: useMutation({
      mutationFn: (input: { channel: OtpChannel; version: number; pdfSha256: string }) =>
        client.post<CaseDetail>(url + '/code', input),
      onSuccess: done,
      // Si el borrador cambió mientras la parte lo leía, se vuelve a leer el expediente con la versión vigente.
      onError: () => void queryClient.invalidateQueries({ queryKey: notaryCaseKeys.party(transferId) }),
    }),
    accept: useMutation({
      mutationFn: (input: { code: string; version: number; pdfSha256: string }) =>
        client.post<CaseDetail>(url + '/accept', input),
      onSuccess: done,
      // Un codigo equivocado cambia los intentos restantes: se vuelve a leer el expediente.
      onError: () => void queryClient.invalidateQueries({ queryKey: notaryCaseKeys.party(transferId) }),
    }),
    requestChange: useMutation({
      mutationFn: (comment: string) => client.post<CaseDetail>(url + '/change-requests', { comment }),
      onSuccess: done,
    }),
    upload: useMutation({
      mutationFn: (body: CaseDocumentRequest) => client.post<CaseDetail>(url + '/documents', body),
      onSuccess: done,
    }),
    checkout: useMutation({ mutationFn: () => client.post<FeesCheckout>(url + '/fees/checkout') }),
  };
}

export function usePartyCaseLinks(transferId: Uuid) {
  const client = useApiClient();
  return {
    draftPdf: () => client.get<SignedUrl>(partyUrl(transferId) + '/draft/pdf'),
    document: (documentId: Uuid) =>
      client.get<SignedUrl>(partyUrl(transferId) + '/documents/' + seg(documentId) + '/url'),
  };
}

// ---------- Plantillas de escritura ----------

function templatesUrl(scope: 'notary' | 'backoffice'): string {
  return scope === 'notary' ? '/notary/deed-templates' : '/backoffice/deed-templates';
}

export function useDeedTemplates(scope: 'notary' | 'backoffice', enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: notaryCaseKeys.templates(scope),
    enabled,
    queryFn: () => client.get<DeedTemplate[]>(templatesUrl(scope)),
  });
}

export function useDeedTemplateVariables(scope: 'notary' | 'backoffice') {
  const client = useApiClient();
  return useQuery({
    queryKey: notaryCaseKeys.variables(),
    queryFn: async () => (await client.get<{ variables: string[] }>(templatesUrl(scope) + '/variables')).variables,
    staleTime: Infinity,
  });
}

export function useSaveDeedTemplate(scope: 'notary' | 'backoffice') {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, body }: { id?: Uuid; body: TemplateRequest }) =>
      id
        ? client.put<DeedTemplate>(templatesUrl(scope) + '/' + seg(id), body)
        : client.post<DeedTemplate>(templatesUrl(scope), body),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: notaryCaseKeys.templates(scope) }),
  });
}

// ---------- Backoffice ----------

export function useBackofficeNotaryCase(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: notaryCaseKeys.backofficeCase(id ?? ''),
    enabled: Boolean(id),
    queryFn: () => client.get<CaseDetail>('/backoffice/notary-cases/' + seg(id as Uuid)),
  });
}

export function useBackofficeNotaryCaseEvents(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: notaryCaseKeys.backofficeEvents(id ?? ''),
    enabled: Boolean(id),
    queryFn: () => client.get<CaseEvent[]>('/backoffice/notary-cases/' + seg(id as Uuid) + '/events'),
  });
}

/** Revisión de Motoria: honorarios fuera del rango del arancel y honorarios retenidos de un expediente cancelado. */
export function useBackofficeNotaryCaseAction(id: Uuid) {
  const client = useApiClient();
  const queryClient = useQueryClient();
  const base = '/backoffice/notary-cases/' + seg(id);
  const done = (detail: CaseDetail) => {
    queryClient.setQueryData(notaryCaseKeys.backofficeCase(id), detail);
    void queryClient.invalidateQueries({ queryKey: notaryCaseKeys.backofficeEvents(id) });
  };
  return {
    reviewFees: useMutation({
      mutationFn: (input: { approve: boolean; reason?: string }) =>
        client.post<CaseDetail>(base + '/fees/review', { approve: input.approve, reason: input.reason || null }),
      onSuccess: done,
    }),
    decideHeldFees: useMutation({
      mutationFn: (input: { feeChargeId: Uuid; toNotary: boolean; reason: string }) =>
        client.post<CaseDetail>(base + '/fees/' + seg(input.feeChargeId) + '/held-decision', {
          toNotary: input.toNotary,
          reason: input.reason,
        }),
      onSuccess: done,
    }),
  };
}
