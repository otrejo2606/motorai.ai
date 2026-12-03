import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAdvanceTransfer, useNotaryTransfers, type Transfer, type TransferStatus } from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  TextAreaField,
  TextField,
  costaRicaLocalToIso,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../../config';
import { ContactDetails } from '../appointments/ContactDetails';
import { transferTone } from '../appointments/appointmentUtils';
import '../appointments/appointments.css';

/**
 * Portal del notario aliado (add-citas-y-compraventa, design D7): traspasos que Motoria le asigno y los cambios de
 * estado que puede hacer. Los datos de cada parte solo aparecen con su autorizacion vigente (Ley 8968).
 */
export function NotaryTransfersPage() {
  const { t } = useTranslation();
  const [page, setPage] = useState(0);
  const transfers = useNotaryTransfers(page);
  const items = transfers.data?.items ?? [];

  return (
    <>
      <PageTitle>{t('transfers.notary.title')}</PageTitle>
      <p>{t('transfers.notary.intro')}</p>
      <p>
        <Link className="m-appt-link" to="/notary">
          {t('notary.nav.portal')}
        </Link>
      </p>
      {transfers.isLoading ? <Loading /> : null}
      <ErrorAlert error={transfers.error} />
      {transfers.data && items.length === 0 ? <EmptyState>{t('transfers.notary.empty')}</EmptyState> : null}
      <ul className="m-appt-list">
        {items.map((transfer) => (
          <li key={transfer.id}>
            <AssignedTransferCard transfer={transfer} />
          </li>
        ))}
      </ul>
      {transfers.data && transfers.data.total > transfers.data.size ? (
        <Pagination page={page} size={transfers.data.size} total={transfers.data.total} onChange={setPage} />
      ) : null}
    </>
  );
}

function AssignedTransferCard({ transfer }: { transfer: Transfer }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const advance = useAdvanceTransfer();
  const moveOptions = useEnumOptions(transfer.allowedMoves, 'transfers.status');
  const [target, setTarget] = useState<TransferStatus | ''>('');
  const [scheduledLocal, setScheduledLocal] = useState('');
  const [note, setNote] = useState('');
  const [done, setDone] = useState(false);
  const titleId = 'assigned-' + transfer.id;
  const scheduledIso = scheduledLocal === '' ? null : costaRicaLocalToIso(scheduledLocal);
  const needsDate = target === 'SCHEDULED';
  const canSubmit = target !== '' && (!needsDate || scheduledIso !== null);

  return (
    <article className="m-card m-appt-card" aria-labelledby={titleId}>
      <header className="m-appt-card__header">
        <h3 id={titleId} className="m-appt-card__title">
          {transfer.listingTitle || t('appointments.untitled')}
        </h3>
        <Badge tone={transferTone(transfer.status)}>{t('transfers.status.' + transfer.status)}</Badge>
      </header>
      <dl className="m-appt-dl">
        <dt>{t('transfers.payerLabel')}</dt>
        <dd>{t('transfers.payer.' + transfer.costPayer)}</dd>
        {transfer.listingPrice !== null ? (
          <>
            <dt>{t('transfers.price')}</dt>
            <dd>{format.price(transfer.listingPrice, transfer.listingCurrency)}</dd>
          </>
        ) : null}
      </dl>
      {transfer.scheduledAt ? <p>{t('transfers.scheduledAt', { when: format.crDateTime(transfer.scheduledAt) })}</p> : null}
      {transfer.statusNote ? <p>{t('transfers.note', { note: transfer.statusNote })}</p> : null}

      <div className="m-appt-section m-appt-parties">
        {transfer.buyerContact ? (
          <ContactDetails title={t('transfers.notary.buyer')} contact={transfer.buyerContact} />
        ) : (
          <div className="m-appt-contact">
            <h4 className="m-appt-contact__title">{t('transfers.notary.buyer')}</h4>
            <p className="m-field__hint">{t('transfers.notary.noConsent')}</p>
          </div>
        )}
        {transfer.sellerContact ? (
          <ContactDetails title={t('transfers.notary.seller')} contact={transfer.sellerContact} />
        ) : (
          <div className="m-appt-contact">
            <h4 className="m-appt-contact__title">{t('transfers.notary.seller')}</h4>
            <p className="m-field__hint">{t('transfers.notary.noConsent')}</p>
          </div>
        )}
      </div>

      {transfer.allowedMoves.length === 0 ? (
        <p className="m-field__hint">{t('transfers.notary.noMoves')}</p>
      ) : (
        <form
          className="m-form m-appt-section"
          noValidate
          onSubmit={(event) => {
            event.preventDefault();
            if (!canSubmit || target === '') return;
            setDone(false);
            advance.mutate(
              {
                id: transfer.id,
                body: { status: target, scheduledAt: needsDate ? scheduledIso : null, note: note.trim() || null },
              },
              {
                onSuccess: () => {
                  setDone(true);
                  setTarget('');
                  setNote('');
                  setScheduledLocal('');
                },
              },
            );
          }}
        >
          <fieldset className="m-fieldset">
            <legend>{t('transfers.notary.movesLegend')}</legend>
            <SelectField
              label={t('transfers.notary.target')}
              options={moveOptions}
              placeholder={t('common.select')}
              value={target}
              onChange={(event) => setTarget(event.target.value as TransferStatus | '')}
            />
            {needsDate ? (
              <TextField
                type="datetime-local"
                label={t('transfers.notary.scheduledAt')}
                value={scheduledLocal}
                required
                onChange={(event) => setScheduledLocal(event.target.value)}
              />
            ) : null}
            <TextAreaField
              label={t('transfers.notary.note')}
              hint={t('transfers.notary.noteHint')}
              maxLength={1000}
              rows={3}
              value={note}
              onChange={(event) => setNote(event.target.value)}
            />
            <div className="m-actions">
              <Button type="submit" loading={advance.isPending} disabled={!canSubmit}>
                {t('transfers.notary.submit')}
              </Button>
            </div>
          </fieldset>
          <ErrorAlert error={advance.error} />
          {done ? <Alert tone="success" title={t('transfers.notary.done')} /> : null}
        </form>
      )}
    </article>
  );
}
