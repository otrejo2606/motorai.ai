// Citas en puntos seguros y compraventa con notario aliado (add-citas-y-compraventa): tipos alineados con
// backend/src/main/java/ai/motoria/appointment/dto y ai/motoria/notary/dto (Transfer*), llamadas del comprador y del
// vendedor (/appointments, /transfers), del notario (/notary/transfers) y del backoffice (/admin/safe-points,
// /backoffice/appointments, /backoffice/transfers). Las horas viajan como instantes ISO en UTC; el portal las muestra
// en la hora de Costa Rica.

import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import { queryKeys } from './hooks';
import type { IsoDate, IsoDateTime, ListingDetail, Page, Province, Uuid } from './types';
import type { WeekDay } from './notary';

// ---------- Catalogos ----------

export const APPOINTMENT_STATUSES = [
  'REQUESTED',
  'CONFIRMED',
  'RESCHEDULE_PROPOSED',
  'CANCELLED_BY_BUYER',
  'CANCELLED_BY_SELLER',
  'CANCELLED_BY_MOTORIA',
  'COMPLETED',
  'NO_SHOW',
] as const;
export type AppointmentStatus = (typeof APPOINTMENT_STATUSES)[number];

/** Estados que ocupan la franja; la bandeja del backoffice los muestra por defecto. */
export const ACTIVE_APPOINTMENT_STATUSES = ['REQUESTED', 'RESCHEDULE_PROPOSED', 'CONFIRMED'] as const;

export const TRANSFER_STATUSES = [
  'REQUESTED',
  'NOTARY_ASSIGNED',
  'DOCUMENTS_PENDING',
  'DRAFTING',
  'PARTIES_REVIEW',
  'FEES_PENDING',
  'SCHEDULED',
  'SIGNED',
  'PRESENTED',
  'DEFECTIVE',
  'REGISTERED',
  'CANCELLED',
] as const;
export type TransferStatus = (typeof TRANSFER_STATUSES)[number];

/** Se puede cancelar o reasignar el notario antes de la firma. */
export const TRANSFER_CANCELLABLE_STATUSES = [
  'REQUESTED',
  'NOTARY_ASSIGNED',
  'DOCUMENTS_PENDING',
  'DRAFTING',
  'PARTIES_REVIEW',
  'FEES_PENDING',
  'SCHEDULED',
] as const;

export const TRANSFER_COST_PAYERS = ['SELLER', 'BUYER', 'SPLIT'] as const;
export type TransferCostPayer = (typeof TRANSFER_COST_PAYERS)[number];

export const TRANSFER_PARTIES = ['BUYER', 'SELLER'] as const;
export type TransferParty = (typeof TRANSFER_PARTIES)[number];

/** Quien mira la cita o el traspaso; decide que acciones y datos de contacto se muestran. */
export type AppointmentViewerRole = 'BUYER' | 'SELLER' | 'MOTORIA';
export type TransferViewerRole = 'BUYER' | 'SELLER' | 'NOTARY' | 'MOTORIA';

// ---------- Contrato ----------

export interface WeeklyWindow {
  day: WeekDay;
  /** HH:mm en hora de Costa Rica */
  startsAt: string;
  /** HH:mm en hora de Costa Rica */
  endsAt: string;
}

export interface SafePoint {
  id: Uuid;
  name: string;
  province: Province;
  canton: string;
  address: string;
  openingHours: WeeklyWindow[];
  active: boolean;
  updatedAt: IsoDateTime | null;
}

export interface SafePointRequest {
  name: string;
  province: Province;
  canton: string;
  address: string;
  openingHours: WeeklyWindow[];
  active: boolean;
}

export interface Availability {
  listingId: Uuid;
  windows: WeeklyWindow[];
  blockedDates: IsoDate[];
  /** America/Costa_Rica */
  zone: string;
  slotMinutes: number;
}

export interface AvailabilityRequest {
  windows: WeeklyWindow[];
  blockedDates: IsoDate[];
}

export interface Slot {
  startsAt: IsoDateTime;
  endsAt: IsoDateTime;
}

export interface AvailableSlots {
  listingId: Uuid;
  safePointId: Uuid;
  zone: string;
  slotMinutes: number;
  slots: Slot[];
}

export interface Contact {
  fullName: string | null;
  phone: string | null;
  email: string | null;
}

