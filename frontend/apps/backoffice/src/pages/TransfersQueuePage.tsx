import { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  TRANSFER_CANCELLABLE_STATUSES,
  TRANSFER_STATUSES,
  useAssignNotary,
  useAssignableNotaries,
  useBackofficeCancelTransfer,
  useBackofficeTransfers,
  type Contact,
  type Transfer,
  type TransferStatus,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  ComboboxField,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  TextField,
  useEnumOptions,
  useFormat,
  type Tone,
} from '@motoria/ui';
import { appConfig } from '../config';
import { pageFrom, statusFrom } from './params';
import './appointments.css';

const ALL = '';
const STATUS_VALUES = [ALL, ...TRANSFER_STATUSES] as const;
const ORIGINS = ['LISTING', 'EXTERNAL'] as const;
type Origin = (typeof ORIGINS)[number];

export const TRANSFER_STATUS_TONES: Record<TransferStatus, Tone | 'neutral'> = {
  REQUESTED: 'warning',
  NOTARY_ASSIGNED: 'info',
  DOCUMENTS_PENDING: 'info',
  DRAFTING: 'info',
  PARTIES_REVIEW: 'warning',
  FEES_PENDING: 'warning',
  SCHEDULED: 'info',
  SIGNED: 'success',
  PRESENTED: 'info',
  DEFECTIVE: 'error',
  REGISTERED: 'success',
  CANCELLED: 'neutral',
};

type Panel = 'none' | 'assign' | 'cancel';

function isCancellable(status: TransferStatus): boolean {
  return (TRANSFER_CANCELLABLE_STATUSES as readonly string[]).includes(status);
}

/**
 * Bandeja de traspasos del backoffice (add-citas-y-compraventa, design D7): BACKOFFICE y ADMIN asignan o reasignan un
 * notario aliado asignable (habilitacion y poliza vigentes) y cancelan con motivo. Motoria no es notaria: solo coordina.
 */
export function TransfersQueuePage() {
  const { t } = useTranslation();
  const [searchParams, setSearchParams] = useSearchParams();
  const status = statusFrom(searchParams, STATUS_VALUES, ALL);
  const page = pageFrom(searchParams);
  const requestedOrigin = searchParams.get('origin') ?? '';
  const origin: Origin | '' = (ORIGINS as readonly string[]).includes(requestedOrigin) ? (requestedOrigin as Origin) : ALL;
  const transfers = useBackofficeTransfers(status as TransferStatus | '', page, origin);
  const originOptions = [
    { value: ALL, label: t('transfers.backoffice.allOrigins') },
    ...ORIGINS.map((value) => ({ value, label: t('transfers.origin.' + value) })),
  ];
  // Los filtros viajan en la URL; cambiar uno vuelve a la primera página y conserva el otro.
  const filters = (next: { status?: string; origin?: string; page?: number }) => {
    const params: Record<string, string> = {};
    const nextStatus = next.status ?? status;
    const nextOrigin = next.origin ?? origin;
    if (nextStatus) params.status = nextStatus;
    if (nextOrigin) params.origin = nextOrigin;
    if (next.page) params.page = String(next.page);
    setSearchParams(params);
  };
  const statusOptions = [
    { value: ALL, label: t('transfers.backoffice.allOpen') },
    ...useEnumOptions(TRANSFER_STATUSES, 'transfers.status'),
  ];
  const items = transfers.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('transfers.backoffice.intro')}>{t('transfers.backoffice.title')}</PageTitle>
      <div className="m-form-grid">
        <SelectField
          label={t('transfers.backoffice.statusFilter')}
          options={statusOptions}
          value={status}
          onChange={(event) => filters({ status: event.target.value })}
        />
        <SelectField
          label={t('transfers.backoffice.originFilter')}
          options={originOptions}
          value={origin}
          onChange={(event) => filters({ origin: event.target.value })}
        />
      </div>
      {transfers.isLoading ? <Loading /> : null}
      <ErrorAlert error={transfers.error} />
      {transfers.data && items.length === 0 ? <EmptyState>{t('transfers.backoffice.empty')}</EmptyState> : null}
      <ul className="m-bo-list">
        {items.map((transfer) => (
          <li key={transfer.id}>
            <TransferItem transfer={transfer} />
          </li>
        ))}
      </ul>
      {transfers.data && transfers.data.total > transfers.data.size ? (
        <Pagination
          page={page}
          size={transfers.data.size}
          total={transfers.data.total}
          onChange={(next) => filters({ page: next })}
        />
      ) : null}
    </>
  );
}

