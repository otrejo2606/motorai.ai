import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuditLog } from '@motoria/api';
import { Badge, Button, EmptyState, ErrorAlert, Loading, PageTitle, Pagination, SelectField, TextField, useFormat } from '@motoria/ui';
import { appConfig } from '../config';
import { pageFrom } from './params';

/** Registro de auditoría (A09, solo ADMIN): quién hizo qué acción sensible, cuándo, desde dónde y con qué resultado. */
export function AuditLogPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [searchParams, setSearchParams] = useSearchParams();
  const actor = searchParams.get('actor') ?? '';
  const action = searchParams.get('action') ?? '';
  const rawOutcome = searchParams.get('outcome') ?? '';
  const outcome = rawOutcome === 'OK' || rawOutcome === 'FAIL' ? rawOutcome : '';
  const page = pageFrom(searchParams);
  const [draftActor, setDraftActor] = useState(actor);
  const [draftAction, setDraftAction] = useState(action);
  const log = useAuditLog({ actor, action, outcome, page });
  const items = log.data?.items ?? [];

  const apply = (next: Record<string, string>) => {
    const params: Record<string, string> = {};
    for (const [key, value] of Object.entries({ actor, action, outcome, ...next })) {
      if (value) params[key] = value;
    }
    setSearchParams(params);
  };

  return (
    <>
      <PageTitle subtitle={t('backoffice.auditLog.subtitle')}>{t('backoffice.auditLog.title')}</PageTitle>
      <form
        className="m-form"
        onSubmit={(event) => {
          event.preventDefault();
          apply({ actor: draftActor.trim(), action: draftAction.trim(), page: '' });
        }}
      >
        <TextField label={t('backoffice.auditLog.actor')} value={draftActor} onChange={(event) => setDraftActor(event.target.value)} />
        <TextField label={t('backoffice.auditLog.action')} value={draftAction} onChange={(event) => setDraftAction(event.target.value)} />
        <SelectField
          label={t('backoffice.auditLog.outcome')}
          options={[
            { value: '', label: t('backoffice.auditLog.allOutcomes') },
            { value: 'OK', label: t('backoffice.auditLog.outcomeOK') },
            { value: 'FAIL', label: t('backoffice.auditLog.outcomeFAIL') },
          ]}
          value={outcome}
          onChange={(event) => apply({ outcome: event.target.value, page: '' })}
        />
        <Button type="submit">{t('backoffice.auditLog.search')}</Button>
      </form>
      {log.isLoading ? <Loading /> : null}
      <ErrorAlert error={log.error} />
      {log.data && items.length === 0 ? <EmptyState>{t('backoffice.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('backoffice.auditLog.title')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('backoffice.auditLog.when')}</th>
                <th scope="col">{t('backoffice.auditLog.actor')}</th>
                <th scope="col">{t('backoffice.auditLog.roles')}</th>
                <th scope="col">{t('backoffice.auditLog.action')}</th>
                <th scope="col">{t('backoffice.auditLog.resource')}</th>
                <th scope="col">{t('backoffice.auditLog.ip')}</th>
                <th scope="col">{t('backoffice.auditLog.outcome')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((entry) => (
                <tr key={entry.id}>
                  <td>{format.dateTime(entry.occurredAt)}</td>
                  <td>
                    <code>{entry.actor}</code>
                  </td>
                  <td>{entry.roles ?? ''}</td>
                  <td>
                    <code>{entry.action}</code>
                  </td>
                  <td>
                    <code>{entry.resource ?? ''}</code>
                  </td>
                  <td>{entry.clientIp ?? ''}</td>
                  <td>
                    <Badge tone={entry.outcome === 'OK' ? 'success' : 'error'}>
                      {t('backoffice.auditLog.outcome' + entry.outcome)}
                    </Badge>
                    {entry.errorCode ? <div>{entry.errorCode}</div> : null}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {log.data && log.data.total > log.data.size ? (
        <Pagination page={log.data.page} size={log.data.size} total={log.data.total} onChange={(next) => apply({ page: String(next) })} />
      ) : null}
    </>
  );
}