/**
 * Cita. sellerContact y buyerContact solo llegan cuando la cita esta confirmada o realizada (Ley 8968): cada parte ve
 * el contacto de la otra; el backoffice ve ambos.
 */
export interface Appointment {
  id: Uuid;
  listingId: Uuid;
  listingTitle: string | null;
  safePoint: SafePoint | null;
  startsAt: IsoDateTime;
  endsAt: IsoDateTime;
  status: AppointmentStatus;
  proposedStartsAt: IsoDateTime | null;
  proposedEndsAt: IsoDateTime | null;
  cancellationReason: string | null;
  viewerRole: AppointmentViewerRole;
  sellerContact: Contact | null;
  buyerContact: Contact | null;
  statusChangedAt: IsoDateTime;
  createdAt: IsoDateTime | null;
}

export interface CreateAppointmentRequest {
  listingId: Uuid;
  safePointId: Uuid;
  startsAt: IsoDateTime;
}

export interface TransferNotary {
  applicationId: Uuid;
  fullName: string | null;
  officeName: string | null;
  officeProvince: Province | null;
  professionalPhone: string | null;
  professionalEmail: string | null;
  /** Notario suspendido o con credenciales vencidas: el expediente queda congelado hasta reasignarlo. */
  frozen?: boolean;
}

export interface TransferConsent {
  /** true mientras el consentimiento este vigente (dado y no revocado). */
  granted: boolean;
  version: string | null;
  grantedAt: IsoDateTime | null;
  revokedAt: IsoDateTime | null;
}

/**
 * Traspaso con notario aliado. El notario ve el contacto de una parte solo con su consentimiento vigente; allowedMoves
 * son los estados a los que el notario asignado puede pasar (vacio para los demas).
 */
export interface Transfer {
  id: Uuid;
  /** null en un trámite externo (add-tramite-notarial-externo): el vehículo no se vendió en Motoria. */
  listingId: Uuid | null;
  /** En un trámite externo, marca, modelo y año que declaró el notario. */
  listingTitle: string | null;
  appointmentId: Uuid | null;
  status: TransferStatus;
  requestedByParty: TransferParty | null;
  costPayer: TransferCostPayer;
  listingPrice: number | null;
  listingCurrency: string | null;
  viewerRole: TransferViewerRole;
  notary: TransferNotary | null;
  scheduledAt: IsoDateTime | null;
  statusNote: string | null;
  cancellationReason: string | null;
  buyerConsent: TransferConsent;
  sellerConsent: TransferConsent;
  buyerContact: Contact | null;
  sellerContact: Contact | null;
  allowedMoves: TransferStatus[];
  /** Version vigente del texto de consentimiento que el portal debe mostrar. */
  consentVersion: string;
  statusChangedAt: IsoDateTime;
  createdAt: IsoDateTime | null;
  /** LISTING (venta en Motoria) o EXTERNAL (lo abrió el notario); ausente equivale a LISTING. */
  origin?: 'LISTING' | 'EXTERNAL';
  /** Placa declarada por el notario en un trámite externo. */
  externalPlate?: string | null;
}

export interface CreateTransferRequest {
  appointmentId: Uuid;
  shareContactWithNotary?: boolean;
  consentVersion?: string | null;
}

export interface AssignableNotary {
  applicationId: Uuid;
  fullName: string | null;
  officeName: string | null;
  officeProvince: Province | null;
}

export interface AdvanceTransferRequest {
  status: TransferStatus;
  scheduledAt?: IsoDateTime | null;
  note?: string | null;
}

// ---------- Claves de cache ----------

export const appointmentKeys = {
  safePoints: () => ['safe-points'] as const,
  adminSafePoints: () => ['backoffice', 'safe-points'] as const,
  availability: (listingId: Uuid) => ['me', 'availability', listingId] as const,
  slots: (listingId: Uuid, safePointId: Uuid) => ['slots', listingId, safePointId] as const,
  mine: (as: string, page: number) => ['me', 'appointments', as, page] as const,
  backoffice: (status: string, page: number) => ['backoffice', 'appointments', status, page] as const,
  alternatives: (id: Uuid) => ['backoffice', 'appointment', id, 'alternatives'] as const,
  myTransfers: (page: number) => ['me', 'transfers', page] as const,
  notaryTransfers: (page: number) => ['notary', 'transfers', page] as const,
  backofficeTransfers: (status: string, page: number, origin = '') =>
    ['backoffice', 'transfers', status, page, origin] as const,
  assignableNotaries: (id: Uuid) => ['backoffice', 'transfer', id, 'notaries'] as const,
};

