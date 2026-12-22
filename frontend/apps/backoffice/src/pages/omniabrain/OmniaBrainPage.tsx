import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import {
  AGENCY_CONTRACT_STATUSES,
  OMNIABRAIN_LOG_DIRECTIONS,
  OMNIABRAIN_OUTBOX_STATUSES,
  outboxCsv,
  findAgencyPlan,
  useAgencyContracts,
  useAgencyPlans,
  useMarkChargePaidManually,
  useMarkChargeRefundedManually,
  useMarkOutboundHandled,
  useOmniaBrainAlerts,
  useOmniaBrainLog,
  useOmniaBrainOutbox,
  useOmniaBrainStatus,
  useResolveOmniaBrainAlert,
  useRetryOutbound,
  useRunOmniaBrainReconciliation,
  useSetAgencyContract,
  useSimulateOmniaBrainCharge,
  useSimulateOmniaBrainContract,
  useSimulateOmniaBrainReconciliation,
  useSimulateOmniaBrainTicket,
  type AgencyContractStatus,
  type OmniaBrainLogDirection,
  type OmniaBrainOutboxStatus,
  type OmniaBrainStatus,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  TextField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';

// Integracion con OmniaBrain (add-integracion-omniabrain, tarea 2.3): estado, alertas de la conciliacion diaria,
// bandeja de salida con reintento y exportacion para la carga manual, bitacora, contratos de agencias, acciones
// manuales del modo manual y controles del simulador de la demo.

const OUTBOX_TONES: Record<OmniaBrainOutboxStatus, 'success' | 'warning' | 'error' | 'info' | 'neutral'> = {
  PENDING: 'info',
  MANUAL: 'warning',
  SENT: 'info',
  CONFIRMED: 'success',
  FAILED: 'warning',
  DEAD: 'error',
};

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export function OmniaBrainPage({ isAdmin }: { isAdmin: boolean }) {
  const { t } = useTranslation();
  const status = useOmniaBrainStatus();
  if (status.isLoading) return <Loading />;
  if (!status.data) return <ErrorAlert error={status.error} />;
  const data = status.data;
  return (
    <>
      <PageTitle subtitle={t('omniabrain.subtitle')}>{t('omniabrain.title')}</PageTitle>
      <StatusCard status={data} />
      {!data.enabled ? <Alert tone="info">{t('omniabrain.disabledNotice')}</Alert> : null}
      <AlertsCard />
      <OutboxCard />
      <LogCard />
      <ContractsCard status={data} isAdmin={isAdmin} />
      {data.enabled && data.adapter === 'manual' && isAdmin ? <ManualChargesCard /> : null}
      {data.simulator ? <SimulatorCard /> : null}
    </>
  );
}

function StatusCard({ status }: { status: OmniaBrainStatus }) {
  const { t } = useTranslation();
  const reconcile = useRunOmniaBrainReconciliation();
  return (
    <Card title={t('omniabrain.status.title')}>
      <dl className="m-dl">
        <div className="m-dl__row">
          <dt>{t('omniabrain.status.enabled')}</dt>
          <dd>
            <Badge tone={status.enabled ? 'success' : 'neutral'}>
              {t(status.enabled ? 'omniabrain.status.on' : 'omniabrain.status.off')}
            </Badge>
          </dd>
        </div>
        <div className="m-dl__row">
          <dt>{t('omniabrain.status.adapter')}</dt>
          <dd>
            {t('omniabrain.adapters.' + status.adapter, { defaultValue: status.adapter })}
            {status.simulator ? (
              <>
                {' '}
                <Badge tone="warning">{t('omniabrain.status.demo')}</Badge>
              </>
            ) : null}
          </dd>
        </div>
        <div className="m-dl__row">
          <dt>{t('omniabrain.status.payments')}</dt>
          <dd>{t(status.paymentsThroughOmniaBrain ? 'omniabrain.status.yes' : 'omniabrain.status.no')}</dd>
        </div>
        <div className="m-dl__row">
          <dt>{t('omniabrain.status.signing')}</dt>
          <dd>{t(status.signingConfigured ? 'omniabrain.status.yes' : 'omniabrain.status.no')}</dd>
        </div>
        <div className="m-dl__row">
          <dt>{t('omniabrain.status.webhook')}</dt>
          <dd>
            <code>POST {status.webhookPath}</code>
          </dd>
        </div>
        <div className="m-dl__row">
          <dt>{t('omniabrain.status.outbox')}</dt>
          <dd>
            {OMNIABRAIN_OUTBOX_STATUSES.map((value) => (
              <span key={value}>
                <Badge tone={OUTBOX_TONES[value]}>
                  {t('omniabrain.outboxStatus.' + value)}: {status.outbox[value] ?? 0}
                </Badge>{' '}
              </span>
            ))}
          </dd>
        </div>
      </dl>
      {status.enabled ? (
        <div className="m-actions">
          <Button variant="secondary" loading={reconcile.isPending} onClick={() => reconcile.mutate(undefined)}>
            {t('omniabrain.status.reconcile')}
          </Button>
          {reconcile.data ? (
            <span className="m-text-muted">{t('omniabrain.status.reconciled', { count: reconcile.data.alerts })}</span>
          ) : null}
        </div>
      ) : null}
      <ErrorAlert error={reconcile.error} />
    </Card>
  );
}

function AlertsCard() {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const alerts = useOmniaBrainAlerts();
  const resolve = useResolveOmniaBrainAlert();
  const items = alerts.data ?? [];
  return (
    <Card title={t('omniabrain.alerts.title', { count: items.length })}>
      <ErrorAlert error={alerts.error ?? resolve.error} />
      {alerts.data && items.length === 0 ? <p className="m-text-muted">{t('omniabrain.alerts.empty')}</p> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <thead>
              <tr>
                <th>{t('omniabrain.alerts.kind')}</th>
                <th>{t('omniabrain.outbox.type')}</th>
                <th>{t('omniabrain.outbox.reference')}</th>
                <th>{t('omniabrain.alerts.detail')}</th>
                <th>{t('omniabrain.alerts.createdAt')}</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {items.map((alert) => (
                <tr key={alert.id}>
                  <td>
                    <Badge tone={alert.kind === 'DEAD' ? 'error' : 'warning'}>
                      {t('omniabrain.alerts.kinds.' + alert.kind)}
                    </Badge>
                  </td>
                  <td>{alert.eventType}</td>
                  <td>{alert.reference ?? '—'}</td>
                  <td>{alert.detail ?? '—'}</td>
                  <td>{format.dateTime(alert.createdAt)}</td>
                  <td>
                    <Button variant="secondary" disabled={resolve.isPending} onClick={() => resolve.mutate(alert.id)}>
                      {t('omniabrain.alerts.resolve')}
                    </Button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
    </Card>
  );
}

function OutboxCard() {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const [status, setStatus] = useState<OmniaBrainOutboxStatus | ''>('');
  const [type, setType] = useState('');
  const [page, setPage] = useState(0);
  const [open, setOpen] = useState<string | null>(null);
  const outbox = useOmniaBrainOutbox(status, type.trim(), page);
  const retry = useRetryOutbound();
  const handled = useMarkOutboundHandled();
  const statusOptions = useEnumOptions(OMNIABRAIN_OUTBOX_STATUSES, 'omniabrain.outboxStatus');
  const items = outbox.data?.items ?? [];

  const download = () => {
    const blob = new Blob([outboxCsv(items)], { type: 'text/csv;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = 'omniabrain-eventos.csv';
    link.click();
    URL.revokeObjectURL(url);
  };

  return (
    <Card title={t('omniabrain.outbox.title')}>
      <p className="m-text-muted">{t('omniabrain.outbox.intro')}</p>
      <div className="m-actions">
        <SelectField
          label={t('omniabrain.outbox.status')}
          placeholder={t('omniabrain.all')}
          options={statusOptions}
          value={status}
          onChange={(event) => {
            setStatus(event.target.value as OmniaBrainOutboxStatus | '');
            setPage(0);
          }}
        />
        <TextField
          label={t('omniabrain.outbox.type')}
          placeholder="usage.reported"
          maxLength={60}
          value={type}
          onChange={(event) => {
            setType(event.target.value);
            setPage(0);
          }}
        />
        <Button variant="secondary" disabled={items.length === 0} onClick={download}>
          {t('omniabrain.outbox.export')}
        </Button>
      </div>
      {outbox.isLoading ? <Loading /> : null}
      <ErrorAlert error={outbox.error ?? retry.error ?? handled.error} />
      {outbox.data && items.length === 0 ? <EmptyState>{t('omniabrain.outbox.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <thead>
              <tr>
                <th>{t('omniabrain.outbox.type')}</th>
                <th>{t('omniabrain.outbox.reference')}</th>
                <th>{t('omniabrain.outbox.status')}</th>
                <th>{t('omniabrain.outbox.attempts')}</th>
                <th>{t('omniabrain.outbox.occurredAt')}</th>
                <th>{t('omniabrain.outbox.lastError')}</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {items.map((event) => (
                <tr key={event.id}>
                  <td>
                    <Button variant="link" onClick={() => setOpen(open === event.id ? null : event.id)}>
                      {event.eventType}
                    </Button>
                    {open === event.id ? (
                      <pre className="m-text-muted">
                        {event.idempotencyKey}
                        {'\n'}
                        {event.payload}
                      </pre>
                    ) : null}
                  </td>
                  <td>{event.reference ?? '—'}</td>
                  <td>
                    <Badge tone={OUTBOX_TONES[event.status]}>{t('omniabrain.outboxStatus.' + event.status)}</Badge>
                  </td>
                  <td>{event.attempts}</td>
                  <td>{format.dateTime(event.occurredAt)}</td>
                  <td>{event.lastError ?? '—'}</td>
                  <td>
                    {event.status === 'FAILED' || event.status === 'DEAD' ? (
                      <Button variant="secondary" disabled={retry.isPending} onClick={() => retry.mutate(event.id)}>
                        {t('omniabrain.outbox.retry')}
                      </Button>
                    ) : null}
                    {event.status === 'MANUAL' ? (
                      <Button variant="secondary" disabled={handled.isPending} onClick={() => handled.mutate(event.id)}>
                        {t('omniabrain.outbox.handled')}
                      </Button>
                    ) : null}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {outbox.data && outbox.data.total > outbox.data.size ? (
        <Pagination page={outbox.data.page} size={outbox.data.size} total={outbox.data.total} onChange={setPage} />
      ) : null}
    </Card>
  );
}

function LogCard() {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const [direction, setDirection] = useState<OmniaBrainLogDirection | ''>('');
  const [page, setPage] = useState(0);
  const log = useOmniaBrainLog(direction, page);
  const options = useEnumOptions(OMNIABRAIN_LOG_DIRECTIONS, 'omniabrain.log.directions');
  const items = log.data?.items ?? [];
  return (
    <Card title={t('omniabrain.log.title')}>
      <SelectField
        label={t('omniabrain.log.direction')}
        placeholder={t('omniabrain.all')}
        options={options}
        value={direction}
        onChange={(event) => {
          setDirection(event.target.value as OmniaBrainLogDirection | '');
          setPage(0);
        }}
      />
      <ErrorAlert error={log.error} />
      {log.data && items.length === 0 ? <EmptyState>{t('omniabrain.log.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <thead>
              <tr>
                <th>{t('omniabrain.log.at')}</th>
                <th>{t('omniabrain.log.direction')}</th>
                <th>{t('omniabrain.outbox.type')}</th>
                <th>{t('omniabrain.outbox.reference')}</th>
                <th>{t('omniabrain.log.outcome')}</th>
                <th>{t('omniabrain.log.actor')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((entry) => (
                <tr key={entry.id}>
                  <td>{format.dateTime(entry.at)}</td>
                  <td>{t('omniabrain.log.directions.' + entry.direction)}</td>
                  <td>{entry.eventType ?? '—'}</td>
                  <td>{entry.reference ?? '—'}</td>
                  <td>
                    <Badge tone={entry.outcome.startsWith('REJECTED') ? 'error' : 'neutral'}>{entry.outcome}</Badge>
                    {entry.detail ? <span className="m-text-muted"> {entry.detail}</span> : null}
                  </td>
                  <td>{entry.actor}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {log.data && log.data.total > log.data.size ? (
        <Pagination page={log.data.page} size={log.data.size} total={log.data.total} onChange={setPage} />
      ) : null}
    </Card>
  );
}

function ContractsCard({ status, isAdmin }: { status: OmniaBrainStatus; isAdmin: boolean }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const contracts = useAgencyContracts();
  const plans = useAgencyPlans();
  const planList = plans.data?.plans ?? [];
  const set = useSetAgencyContract();
  const simulate = useSimulateOmniaBrainContract();
  const statusOptions = useEnumOptions(AGENCY_CONTRACT_STATUSES, 'omniabrain.contracts.statuses');
  const [dealerId, setDealerId] = useState('');
  const [contractRef, setContractRef] = useState('');
  const [contractStatus, setContractStatus] = useState<AgencyContractStatus>('ACTIVE');
  const [plan, setPlan] = useState('');
  const [maxListings, setMaxListings] = useState('');
  const [periodEnd, setPeriodEnd] = useState('');
  const items = contracts.data ?? [];
  const valid = UUID_PATTERN.test(dealerId.trim()) && contractRef.trim() !== '';

  const input = () => ({
    dealerId: dealerId.trim(),
    contract: {
      contractRef: contractRef.trim(),
      status: contractStatus,
      plan: plan.trim() || null,
      maxListings: maxListings.trim() === '' ? null : Number(maxListings),
      periodEnd: periodEnd ? new Date(periodEnd + 'T23:59:59').toISOString() : null,
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (valid) set.mutate(input());
  };

  return (
    <Card title={t('omniabrain.contracts.title')}>
      <p className="m-text-muted">{t('omniabrain.contracts.intro')}</p>
      {planList.length > 0 ? (
        <p className="m-text-muted">
          {t('commercial.bo.plans', {
            plans: planList
              .map((item) => item.code + ' (' + item.maxListings + ' · ' + format.price(item.monthlyPrice, item.currency) + ')')
              .join(', '),
          })}
        </p>
      ) : null}
      <ErrorAlert error={contracts.error} />
      {contracts.data && items.length === 0 ? <p className="m-text-muted">{t('omniabrain.contracts.empty')}</p> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <thead>
              <tr>
                <th>{t('omniabrain.contracts.dealer')}</th>
                <th>{t('omniabrain.contracts.reference')}</th>
                <th>{t('omniabrain.contracts.status')}</th>
                <th>{t('omniabrain.contracts.plan')}</th>
                <th>{t('omniabrain.contracts.maxListings')}</th>
                <th>{t('omniabrain.contracts.periodEnd')}</th>
                <th>{t('omniabrain.contracts.source')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((contract) => (
                <tr key={contract.dealerId}>
                  <td>
                    <code>{contract.dealerId}</code>
                  </td>
                  <td>{contract.contractRef}</td>
                  <td>
                    <Badge tone={contract.status === 'ACTIVE' ? 'success' : contract.status === 'SUSPENDED' ? 'warning' : 'neutral'}>
                      {t('omniabrain.contracts.statuses.' + contract.status)}
                    </Badge>
                  </td>
                  <td>
                    {contract.plan ?? '—'}
                    {contract.planMonthlyPrice != null ? (
                      <span className="m-field__hint">
                        {' '}
                        {t('commercial.bo.planPrice', { price: format.price(contract.planMonthlyPrice, contract.planCurrency) })}
                      </span>
                    ) : null}
                  </td>
                  <td>{contract.maxListings ?? t('omniabrain.contracts.unlimited')}</td>
                  <td>{contract.periodEnd ? format.dateTime(contract.periodEnd) : '—'}</td>
                  <td>{t('omniabrain.contracts.sources.' + contract.source)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {status.enabled && (isAdmin || status.simulator) ? (
        <form className="m-form" onSubmit={submit}>
          <TextField
            label={t('omniabrain.contracts.dealer')}
            hint={t('omniabrain.contracts.dealerHint')}
            required
            value={dealerId}
            onChange={(event) => setDealerId(event.target.value)}
          />
          <TextField
            label={t('omniabrain.contracts.reference')}
            required
            maxLength={120}
            value={contractRef}
            onChange={(event) => setContractRef(event.target.value)}
          />
          <SelectField
            label={t('omniabrain.contracts.status')}
            options={statusOptions}
            value={contractStatus}
            onChange={(event) => setContractStatus(event.target.value as AgencyContractStatus)}
          />
          <TextField
            label={t('omniabrain.contracts.plan')}
            maxLength={60}
            hint={planList.length > 0 ? t('commercial.bo.planHint') : undefined}
            value={plan}
            onChange={(event) => {
              setPlan(event.target.value);
              const known = findAgencyPlan(planList, event.target.value.trim());
              if (known) setMaxListings(String(known.maxListings));
            }}
          />
          <TextField
            label={t('omniabrain.contracts.maxListings')}
            type="number"
            min={0}
            value={maxListings}
            onChange={(event) => setMaxListings(event.target.value)}
          />
          <TextField
            label={t('omniabrain.contracts.periodEnd')}
            type="date"
            value={periodEnd}
            onChange={(event) => setPeriodEnd(event.target.value)}
          />
          <div className="m-actions">
            {isAdmin ? (
              <Button type="submit" loading={set.isPending} disabled={!valid}>
                {t('omniabrain.contracts.save')}
              </Button>
            ) : null}
            {status.simulator ? (
              <Button
                type="button"
                variant="secondary"
                loading={simulate.isPending}
                disabled={!valid}
                onClick={() => simulate.mutate(input())}
              >
                {t('omniabrain.simulator.sendContract')}
              </Button>
            ) : null}
          </div>
          {set.isSuccess ? <Badge tone="success">{t('omniabrain.saved')}</Badge> : null}
          {simulate.data ? <SimulationResult status={simulate.data.status} outcome={simulate.data.outcome} /> : null}
          <ErrorAlert error={set.error ?? simulate.error} />
        </form>
      ) : null}
    </Card>
  );
}

function ManualChargesCard() {
  const { t } = useTranslation();
  const paid = useMarkChargePaidManually();
  const refunded = useMarkChargeRefundedManually();
  const [chargeId, setChargeId] = useState('');
  const [documentKey, setDocumentKey] = useState('');
  const [documentUrl, setDocumentUrl] = useState('');
  const [paymentReference, setPaymentReference] = useState('');
  const [note, setNote] = useState('');
  const valid = UUID_PATTERN.test(chargeId.trim());
  return (
    <Card title={t('omniabrain.manual.title')}>
      <p className="m-text-muted">{t('omniabrain.manual.intro')}</p>
      <form className="m-form" onSubmit={(event) => event.preventDefault()}>
        <TextField
          label={t('omniabrain.manual.chargeId')}
          hint={t('omniabrain.manual.chargeIdHint')}
          required
          value={chargeId}
          onChange={(event) => setChargeId(event.target.value)}
        />
        <TextField
          label={t('omniabrain.manual.documentKey')}
          maxLength={60}
          value={documentKey}
          onChange={(event) => setDocumentKey(event.target.value)}
        />
        <TextField
          label={t('omniabrain.manual.documentUrl')}
          hint={t('omniabrain.manual.documentUrlHint')}
          type="url"
          maxLength={1000}
          value={documentUrl}
          onChange={(event) => setDocumentUrl(event.target.value)}
        />
        <TextField
          label={t('omniabrain.manual.paymentReference')}
          hint={t('omniabrain.manual.paymentReferenceHint')}
          maxLength={120}
          value={paymentReference}
          onChange={(event) => setPaymentReference(event.target.value)}
        />
        <TextField
          label={t('omniabrain.manual.note')}
          maxLength={300}
          value={note}
          onChange={(event) => setNote(event.target.value)}
        />
        <div className="m-actions">
          <Button
            type="button"
            loading={paid.isPending}
            disabled={!valid || !paymentReference.trim()}
            onClick={() =>
              paid.mutate({
                chargeId: chargeId.trim(),
                paymentReference: paymentReference.trim(),
                invoiceKey: documentKey.trim(),
                invoiceUrl: documentUrl.trim(),
                note,
              })
            }
          >
            {t('omniabrain.manual.markPaid')}
          </Button>
          <Button
            type="button"
            variant="secondary"
            loading={refunded.isPending}
            disabled={!valid}
            onClick={() =>
              refunded.mutate({
                chargeId: chargeId.trim(),
                creditNoteKey: documentKey.trim(),
                creditNoteUrl: documentUrl.trim(),
              })
            }
          >
            {t('omniabrain.manual.markRefunded')}
          </Button>
        </div>
        {paid.data ? <Badge tone="success">{t('omniabrain.manual.done', { outcome: paid.data.outcome })}</Badge> : null}
        {refunded.data ? (
          <Badge tone="success">{t('omniabrain.manual.done', { outcome: refunded.data.outcome })}</Badge>
        ) : null}
        <ErrorAlert error={paid.error ?? refunded.error} />
      </form>
    </Card>
  );
}

function SimulatorCard() {
  const { t } = useTranslation();
  const charge = useSimulateOmniaBrainCharge();
  const ticket = useSimulateOmniaBrainTicket();
  const reconciliation = useSimulateOmniaBrainReconciliation();
  const [chargeId, setChargeId] = useState('');
  const [caseReference, setCaseReference] = useState('');
  const [ticketStatus, setTicketStatus] = useState('IN_REVIEW');
  const [ticketNote, setTicketNote] = useState('');
  const [clause, setClause] = useState('');
  const [reconciliationId, setReconciliationId] = useState('');
  const result = charge.data ?? ticket.data ?? reconciliation.data;
  return (
    <Card title={t('omniabrain.simulator.title')}>
      <Alert tone="warning">{t('omniabrain.simulator.notice')}</Alert>
      <form className="m-form" onSubmit={(event) => event.preventDefault()}>
        <TextField
          label={t('omniabrain.manual.chargeId')}
          value={chargeId}
          onChange={(event) => setChargeId(event.target.value)}
        />
        <div className="m-actions">
          <Button
            type="button"
            disabled={!UUID_PATTERN.test(chargeId.trim()) || charge.isPending}
            onClick={() => charge.mutate({ chargeId: chargeId.trim(), paid: true })}
          >
            {t('omniabrain.simulator.chargePaid')}
          </Button>
          <Button
            type="button"
            variant="secondary"
            disabled={!UUID_PATTERN.test(chargeId.trim()) || charge.isPending}
            onClick={() => charge.mutate({ chargeId: chargeId.trim(), paid: false })}
          >
            {t('omniabrain.simulator.chargeFailed')}
          </Button>
        </div>
      </form>
      <form
        className="m-form"
        onSubmit={(event) => {
          event.preventDefault();
          ticket.mutate({
            caseReference: caseReference.trim(),
            status: ticketStatus.trim().toUpperCase(),
            note: ticketNote.trim() || undefined,
            clause: clause.trim() || undefined,
          });
        }}
      >
        <TextField
          label={t('omniabrain.simulator.caseReference')}
          placeholder="MOT-A-12345"
          maxLength={40}
          value={caseReference}
          onChange={(event) => setCaseReference(event.target.value)}
        />
        <TextField
          label={t('omniabrain.simulator.ticketStatus')}
          hint={t('omniabrain.simulator.ticketStatusHint')}
          maxLength={30}
          value={ticketStatus}
          onChange={(event) => setTicketStatus(event.target.value)}
        />
        <TextField
          label={t('omniabrain.manual.note')}
          maxLength={1000}
          value={ticketNote}
          onChange={(event) => setTicketNote(event.target.value)}
        />
        <TextField
          label={t('omniabrain.simulator.clause')}
          maxLength={200}
          value={clause}
          onChange={(event) => setClause(event.target.value)}
        />
        <Button type="submit" variant="secondary" loading={ticket.isPending} disabled={caseReference.trim() === ''}>
          {t('omniabrain.simulator.sendTicket')}
        </Button>
      </form>
      <form
        className="m-form"
        onSubmit={(event) => {
          event.preventDefault();
          reconciliation.mutate({ reconciliationId: reconciliationId.trim() });
        }}
      >
        <TextField
          label={t('omniabrain.simulator.reconciliationId')}
          value={reconciliationId}
          onChange={(event) => setReconciliationId(event.target.value)}
        />
        <Button
          type="submit"
          variant="secondary"
          loading={reconciliation.isPending}
          disabled={!UUID_PATTERN.test(reconciliationId.trim())}
        >
          {t('omniabrain.simulator.confirmReconciliation')}
        </Button>
      </form>
      {result ? <SimulationResult status={result.status} outcome={result.outcome} /> : null}
      <ErrorAlert error={charge.error ?? ticket.error ?? reconciliation.error} />
    </Card>
  );
}

function SimulationResult({ status, outcome }: { status: string; outcome: string }) {
  const { t } = useTranslation();
  return (
    <p>
      <Badge tone={status === 'OK' ? 'success' : 'error'}>{t('omniabrain.simulator.result', { status, outcome })}</Badge>
    </p>
  );
}
