import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { csvCell } from './csv';
import { useApiClient } from './context';
import type { IsoDateTime, Page, Uuid } from './types';

// Integracion con OmniaBrain (add-integracion-omniabrain): sistema de registro de contratos, facturacion electronica,
// cobro, liquidaciones y tickets. El backoffice ve el estado, la bandeja de salida, la bitacora y las alertas, y en
// modo manual registra pagos y contratos a mano.

export const OMNIABRAIN_OUTBOX_STATUSES = ['PENDING', 'MANUAL', 'SENT', 'CONFIRMED', 'FAILED', 'DEAD'] as const;
export type OmniaBrainOutboxStatus = (typeof OMNIABRAIN_OUTBOX_STATUSES)[number];

export const OMNIABRAIN_LOG_DIRECTIONS = ['INBOUND', 'OUTBOUND', 'OPERATOR'] as const;
export type OmniaBrainLogDirection = (typeof OMNIABRAIN_LOG_DIRECTIONS)[number];

export const AGENCY_CONTRACT_STATUSES = ['ACTIVE', 'SUSPENDED', 'ENDED'] as const;
export type AgencyContractStatus = (typeof AGENCY_CONTRACT_STATUSES)[number];

export interface OmniaBrainStatus {
  enabled: boolean;
  adapter: string;
  simulator: boolean;
  paymentsThroughOmniaBrain: boolean;
  signingConfigured: boolean;
  webhookPath: string;
  outbox: Record<string, number>;
  openAlerts: number;
}

export interface OmniaBrainOutbound {
  id: Uuid;
  eventType: string;
  version: number;
  idempotencyKey: string;
  reference: string | null;
  status: OmniaBrainOutboxStatus;
  adapter: string;
  attempts: number;
  nextAttemptAt: IsoDateTime;
  lastError: string | null;
  externalRef: string | null;
  occurredAt: IsoDateTime;
  sentAt: IsoDateTime | null;
  confirmedAt: IsoDateTime | null;
  payload: string;
}

export interface OmniaBrainLogEntry {
  id: Uuid;
  at: IsoDateTime;
  direction: OmniaBrainLogDirection;
  eventType: string | null;
  eventId: string | null;
  reference: string | null;
  outcome: string;
  detail: string | null;
  actor: string;
}

export interface OmniaBrainAlert {
  id: Uuid;
  kind: 'UNCONFIRMED' | 'DEAD';
  outboxId: Uuid;
  eventType: string;
  reference: string | null;
  detail: string | null;
  createdAt: IsoDateTime;
  resolvedAt: IsoDateTime | null;
  resolvedBy: string | null;
}

export interface AgencyContract {
  dealerId: Uuid;
  contractRef: string;
  status: AgencyContractStatus;
  plan: string | null;
  maxListings: number | null;
  periodEnd: IsoDateTime | null;
  source: 'OMNIABRAIN' | 'MANUAL' | 'SIMULATOR';
  updatedAt: IsoDateTime;
  /** add-plan-maestro-comercial: precio mensual del plan configurado; null para un plan cotizado. */
  planMonthlyPrice?: number | null;
  planCurrency?: string | null;
}

export interface SetAgencyContract {
  contractRef: string;
  status: AgencyContractStatus;
  plan?: string | null;
  maxListings?: number | null;
  periodEnd?: IsoDateTime | null;
}

export interface OmniaBrainSimulation {
  status: string;
  outcome: string;
}

const BASE = '/backoffice/integrations/omniabrain';

export const omniaBrainKeys = {
  all: ['backoffice', 'omniabrain'] as const,
  status: () => ['backoffice', 'omniabrain', 'status'] as const,
  outbox: (status: string, type: string, page: number) =>
    ['backoffice', 'omniabrain', 'outbox', status, type, page] as const,
  log: (direction: string, page: number) => ['backoffice', 'omniabrain', 'log', direction, page] as const,
  alerts: () => ['backoffice', 'omniabrain', 'alerts'] as const,
  contracts: () => ['backoffice', 'omniabrain', 'contracts'] as const,
};

/** Fila CSV de un evento para la carga manual en OmniaBrain (celdas entrecomilladas y sin fórmulas, ver csvCell). */
export function outboxCsv(rows: readonly OmniaBrainOutbound[]): string {
  const header = ['eventId', 'type', 'version', 'idempotencyKey', 'reference', 'status', 'occurredAt', 'payload'];
  const lines = rows.map((row) =>
    [row.id, row.eventType, row.version, row.idempotencyKey, row.reference, row.status, row.occurredAt, row.payload]
      .map((value) => csvCell(value, ',', true))
      .join(','),
  );
  return [header.join(','), ...lines].join('\n');
}

export function useOmniaBrainStatus() {
  const client = useApiClient();
  return useQuery({ queryKey: omniaBrainKeys.status(), queryFn: () => client.get<OmniaBrainStatus>(BASE + '/status') });
}

