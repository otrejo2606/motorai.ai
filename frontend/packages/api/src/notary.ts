// Inscripcion de notarios aliados (add-inscripcion-notarios): tipos alineados con backend/src/main/java/ai/motoria/notary/dto,
// llamadas del solicitante (/notary/application) y del backoffice (/admin/notaries), y carga de documentos con progreso.

import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiClient, ApiError, seg } from './client';
import { useApiClient, useUploadLimits } from './context';
import { uploadRequestHeaders, validateFile, type UploadFileInput, type UploadLimits } from './upload';
import type {
  Currency,
  IsoDate,
  IsoDateTime,
  Media,
  OwnershipMatch,
  Page,
  Province,
  UploadTicket,
  Uuid,
} from './types';

// ---------- Catalogos ----------

export const NOTARY_STATUSES = ['DRAFT', 'PENDING', 'CHANGES_REQUESTED', 'ACTIVE', 'REJECTED', 'SUSPENDED'] as const;
export type NotaryStatus = (typeof NOTARY_STATUSES)[number];

/** Estados que ve el backoffice (los borradores son privados del solicitante). */
export const NOTARY_REVIEW_STATUSES = ['PENDING', 'CHANGES_REQUESTED', 'ACTIVE', 'REJECTED', 'SUSPENDED'] as const;

export const NOTARY_ID_TYPES = ['NATIONAL_ID', 'RESIDENT_ID'] as const;
export type NotaryIdType = (typeof NOTARY_ID_TYPES)[number];

export const SERVICE_MODALITIES = ['OFFICE', 'HOME_VISIT', 'MOTORIA_POINT'] as const;
export type ServiceModality = (typeof SERVICE_MODALITIES)[number];

export const NOTARY_CREDENTIALS = ['BAR_STANDING', 'DNN_HABILITATION', 'DIGITAL_SIGNATURE', 'LIABILITY_POLICY'] as const;
export type NotaryCredential = (typeof NOTARY_CREDENTIALS)[number];

export const NOTARY_DOCUMENT_TYPES = [
  'DNN_CERTIFICATE',
  'BAR_STANDING_CERTIFICATE',
  'BAR_CARD_FRONT',
  'IDENTITY_DOCUMENT',
  'LIABILITY_POLICY',
] as const;
export type NotaryDocumentType = (typeof NOTARY_DOCUMENT_TYPES)[number];

export const DOCUMENT_REVIEW_STATUSES = ['PENDING', 'ACCEPTED', 'REJECTED'] as const;
export type DocumentReviewStatus = (typeof DOCUMENT_REVIEW_STATUSES)[number];

export const EXPIRY_ALERTS = ['NONE', 'EXPIRING_SOON', 'EXPIRED'] as const;
export type ExpiryAlert = (typeof EXPIRY_ALERTS)[number];

export const NOTARY_ALERT_FILTERS = ['ANY', 'EXPIRING_SOON', 'EXPIRED'] as const;
export type NotaryAlertFilter = (typeof NOTARY_ALERT_FILTERS)[number];

export const WEEK_DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'] as const;
export type WeekDay = (typeof WEEK_DAYS)[number];

export const POLICY_CURRENCIES = ['CRC', 'USD'] as const satisfies readonly Currency[];

/** Consentimientos que el notario puede retirar en cualquier estado (design D13). */
export const NOTARY_CONSENTS = ['DATA_PROCESSING', 'TERMS'] as const;
export type NotaryConsent = (typeof NOTARY_CONSENTS)[number];

// ---------- Contrato ----------

export interface NotaryOfficeHours {
  day: WeekDay;
  /** HH:mm */
  opensAt: string;
  /** HH:mm */
  closesAt: string;
}

/**
 * Borrador (PUT /notary/application). idNumber null u omitido conserva el numero guardado, que nunca vuelve en claro.
 */
export interface NotaryApplicationRequest {
  fullName?: string | null;
  idType?: NotaryIdType | null;
  idNumber?: string | null;
  professionalEmail?: string | null;
  professionalPhone?: string | null;
  barCardNumber?: string | null;
  barAdmissionDate?: IsoDate | null;
  barStandingDeclared?: boolean;
  barStandingCertificateDate?: IsoDate | null;
  barStandingValidUntil?: IsoDate | null;
  dnnNotaryCode?: string | null;
  dnnEnabledSince?: IsoDate | null;
  dnnCertificateExpiresOn?: IsoDate | null;
  dnnNoSuspensionDeclared?: boolean;
  digitalSignature?: boolean;
  digitalSignatureExpiresOn?: IsoDate | null;
  officeName?: string | null;
  officeProvince?: Province | null;
  officeCanton?: string | null;
  officeDistrict?: string | null;
  officeAddress?: string | null;
  officePhone?: string | null;
  officeHours?: NotaryOfficeHours[];
  serviceModalities?: ServiceModality[];
  offersDigitalDeed?: boolean;
  coverageProvinces?: Province[];
  policyInsurer?: string | null;
  policyNumber?: string | null;
  policyAmount?: number | null;
  policyCurrency?: Currency | null;
  policyValidFrom?: IsoDate | null;
  policyValidUntil?: IsoDate | null;
  dataConsent?: boolean;
  termsAccepted?: boolean;
}

