import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import { DEFAULT_PAGE_SIZE } from './hooks';
import type {
  BackofficeVerificationOrder,
  CreateVerificationOrderRequest,
  Page,
  SaveVerificationResultsRequest,
  Uuid,
  VerificationLevel,
  VerificationOffers,
  VerificationOrder,
  VerificationReport,
  VerificationShareLink,
  VerificationStatus,
} from './types';

// «Verificar otro carro» como orden pagada (add-orden-verificacion). Se paga primero con el flujo de cobros de
// Motoria; el backoffice procesa la orden y el informe se comparte con un enlace que no se puede adivinar.

export const verificationKeys = {
  offers: () => ['verification-orders', 'offers'] as const,
  mine: (page: number) => ['verification-orders', 'mine', page] as const,
  order: (id: Uuid) => ['verification-orders', 'order', id] as const,
  report: (id: Uuid) => ['verification-orders', 'report', id] as const,
  shared: (token: string) => ['verification-reports', token] as const,
  tray: (status: string, page: number) => ['backoffice', 'verification-orders', status, page] as const,
  trayOrder: (id: Uuid) => ['backoffice', 'verification-order', id] as const,
};

/** Codigo de orden VER-XXXXX (sin 0, O, 1, I ni L). */
export const VERIFICATION_CODE = /^VER-[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{5}$/;

/** Forma del token de un informe compartido (32 bytes en base64url). Evita llamar a la API con basura. */
export function isReportToken(token: string | null | undefined): token is string {
  return typeof token === 'string' && /^[A-Za-z0-9_-]{43}$/.test(token);
}

/** URL absoluta para compartir; solo con una ruta interna /informe/{token}. */
export function reportShareUrl(origin: string, path: string): string | null {
  if (!/^\/informe\/[A-Za-z0-9_-]{43}$/.test(path)) return null;
  try {
    return new URL(path, origin).href;
  } catch {
    return null;
  }
}

/** Estados en los que la orden todavia avanza sola (el portal consulta de nuevo). */
export const VERIFICATION_OPEN_STATUSES: readonly VerificationStatus[] = [
  'PENDING_PAYMENT',
  'PAID',
  'IN_PROGRESS',
  'WAITING_OWNER',
];

/** Pasos que ve quien pidio la orden; WAITING_OWNER solo existe en la evaluacion completa. */
export function verificationSteps(level: VerificationLevel): VerificationStatus[] {
  return level === 'FULL'
    ? ['PENDING_PAYMENT', 'PAID', 'IN_PROGRESS', 'WAITING_OWNER', 'DELIVERED']
    : ['PENDING_PAYMENT', 'PAID', 'IN_PROGRESS', 'DELIVERED'];
}

/** Acciones de quien pidio la orden (las mismas reglas que el backend). */
export function verificationOrderActions(order: Pick<VerificationOrder, 'status' | 'checkoutUrl'>) {
  return {
    pay: order.status === 'PENDING_PAYMENT' && Boolean(order.checkoutUrl),
    cancel: order.status === 'PENDING_PAYMENT',
    viewReport: order.status === 'DELIVERED',
    share: order.status === 'DELIVERED',
  };
}

/** Acciones del backoffice segun el estado y el nivel (las mismas reglas que el backend). */
export function backofficeVerificationActions(order: Pick<BackofficeVerificationOrder, 'status' | 'level' | 'partnerId'>) {
  const working = order.status === 'IN_PROGRESS' || order.status === 'WAITING_OWNER';
  const paidOpen = order.status === 'PAID' || working;
  const full = order.level === 'FULL';
  return {
    start: order.status === 'PAID',
    registry: working,
    assignPartner: full && paidOpen,
    waitOwner: full && order.status === 'IN_PROGRESS' && Boolean(order.partnerId),
    ownerReady: order.status === 'WAITING_OWNER',
    edit: working,
    deliver: order.status === 'IN_PROGRESS',
    refund: paidOpen,
  };
}

export function useVerificationOffers() {
  const client = useApiClient();
  return useQuery({
    queryKey: verificationKeys.offers(),
    queryFn: () => client.get<VerificationOffers>('/verification-orders/offers'),
    staleTime: 60_000,
  });
}

export function useCreateVerificationOrder() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (request: CreateVerificationOrderRequest) => client.post<VerificationOrder>('/verification-orders', request),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['verification-orders', 'mine'] }),
  });
}