const PAGE_SIZE = 20;

// ---------- Terminos de venta del anuncio ----------

/** PUT /listings/{id}/notarial-transfer: casilla del traspaso con notario aliado y quien lo paga. */
export function useSaveTransferTerms(listingId: Uuid) {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: { includesNotarialTransfer: boolean; transferCostPayer: TransferCostPayer | null }) =>
      client.put<ListingDetail>('/listings/' + seg(listingId) + '/notarial-transfer', body),
    onSuccess: (listing) => queryClient.setQueryData(queryKeys.listing(listing.id), listing),
  });
}

// ---------- Puntos seguros ----------

export function useSafePoints(enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: appointmentKeys.safePoints(),
    queryFn: () => client.get<SafePoint[]>('/safe-points'),
    enabled,
    staleTime: 5 * 60_000,
  });
}

export function useAdminSafePoints() {
  const client = useApiClient();
  return useQuery({
    queryKey: appointmentKeys.adminSafePoints(),
    queryFn: () => client.get<SafePoint[]>('/admin/safe-points'),
  });
}

export function useSaveSafePoint() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, body }: { id?: Uuid; body: SafePointRequest }) =>
      id
        ? client.put<SafePoint>('/admin/safe-points/' + seg(id), body)
        : client.post<SafePoint>('/admin/safe-points', body),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: appointmentKeys.adminSafePoints() });
      void queryClient.invalidateQueries({ queryKey: appointmentKeys.safePoints() });
    },
  });
}

// ---------- Disponibilidad del vendedor y franjas ----------

export function useAvailability(listingId: Uuid | null | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: appointmentKeys.availability(listingId ?? ''),
    queryFn: () => client.get<Availability>('/appointments/listings/' + seg(listingId ?? '') + '/availability'),
    enabled: Boolean(listingId),
  });
}

export function useSaveAvailability(listingId: Uuid) {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: AvailabilityRequest) =>
      client.put<Availability>('/appointments/listings/' + seg(listingId) + '/availability', body),
    onSuccess: (availability) => queryClient.setQueryData(appointmentKeys.availability(listingId), availability),
  });
}

export function useAvailableSlots(listingId: Uuid, safePointId: Uuid | null, enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: appointmentKeys.slots(listingId, safePointId ?? ''),
    queryFn: () =>
      client.get<AvailableSlots>('/appointments/listings/' + seg(listingId) + '/slots', {
        safePointId: safePointId ?? undefined,
      }),
    enabled: enabled && Boolean(safePointId),
    staleTime: 15_000,
  });
}

// ---------- Citas del comprador y del vendedor ----------

export function useRequestAppointment() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: CreateAppointmentRequest) => client.post<Appointment>('/appointments', body),
    onSettled: (_data, _error, body) => {
      void queryClient.invalidateQueries({ queryKey: ['slots', body.listingId] });
      void queryClient.invalidateQueries({ queryKey: ['me', 'appointments'] });
    },
  });
}

export function useMyAppointments(as: 'BUYER' | 'SELLER', page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: appointmentKeys.mine(as, page),
    queryFn: () => client.get<Page<Appointment>>('/appointments/mine', { as, page, size: PAGE_SIZE }),
    placeholderData: (previous) => previous,
  });
}

export function useCancelAppointment() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, reason }: { id: Uuid; reason?: string }) =>
      client.post<Appointment>('/appointments/' + seg(id) + '/cancel', { reason: reason || null }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['me', 'appointments'] }),
  });
}

export function useAcceptReschedule() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: Uuid) => client.post<Appointment>('/appointments/' + seg(id) + '/accept-reschedule'),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['me', 'appointments'] }),
  });
}

// ---------- Bandeja de citas del backoffice ----------

export function useBackofficeAppointments(status: AppointmentStatus | '', page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: appointmentKeys.backoffice(status, page),
    queryFn: () =>
      client.get<Page<Appointment>>('/backoffice/appointments', {
        status: status || undefined,
        page,
        size: PAGE_SIZE,
      }),
    placeholderData: (previous) => previous,
  });
}

