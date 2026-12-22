import { useQuery } from '@tanstack/react-query';
import { useApiClient } from './context';
import type { IsoDateTime, Page } from './types';

/** Fila del registro de auditoría (A09): solo ids y códigos, nunca datos personales. */
export interface AuditLogEntry {
  id: number;
  occurredAt: IsoDateTime;
  actor: string;
  roles: string | null;
  action: string;
  resource: string | null;
  clientIp: string | null;
  outcome: 'OK' | 'FAIL';
  errorCode: string | null;
}

export const AUDIT_OUTCOMES = ['OK', 'FAIL'] as const;

export interface AuditLogFilter {
  actor?: string;
  action?: string;
  outcome?: '' | 'OK' | 'FAIL';
  page?: number;
}

/** Registro de auditoría del backoffice (solo ADMIN). */
export function useAuditLog(filter: AuditLogFilter) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['audit-log', filter.actor ?? '', filter.action ?? '', filter.outcome ?? '', filter.page ?? 0],
    queryFn: () =>
      client.get<Page<AuditLogEntry>>('/admin/audit-log', {
        actor: filter.actor || undefined,
        action: filter.action || undefined,
        outcome: filter.outcome || undefined,
        page: filter.page ?? 0,
        size: 50,
      }),
    placeholderData: (previous) => previous,
  });
}