export function useMyVerificationOrders(page = 0, enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: verificationKeys.mine(page),
    queryFn: () => client.get<Page<VerificationOrder>>('/verification-orders', { page, size: DEFAULT_PAGE_SIZE }),
    enabled,
    placeholderData: (previous) => previous,
    // Mientras alguna orden sigue abierta, se refresca cada 30 s.
    refetchInterval: (query) =>
      query.state.data?.items.some((order) => VERIFICATION_OPEN_STATUSES.includes(order.status)) ? 30_000 : false,
  });
}

export function useCancelVerificationOrder() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: Uuid) => client.post<VerificationOrder>('/verification-orders/' + seg(id) + '/cancel'),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['verification-orders'] }),
  });
}

export function useVerificationReport(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: verificationKeys.report(id ?? ''),
    queryFn: () => client.get<VerificationReport>('/verification-orders/' + seg(id ?? '') + '/report'),
    enabled: Boolean(id),
  });
}

export function useShareVerificationReport() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: Uuid) => client.post<VerificationShareLink>('/verification-orders/' + seg(id) + '/share-link'),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['verification-orders', 'mine'] }),
  });
}

export function useRevokeVerificationShare() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: Uuid) => client.delete<VerificationOrder>('/verification-orders/' + seg(id) + '/share-link'),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['verification-orders', 'mine'] }),
  });
}

/** Informe compartido: publico y de solo lectura. */
export function useSharedVerificationReport(token: string | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: verificationKeys.shared(token ?? ''),
    queryFn: () => client.get<VerificationReport>('/verification-reports/' + seg(token ?? '')),
    enabled: isReportToken(token),
    retry: false,
  });
}

// ---------- Backoffice ----------

export function useBackofficeVerificationOrders(status: VerificationStatus | '', page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: verificationKeys.tray(status, page),
    queryFn: () =>
      client.get<Page<BackofficeVerificationOrder>>('/backoffice/verification-orders', {
        status: status || undefined,
        page,
        size: DEFAULT_PAGE_SIZE,
      }),
    placeholderData: (previous) => previous,
  });
}

export function useBackofficeVerificationOrder(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: verificationKeys.trayOrder(id ?? ''),
    queryFn: () => client.get<BackofficeVerificationOrder>('/backoffice/verification-orders/' + seg(id ?? '')),
    enabled: Boolean(id),
  });
}

export type BackofficeVerificationAction =
  | { kind: 'start' }
  | { kind: 'registry' }
  | { kind: 'partner'; partnerId: Uuid }
  | { kind: 'waitOwner' }
  | { kind: 'ownerReady' }
  | { kind: 'inspection'; inspectionId: Uuid | null }
  | { kind: 'results'; results: SaveVerificationResultsRequest }
  | { kind: 'deliver' }
  | { kind: 'refund'; reason: string };

export function useBackofficeVerificationAction(id: Uuid) {
  const client = useApiClient();
  const queryClient = useQueryClient();
  const base = '/backoffice/verification-orders/' + seg(id);
  return useMutation({
    mutationFn: (action: BackofficeVerificationAction) => {
      switch (action.kind) {
        case 'start':
          return client.post<BackofficeVerificationOrder>(base + '/start');
        case 'registry':
          return client.post<BackofficeVerificationOrder>(base + '/registry-check');
        case 'partner':
          return client.put<BackofficeVerificationOrder>(base + '/partner', { partnerId: action.partnerId });
        case 'waitOwner':
          return client.post<BackofficeVerificationOrder>(base + '/waiting-owner');
        case 'ownerReady':
          return client.post<BackofficeVerificationOrder>(base + '/owner-ready');
        case 'inspection':
          return client.put<BackofficeVerificationOrder>(base + '/inspection', { inspectionId: action.inspectionId });
        case 'results':
          return client.put<BackofficeVerificationOrder>(base + '/results', action.results);
        case 'deliver':
          return client.post<BackofficeVerificationOrder>(base + '/deliver');
        case 'refund':
          return client.post<BackofficeVerificationOrder>(base + '/refund', { reason: action.reason });
      }
    },
    onSuccess: (order) => {
      queryClient.setQueryData(verificationKeys.trayOrder(order.id), order);
      void queryClient.invalidateQueries({ queryKey: ['backoffice', 'verification-orders'] });
    },
  });
}