export interface NotaryCredentialView {
  credential: NotaryCredential;
  /** false para la firma digital cuando el notario no declara una. */
  required: boolean;
  verified: boolean;
  verifiedBy: string | null;
  verifiedAt: IsoDateTime | null;
  expiresOn: IsoDate | null;
  alert: ExpiryAlert;
}

export interface NotaryDocumentView {
  type: NotaryDocumentType;
  /** null mientras no se haya subido. */
  mediaId: Uuid | null;
  reviewStatus: DocumentReviewStatus | null;
  rejectionReason: string | null;
  reviewedBy: string | null;
  reviewedAt: IsoDateTime | null;
  uploadedAt: IsoDateTime | null;
}

export interface NotaryApplication {
  id: Uuid;
  status: NotaryStatus;
  countryCode: string;
  fullName: string | null;
  idType: NotaryIdType | null;
  idNumberLast4: string | null;
  professionalEmail: string | null;
  professionalPhone: string | null;
  barCardNumber: string | null;
  barAdmissionDate: IsoDate | null;
  barStandingDeclared: boolean;
  barStandingCertificateDate: IsoDate | null;
  barStandingValidUntil: IsoDate | null;
  dnnNotaryCode: string | null;
  dnnEnabledSince: IsoDate | null;
  dnnCertificateExpiresOn: IsoDate | null;
  dnnNoSuspensionDeclared: boolean;
  digitalSignature: boolean;
  digitalSignatureExpiresOn: IsoDate | null;
  officeName: string | null;
  officeProvince: Province | null;
  officeCanton: string | null;
  officeDistrict: string | null;
  officeAddress: string | null;
  officePhone: string | null;
  officeHours: NotaryOfficeHours[];
  serviceModalities: ServiceModality[];
  offersDigitalDeed: boolean;
  coverageProvinces: Province[];
  policyInsurer: string | null;
  policyNumber: string | null;
  policyAmount: number | null;
  policyCurrency: Currency | null;
  policyValidFrom: IsoDate | null;
  policyValidUntil: IsoDate | null;
  dataConsentVersion: string | null;
  dataConsentAt: IsoDateTime | null;
  termsVersion: string | null;
  termsAcceptedAt: IsoDateTime | null;
  /** Ultima revocacion de cada consentimiento: cuando, version revocada y usuario. */
  dataConsentRevokedAt: IsoDateTime | null;
  dataConsentRevokedVersion: string | null;
  dataConsentRevokedBy: string | null;
  termsRevokedAt: IsoDateTime | null;
  termsRevokedVersion: string | null;
  termsRevokedBy: string | null;
  /** false si falta o se retiro algun consentimiento: el notario no es asignable. */
  consentsInForce: boolean;
  /** Versiones vigentes: si difieren de las aceptadas, hay que aceptar de nuevo. */
  currentDataConsentVersion: string;
  currentTermsVersion: string;
  credentials: NotaryCredentialView[];
  documents: NotaryDocumentView[];
  assignable: boolean;
  expiryAlert: ExpiryAlert;
  earliestExpiryOn: IsoDate | null;
  expiryWarningDays: number;
  submittedAt: IsoDateTime | null;
  reviewedAt: IsoDateTime | null;
  decisionReason: string | null;
  activatedAt: IsoDateTime | null;
  updatedAt: IsoDateTime | null;
}

export interface AdminNotarySummary {
  id: Uuid;
  fullName: string | null;
  barCardNumber: string | null;
  dnnNotaryCode: string | null;
  officeName: string | null;
  officeProvince: Province | null;
  status: NotaryStatus;
  submittedAt: IsoDateTime | null;
  earliestExpiryOn: IsoDate | null;
  expiryAlert: ExpiryAlert;
  assignable: boolean;
  consentsInForce: boolean;
  updatedAt: IsoDateTime | null;
}