function contactText(contact: Contact | null, missing: string): string {
  if (!contact) return missing;
  return [contact.fullName, contact.phone, contact.email].filter(Boolean).join(' · ') || missing;
}

function TransferItem({ transfer }: { transfer: Transfer }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const assign = useAssignNotary();
  const cancel = useBackofficeCancelTransfer();
  const [panel, setPanel] = useState<Panel>('none');
  const [notaryId, setNotaryId] = useState('');
  const [reason, setReason] = useState('');
  const notaries = useAssignableNotaries(transfer.id, panel === 'assign');
  const titleId = 'bo-transfer-' + transfer.id;
  const open = isCancellable(transfer.status);
  // Trámite externo (add-tramite-notarial-externo): lo abrió su notario; Motoria no asigna otro, solo puede cancelarlo.
  const external = transfer.origin === 'EXTERNAL';
  const busy = assign.isPending || cancel.isPending;
  const missing = t('appointments.contactMissing');
  const consentLabel = (granted: boolean) =>
    granted ? t('transfers.consentState.granted') : t('transfers.consentState.missing');
  const notaryOptions = (notaries.data ?? [])
    .filter((item) => item.applicationId !== transfer.notary?.applicationId)
    .map((item) => ({
      value: item.applicationId,
      label:
        [item.fullName, item.officeName, item.officeProvince ? t('province.' + item.officeProvince) : null]
          .filter(Boolean)
          .join(' · ') || item.applicationId,
    }));

  return (
    <article className="m-card m-bo-card" aria-labelledby={titleId}>
      <header className="m-bo-card__header">
        <h2 id={titleId} className="m-bo-card__title">
          {transfer.listingTitle || t('appointments.untitled')}
        </h2>
        <Badge tone={TRANSFER_STATUS_TONES[transfer.status]}>{t('transfers.status.' + transfer.status)}</Badge>
      </header>
      <dl className="m-bo-dl">
        <dt>{t('transfers.backoffice.origin')}</dt>
        <dd>
          {t('transfers.origin.' + (external ? 'EXTERNAL' : 'LISTING'))}
          {external && transfer.externalPlate ? ' · ' + t('transfers.backoffice.plate', { plate: transfer.externalPlate }) : ''}
        </dd>
        <dt>{t('transfers.payerLabel')}</dt>
        <dd>{t('transfers.payer.' + transfer.costPayer)}</dd>
        {transfer.listingPrice !== null ? (
          <>
            <dt>{t('transfers.price')}</dt>
            <dd>{format.price(transfer.listingPrice, transfer.listingCurrency)}</dd>
          </>
        ) : null}
        <dt>{t('transfers.notaryTitle')}</dt>
        <dd>
          {transfer.notary ? transfer.notary.fullName ?? transfer.notary.applicationId : t('transfers.notaryPending')}
          {transfer.notary?.frozen ? (
            <Badge tone="error">{t('transfers.notaryFrozen')}</Badge>
          ) : null}
        </dd>
        {transfer.scheduledAt ? (
          <>
            <dt>{t('transfers.notary.scheduledAt')}</dt>
            <dd>{format.crDateTime(transfer.scheduledAt)}</dd>
          </>
        ) : null}
        <dt>{t('appointments.backoffice.buyer')}</dt>
        <dd>{contactText(transfer.buyerContact, missing)}</dd>
        <dt>{t('appointments.backoffice.seller')}</dt>
        <dd>{contactText(transfer.sellerContact, missing)}</dd>
      </dl>
      <p className="m-field__hint">
        {t('transfers.backoffice.consents', {
          buyer: consentLabel(transfer.buyerConsent.granted),
          seller: consentLabel(transfer.sellerConsent.granted),
        })}
      </p>
      {external ? <p className="m-field__hint">{t('transfers.backoffice.externalNote')}</p> : null}
      {transfer.statusNote ? <p>{t('transfers.note', { note: transfer.statusNote })}</p> : null}
      {transfer.cancellationReason ? (
        <p>{t('transfers.cancelledReason', { reason: transfer.cancellationReason })}</p>
      ) : null}
      {transfer.notary ? (
        <p>
          <Link to={'/transfers/' + transfer.id + '/case'}>{t('notaryCase.bo.openCase')}</Link>
        </p>
      ) : null}

      {open ? (
        <div className="m-actions">
          {external ? null : (
            <Button
              disabled={busy}
              aria-expanded={panel === 'assign'}
              onClick={() => setPanel(panel === 'assign' ? 'none' : 'assign')}
            >
              {transfer.notary ? t('transfers.backoffice.reassign') : t('transfers.backoffice.assign')}
            </Button>
          )}
          <Button
            variant="danger"
            disabled={busy}
            aria-expanded={panel === 'cancel'}
            onClick={() => setPanel(panel === 'cancel' ? 'none' : 'cancel')}
          >
            {t('transfers.backoffice.cancel')}
          </Button>
        </div>
      ) : null}

      {panel === 'assign' ? (
        <form
          className="m-form"
          onSubmit={(event) => {
            event.preventDefault();
            if (notaryId === '') return;
            assign.mutate(
              { id: transfer.id, notaryApplicationId: notaryId },
              {
                onSuccess: () => {
                  setPanel('none');
                  setNotaryId('');
                },
              },
            );
          }}
        >
          {notaries.isLoading ? <p aria-live="polite">{t('transfers.backoffice.loadingNotaries')}</p> : null}
          <ErrorAlert error={notaries.error} />
          {notaries.data && notaryOptions.length === 0 ? (
            <Alert tone="warning" title={t('transfers.backoffice.noNotaries')} />
          ) : null}
          {notaryOptions.length > 0 ? (
            <ComboboxField
              label={t('transfers.backoffice.notaryLabel')}
              options={notaryOptions}
              placeholder={t('combobox.placeholder')}
              required
              value={notaryId}
              onChange={(event) => setNotaryId(event.target.value)}
            />
          ) : null}
          <ErrorAlert error={assign.error} />
          <div className="m-actions">
            <Button type="submit" loading={assign.isPending} disabled={notaryId === ''}>
              {t('transfers.backoffice.assignSubmit')}
            </Button>
            <Button type="button" variant="secondary" onClick={() => setPanel('none')}>
              {t('transfers.backoffice.close')}
            </Button>
          </div>
        </form>
      ) : null}

      {panel === 'cancel' ? (
        <form
          className="m-form"
          onSubmit={(event) => {
            event.preventDefault();
            if (reason.trim() === '') return;
            cancel.mutate({ id: transfer.id, reason: reason.trim() }, { onSuccess: () => setPanel('none') });
          }}
        >
          <TextField
            label={t('transfers.backoffice.reasonLabel')}
            required
            maxLength={500}
            value={reason}
            onChange={(event) => setReason(event.target.value)}
          />
          <ErrorAlert error={cancel.error} />
          <div className="m-actions">
            <Button type="submit" variant="danger" loading={cancel.isPending} disabled={reason.trim() === ''}>
              {t('transfers.backoffice.cancelSubmit')}
            </Button>
            <Button type="button" variant="secondary" onClick={() => setPanel('none')}>
              {t('transfers.backoffice.close')}
            </Button>
          </div>
        </form>
      ) : null}
      {assign.isSuccess || cancel.isSuccess ? <Alert tone="success" title={t('transfers.backoffice.done')} /> : null}
    </article>
  );
}