export function useOmniaBrainOutbox(status: OmniaBrainOutboxStatus | '', type: string, page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: omniaBrainKeys.outbox(status, type, page),
    queryFn: () =>
      client.get<Page<OmniaBrainOutbound>>(BASE + '/outbox', {
        status: status || undefined,
        type: type || undefined,
        page,
        size: 50,
      }),
    placeholderData: (previous) => previous,
  });
}

export function useOmniaBrainLog(direction: OmniaBrainLogDirection | '', page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: omniaBrainKeys.log(direction, page),
    queryFn: () =>
      client.get<Page<OmniaBrainLogEntry>>(BASE + '/log', { direction: direction || undefined, page, size: 50 }),
    placeholderData: (previous) => previous,
  });
}

export function useOmniaBrainAlerts() {
  const client = useApiClient();
  return useQuery({
    queryKey: omniaBrainKeys.alerts(),
    queryFn: () => client.get<OmniaBrainAlert[]>(BASE + '/alerts', { open: true }),
  });
}

export function useAgencyContracts() {
  const client = useApiClient();
  return useQuery({
    queryKey: omniaBrainKeys.contracts(),
    queryFn: () => client.get<AgencyContract[]>(BASE + '/contracts'),
  });
}

/** Mutaciones del backoffice: al terminar se refresca toda la pagina de la integracion. */
function useOmniaBrainMutation<TVariables, TResult>(run: (variables: TVariables) => Promise<TResult>) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: run,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: omniaBrainKeys.all }),
  });
}

export function useRetryOutbound() {
  const client = useApiClient();
  return useOmniaBrainMutation((id: Uuid) => client.post<OmniaBrainOutbound>(BASE + '/outbox/' + seg(id) + '/retry'));
}

export function useMarkOutboundHandled() {
  const client = useApiClient();
  return useOmniaBrainMutation((id: Uuid) =>
    client.post<OmniaBrainOutbound>(BASE + '/outbox/' + seg(id) + '/handled'),
  );
}

export function useResolveOmniaBrainAlert() {
  const client = useApiClient();
  return useOmniaBrainMutation((id: Uuid) =>
    client.post<OmniaBrainAlert>(BASE + '/alerts/' + seg(id) + '/resolve'),
  );
}

export function useRunOmniaBrainReconciliation() {
  const client = useApiClient();
  return useOmniaBrainMutation(() => client.post<{ alerts: number }>(BASE + '/reconciliation/run'));
}

export function useMarkChargePaidManually() {
  const client = useApiClient();
  return useOmniaBrainMutation(
    (input: { chargeId: Uuid; paymentReference: string; invoiceKey?: string; invoiceUrl?: string; note?: string }) =>
      client.post<{ outcome: string }>(BASE + '/charges/' + seg(input.chargeId) + '/mark-paid', {
        paymentReference: input.paymentReference,
        invoiceKey: input.invoiceKey || null,
        invoiceUrl: input.invoiceUrl || null,
        note: input.note || null,
      }),
  );
}

export function useMarkChargeRefundedManually() {
  const client = useApiClient();
  return useOmniaBrainMutation((input: { chargeId: Uuid; creditNoteKey?: string; creditNoteUrl?: string }) =>
    client.post<{ outcome: string }>(BASE + '/charges/' + seg(input.chargeId) + '/mark-refunded', {
      creditNoteKey: input.creditNoteKey || null,
      creditNoteUrl: input.creditNoteUrl || null,
    }),
  );
}

export function useSetAgencyContract() {
  const client = useApiClient();
  return useOmniaBrainMutation((input: { dealerId: Uuid; contract: SetAgencyContract }) =>
    client.put<AgencyContract>(BASE + '/contracts/' + seg(input.dealerId), input.contract),
  );
}

// ---------- Simulador (solo demo) ----------

export function useSimulateOmniaBrainCharge() {
  const client = useApiClient();
  return useOmniaBrainMutation((input: { chargeId: Uuid; paid: boolean }) =>
    client.post<OmniaBrainSimulation>(BASE + '/simulator/charge', input),
  );
}

export function useSimulateOmniaBrainContract() {
  const client = useApiClient();
  return useOmniaBrainMutation((input: { dealerId: Uuid; contract: SetAgencyContract }) =>
    client.post<OmniaBrainSimulation>(BASE + '/simulator/contracts/' + seg(input.dealerId), input.contract),
  );
}

export function useSimulateOmniaBrainTicket() {
  const client = useApiClient();
  return useOmniaBrainMutation(
    (input: { caseReference: string; status: string; note?: string; clause?: string }) =>
      client.post<OmniaBrainSimulation>(BASE + '/simulator/ticket', input),
  );
}

export function useSimulateOmniaBrainReconciliation() {
  const client = useApiClient();
  return useOmniaBrainMutation((input: { reconciliationId: Uuid; note?: string }) =>
    client.post<OmniaBrainSimulation>(BASE + '/simulator/reconciliation', input),
  );
}