export interface NotaryStatusChange {
  fromStatus: NotaryStatus | null;
  toStatus: NotaryStatus;
  reason: string | null;
  changedBy: string;
  changedAt: IsoDateTime;
}

export interface AdminNotaryDetail {
  application: NotaryApplication;
  userId: Uuid;
  /** Numero completo solo para el administrador; null si la llave de cifrado no esta disponible. */
  idNumber: string | null;
  identityRank: number | null;
  identityMatch: OwnershipMatch;
  reviewedBy: string | null;
  history: NotaryStatusChange[];
}

export interface NotaryDocumentPages {
  type: NotaryDocumentType;
  contentType: string;
  pages: { page: number; imageUrl: string; expiresAt: IsoDateTime }[];
  /** Limite de paginas que genera media; media no guarda el total del PDF. */
  maxPages: number;
  /** Se llego al limite: el PDF puede tener mas paginas que las mostradas. */
  pageLimitReached: boolean;
}

export type NotaryDecision = 'approve' | 'reject' | 'request-changes' | 'suspend' | 'reinstate';

// ---------- Claves de cache ----------

export const notaryKeys = {
  mine: () => ['me', 'notary-application'] as const,
  adminList: (status: string, alert: string, page: number) => ['backoffice', 'notaries', status, alert, page] as const,
  adminDetail: (id: Uuid) => ['backoffice', 'notary', id] as const,
  documentPages: (id: Uuid, type: NotaryDocumentType) => ['backoffice', 'notary', id, 'document', type] as const,
};

// ---------- Carga con progreso ----------

/**
 * Igual que uploadFile (design D5): URL prefirmada, PUT del archivo y confirmacion en el servidor, pero el PUT va por
 * XMLHttpRequest para informar el avance (0 a 1). La URL de subida no se guarda.
 */
export async function uploadFileWithProgress(
  client: ApiClient,
  input: UploadFileInput,
  limits: UploadLimits,
  onProgress: (fraction: number) => void,
): Promise<Media> {
  const contentType = await validateFile(input.file, input.kind, limits);
  const ticket = await client.post<UploadTicket>('/media/uploads', {
    kind: input.kind,
    contentType,
    sizeBytes: input.file.size,
    photoSlot: input.photoSlot,
  });

  let target: URL;
  try {
    target = new URL(ticket.uploadUrl);
  } catch {
    throw new ApiError(0, 'UPLOAD_FAILED');
  }
  if (target.protocol !== 'https:' && target.protocol !== 'http:') {
    throw new ApiError(0, 'UPLOAD_FAILED');
  }

  await new Promise<void>((resolve, reject) => {
    const request = new XMLHttpRequest();
    request.open('PUT', target.toString());
    request.withCredentials = false;
    for (const [name, value] of Object.entries(uploadRequestHeaders(ticket, contentType))) {
      request.setRequestHeader(name, value);
    }
    request.upload.onprogress = (event) => {
      if (event.lengthComputable && event.total > 0) {
        onProgress(Math.min(1, event.loaded / event.total));
      }
    };
    request.onload = () => {
      if (request.status >= 200 && request.status < 300) {
        resolve();
      } else {
        reject(new ApiError(request.status, 'UPLOAD_FAILED'));
      }
    };
    request.onerror = () => reject(new ApiError(0, 'UPLOAD_FAILED'));
    request.onabort = () => reject(new ApiError(0, 'UPLOAD_FAILED'));
    request.send(input.file);
  });
  onProgress(1);
  return client.post<Media>('/media/' + seg(ticket.mediaId) + '/confirm');
}

/** Carga con progreso: progress es null sin carga en curso y de 0 a 1 durante ella. */
export function useUploadWithProgress() {
  const client = useApiClient();
  const limits = useUploadLimits();
  const [progress, setProgress] = useState<number | null>(null);
  const mutation = useMutation({
    mutationFn: async (input: UploadFileInput) => {
      setProgress(0);
      try {
        return await uploadFileWithProgress(client, input, limits, setProgress);
      } finally {
        setProgress(null);
      }
    },
  });
  return { mutation, progress };
}

// ---------- Solicitante ----------

/** La solicitud propia, o null si todavia no existe (404). */
export function useMyNotaryApplication(enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: notaryKeys.mine(),
    enabled,
    queryFn: async () => {
      try {
        return (await client.get<NotaryApplication | undefined>('/notary/application')) ?? null;
      } catch (error) {
        if (error instanceof ApiError && error.status === 404) {
          return null;
        }
        throw error;
      }
    },
  });
}