export function useAppointmentAlternatives(id: Uuid, enabled: boolean) {
  const client = useApiClient();
  return useQuery({
    queryKey: appointmentKeys.alternatives(id),
    queryFn: () => client.get<AvailableSlots>('/backoffice/appointments/' + seg(id) + '/alternatives'),
    enabled,
    staleTime: 0,
  });
}

export type AppointmentDecision = 'confirm' | 'complete' | 'no-show';

export function useAppointmentDecision() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, decision }: { id: Uuid; decision: AppointmentDecision }) =>
      client.post<Appointment>('/backoffice/appointments/' + seg(id) + '/' + decision),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['backoffice', 'appointments'] }),
  });
}

export function useProposeReschedule() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, startsAt }: { id: Uuid; startsAt: IsoDateTime }) =>
      client.post<Appointment>('/backoffice/appointments/' + seg(id) + '/propose', { startsAt }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['backoffice', 'appointments'] }),
  });
}

export function useBackofficeCancelAppointment() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, reason }: { id: Uuid; reason: string }) =>
      client.post<Appointment>('/backoffice/appointments/' + seg(id) + '/cancel', { reason }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['backoffice', 'appointments'] }),
  });
}

// ---------- Traspasos de las partes ----------

export function useRequestTransfer() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: CreateTransferRequest) => client.post<Transfer>('/transfers', body),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['me', 'transfers'] }),
  });
}

/** Version vigente del texto de consentimiento para compartir datos con el notario (Ley 8968). */
export function useTransferConsentVersion(enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['transfers', 'consent-version'] as const,
    queryFn: () => client.get<{ version: string }>('/transfers/consent-version'),
    enabled,
    staleTime: 5 * 60_000,
  });
}

export function useMyTransfers(page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: appointmentKeys.myTransfers(page),
    queryFn: () => client.get<Page<Transfer>>('/transfers/mine', { page, size: PAGE_SIZE }),
    placeholderData: (previous) => previous,
  });
}

export function useTransferConsent() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, granted, consentVersion }: { id: Uuid; granted: boolean; consentVersion?: string }) =>
      client.post<Transfer>('/transfers/' + seg(id) + '/consent', { granted, consentVersion: consentVersion ?? null }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['me', 'transfers'] }),
  });
}

export function useCancelTransfer() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, reason }: { id: Uuid; reason?: string }) =>
      client.post<Transfer>('/transfers/' + seg(id) + '/cancel', { reason: reason || null }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['me', 'transfers'] }),
  });
}

// ---------- Portal del notario ----------

export function useNotaryTransfers(page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: appointmentKeys.notaryTransfers(page),
    queryFn: () => client.get<Page<Transfer>>('/notary/transfers', { page, size: PAGE_SIZE }),
    placeholderData: (previous) => previous,
  });
}

export function useAdvanceTransfer() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, body }: { id: Uuid; body: AdvanceTransferRequest }) =>
      client.post<Transfer>('/notary/transfers/' + seg(id) + '/status', body),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['notary', 'transfers'] }),
  });
}

// ---------- Bandeja de traspasos del backoffice ----------

export function useBackofficeTransfers(status: TransferStatus | '', page: number, origin: 'LISTING' | 'EXTERNAL' | '' = '') {
  const client = useApiClient();
  return useQuery({
    queryKey: appointmentKeys.backofficeTransfers(status, page, origin),
    queryFn: () =>
      client.get<Page<Transfer>>('/backoffice/transfers', {
        status: status || undefined,
        origin: origin || undefined,
        page,
        size: PAGE_SIZE,
      }),
    placeholderData: (previous) => previous,
  });
}

export function useAssignableNotaries(id: Uuid, enabled: boolean) {
  const client = useApiClient();
  return useQuery({
    queryKey: appointmentKeys.assignableNotaries(id),
    queryFn: () => client.get<AssignableNotary[]>('/backoffice/transfers/' + seg(id) + '/assignable-notaries'),
    enabled,
    staleTime: 0,
  });
}

export function useAssignNotary() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, notaryApplicationId }: { id: Uuid; notaryApplicationId: Uuid }) =>
      client.post<Transfer>('/backoffice/transfers/' + seg(id) + '/assign', { notaryApplicationId }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['backoffice', 'transfers'] }),
  });
}

export function useBackofficeCancelTransfer() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, reason }: { id: Uuid; reason: string }) =>
      client.post<Transfer>('/backoffice/transfers/' + seg(id) + '/cancel', { reason }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['backoffice', 'transfers'] }),
  });
}
