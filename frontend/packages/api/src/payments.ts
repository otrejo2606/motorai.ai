import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import type { Charge, ChargeStatus, Page, Uuid } from './types';

// Cobros de las tarifas de Motoria (add-cobros-motoria). El pago ocurre en la pagina del proveedor; Motoria solo ve
// el estado del cobro.

export const paymentKeys = {
  charge: (id: string) => ['payments', 'charge', id] as const,
  mine: (page: number) => ['payments', 'mine', page] as const,
  adminCharges: (status: string, page: number) => ['backoffice', 'charges', status, page] as const,
};

/** Estados en los que el cobro todavia puede cambiar solo (el proveedor aun no confirma). */
export const CHARGE_WAITING_STATUSES: readonly ChargeStatus[] = ['PENDING', 'REFUND_PENDING'];

/**
 * Lleva al pagador a la pagina de pago. Solo se aceptan https o el mismo origen: una URL de otro esquema (javascript:,
 * data:) nunca se abre aunque llegara de la API.
 */
export function safeCheckoutUrl(url: string | null | undefined, origin: string): string | null {
  if (!url) return null;
  try {
    const parsed = new URL(url, origin);
    if (parsed.origin === new URL(origin).origin) return parsed.pathname + parsed.search + parsed.hash;
    return parsed.protocol === 'https:' ? parsed.href : null;
  } catch {
    return null;
  }
}

/**
 * Enlace a un comprobante electronico (o nota de credito): mismas reglas que la pagina de pago, solo https o el mismo
 * origen (comprobante de demostracion).
 */
export const safeDocumentUrl = safeCheckoutUrl;

/** Clave de un comprobante del simulador de OmniaBrain: nunca es un comprobante real. */
export function isDemoDocument(key: string | null | undefined): boolean {
  return Boolean(key && key.startsWith('DEMO-'));
}

/** «Mis pagos»: los cobros de la persona, del mas reciente al mas antiguo. */
export function useMyCharges(page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: paymentKeys.mine(page),
    queryFn: () => client.get<Page<Charge>>('/payments/charges/mine', { page, size: 20 }),
    placeholderData: (previous) => previous,
  });
}

export function useCharge(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: paymentKeys.charge(id ?? ''),
    queryFn: () => client.get<Charge>('/payments/charges/' + seg(id ?? '')),
    enabled: Boolean(id),
    // Mientras el proveedor no confirma, se consulta cada 3 s (el aviso del proveedor puede tardar).
    refetchInterval: (query) =>
      query.state.data && CHARGE_WAITING_STATUSES.includes(query.state.data.status) ? 3000 : false,
  });
}

/** Solo con el proveedor de desarrollo: simula el pago (succeed) o el rechazo de la tarjeta. */
export function useSandboxComplete() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ chargeId, succeed }: { chargeId: Uuid; succeed: boolean }) =>
      client.post<Charge>('/payments/charges/' + seg(chargeId) + '/sandbox-complete?succeed=' + String(succeed)),
    onSuccess: (charge) => {
      queryClient.setQueryData(paymentKeys.charge(charge.id), charge);
      // El pago desbloquea la inspeccion o la solicitud del informe: se refrescan sus vistas.
      for (const key of ['inspection', 'inspection-options', 'me', 'vehicle', 'promotions', 'verification-orders']) {
        void queryClient.invalidateQueries({ queryKey: [key] });
      }
    },
  });
}

export function useAdminCharges(status: ChargeStatus | '', page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: paymentKeys.adminCharges(status, page),
    queryFn: () =>
      client.get<Page<Charge>>('/admin/payments/charges', { status: status || undefined, page, size: 20 }),
    placeholderData: (previous) => previous,
  });
}

export function useRefundCharge() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ chargeId, reason }: { chargeId: Uuid; reason: string }) =>
      client.post<Charge>('/admin/payments/charges/' + seg(chargeId) + '/refund', { reason }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['backoffice', 'charges'] }),
  });
}