export function useSaveNotaryApplication() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: NotaryApplicationRequest) => client.put<NotaryApplication>('/notary/application', body),
    onSuccess: (application) => queryClient.setQueryData(notaryKeys.mine(), application),
  });
}

export function useSubmitNotaryApplication() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: () => client.post<NotaryApplication>('/notary/application/submit'),
    onSuccess: (application) => queryClient.setQueryData(notaryKeys.mine(), application),
  });
}

/** Retira un consentimiento en cualquier estado; el portal advierte antes de llamarlo. */
export function useWithdrawNotaryConsent() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (consent: NotaryConsent) =>
      client.post<NotaryApplication>('/notary/application/consents/' + seg(consent) + '/withdraw'),
    onSuccess: (application) => queryClient.setQueryData(notaryKeys.mine(), application),
  });
}

export function useAttachNotaryDocument() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ type, mediaId }: { type: NotaryDocumentType; mediaId: Uuid }) =>
      client.put<NotaryApplication>('/notary/application/documents/' + seg(type), { mediaId }),
    onSuccess: (application) => queryClient.setQueryData(notaryKeys.mine(), application),
  });
}

// ---------- Backoffice (ADMIN) ----------

const ADMIN_PAGE_SIZE = 20;

/** status vacio lista todos menos los borradores. */
export function useAdminNotaries(status: NotaryStatus | '', alert: NotaryAlertFilter, page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: notaryKeys.adminList(status, alert, page),
    queryFn: () =>
      client.get<Page<AdminNotarySummary>>('/admin/notaries', {
        status: status || undefined,
        alert,
        page,
        size: ADMIN_PAGE_SIZE,
      }),
    placeholderData: (previous) => previous,
  });
}

/** Trae la cedula completa (lectura auditada): no se guarda en cache al salir de la pagina. */
export function useAdminNotary(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: notaryKeys.adminDetail(id ?? ''),
    queryFn: () => client.get<AdminNotaryDetail>('/admin/notaries/' + seg(id ?? '')),
    enabled: Boolean(id),
    gcTime: 0,
    refetchOnWindowFocus: false,
  });
}

function useStoreAdminNotary() {
  const queryClient = useQueryClient();
  return (detail: AdminNotaryDetail) => {
    queryClient.setQueryData(notaryKeys.adminDetail(detail.application.id), detail);
    void queryClient.invalidateQueries({ queryKey: ['backoffice', 'notaries'] });
  };
}

export function useVerifyNotaryCredential() {
  const client = useApiClient();
  const store = useStoreAdminNotary();
  return useMutation({
    mutationFn: ({ id, credential, verified }: { id: Uuid; credential: NotaryCredential; verified: boolean }) =>
      client.post<AdminNotaryDetail>('/admin/notaries/' + seg(id) + '/credentials/' + seg(credential), { verified }),
    onSuccess: store,
  });
}

export function useReviewNotaryDocument() {
  const client = useApiClient();
  const store = useStoreAdminNotary();
  return useMutation({
    mutationFn: ({
      id,
      type,
      decision,
      reason,
    }: {
      id: Uuid;
      type: NotaryDocumentType;
      decision: 'ACCEPTED' | 'REJECTED';
      reason?: string;
    }) =>
      client.post<AdminNotaryDetail>('/admin/notaries/' + seg(id) + '/documents/' + seg(type) + '/review', {
        decision,
        reason,
      }),
    onSuccess: store,
  });
}

/** Paginas del documento como imagenes generadas en el servidor; URL de corta duracion, por eso gcTime 0. */
export function useNotaryDocumentPages(id: Uuid, type: NotaryDocumentType, enabled: boolean) {
  const client = useApiClient();
  return useQuery({
    queryKey: notaryKeys.documentPages(id, type),
    queryFn: () =>
      client.get<NotaryDocumentPages>('/admin/notaries/' + seg(id) + '/documents/' + seg(type) + '/view'),
    enabled,
    gcTime: 0,
    staleTime: 0,
    refetchOnWindowFocus: false,
  });
}

/** reason es obligatorio para reject, request-changes y suspend (minimo 5 caracteres); opcional al reactivar. */
export function useNotaryDecision() {
  const client = useApiClient();
  const store = useStoreAdminNotary();
  return useMutation({
    mutationFn: ({ id, decision, reason }: { id: Uuid; decision: NotaryDecision; reason?: string }) =>
      client.post<AdminNotaryDetail>(
        '/admin/notaries/' + seg(id) + '/' + decision,
        decision === 'approve' ? undefined : { reason },
      ),
    onSuccess: store,
  });
}
