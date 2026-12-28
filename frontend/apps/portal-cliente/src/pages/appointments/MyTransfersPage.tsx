import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  useCancelTransfer,
  useMyTransfers,
  useTransferConsent,
  type Transfer,
  type TransferConsent,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  TextField,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../../config';
import { transferTone } from './appointmentUtils';
import './appointments.css';

const CANCELLABLE = ['REQUESTED', 'NOTARY_ASSIGNED', 'DOCUMENTS_PENDING', 'SCHEDULED'];

/**
 * «Mis traspasos» (add-citas-y-compraventa): estado del traspaso con notario aliado, quien paga, el notario asignado y
 * la autorizacion separada y revocable para compartir los datos de la persona con el notario (Ley 8968, design D8). El
 * texto completo se muestra antes del boton «Autorizar»; si el texto cambia, la autorizacion anterior deja de valer y
 * se pide de nuevo.
 */
export function MyTransfersPage() {
  const { t } = useTranslation();
  const [page, setPage] = useState(0);
  const transfers = useMyTransfers(page);
  const items = transfers.data?.items ?? [];

  return (
    <>
      <PageTitle>{t('transfers.title')}</PageTitle>
      <p>{t('transfers.intro')}</p>
      {transfers.isLoading ? <Loading /> : null}
      <ErrorAlert error={transfers.error} />
      {transfers.data && items.length === 0 ? <EmptyState>{t('transfers.empty')}</EmptyState> : null}
      <ul className="m-appt-list">
        {items.map((transfer) => (
          <li key={transfer.id}>
            <TransferCard transfer={transfer} />
          </li>
        ))}
      </ul>
      {transfers.data && transfers.data.total > transfers.data.size ? (
        <Pagination page={page} size={transfers.data.size} total={transfers.data.total} onChange={setPage} />
      ) : null}
    </>
  );
}

function TransferCard({ transfer }: { transfer: Transfer }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const consent = useTransferConsent();
  const cancel = useCancelTransfer();
  const [confirming, setConfirming] = useState(false);
  const [reason, setReason] = useState('');
  const isBuyer = transfer.viewerRole === 'BUYER';
  const mine: TransferConsent = isBuyer ? transfer.buyerConsent : transfer.sellerConsent;
  const other: TransferConsent = isBuyer ? transfer.sellerConsent : transfer.buyerConsent;
  const titleId = 'transfer-' + transfer.id;
  const cancellable = CANCELLABLE.includes(transfer.status);
  // granted llega en false cuando la version guardada no es la vigente; si no fue revocada, el texto cambio.
  const outdated = !mine.granted && !mine.revokedAt && mine.version !== null && mine.version !== transfer.consentVersion;

  return (
    <article className="m-card m-appt-card" aria-labelledby={titleId}>
      <header className="m-appt-card__header">
        <h3 id={titleId} className="m-appt-card__title">
          {transfer.listingTitle || t('appointments.untitled')}
        </h3>
        <Badge tone={transferTone(transfer.status)}>{t('transfers.status.' + transfer.status)}</Badge>
      </header>
      <p>{t(isBuyer ? 'transfers.roleBuyer' : 'transfers.roleSeller')}</p>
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
      {transfer.origin === 'EXTERNAL' ? <p className="m-field__hint">{t('transfers.externalNotice')}</p> : null}
      <p>
        {transfer.listingId ? (
          <Link className="m-appt-link" to={'/listings/' + transfer.listingId}>
            {t('appointments.viewListing')}
          </Link>
        ) : null}
        {transfer.notary && transfer.status !== 'CANCELLED' ? (
          <>
            {' · '}
            {/* add-modulo-notarios: expediente, borrador y aceptacion con codigo. */}
            <Link className="m-appt-link" to={'/transfers/' + transfer.id + '/review'}>
              <strong>{transfer.status === 'PARTIES_REVIEW' ? t('notaryCase.review.title') : t('notaryCase.review.titleCase')}</strong>
            </Link>
          </>
        ) : null}
      </p>

      <section className="m-appt-section" aria-label={t('transfers.notaryTitle')}>
        <h4>{t('transfers.notaryTitle')}</h4>
        {transfer.notary ? (
          <dl className="m-appt-dl">
            <dt>{t('appointments.contactName')}</dt>
            <dd>{transfer.notary.fullName}</dd>
            {transfer.notary.officeName ? (
              <>
                <dt>{t('transfers.notaryOffice')}</dt>
                <dd>
                  {transfer.notary.officeName}
                  {transfer.notary.officeProvince ? ', ' + t('province.' + transfer.notary.officeProvince) : ''}
                </dd>
              </>
            ) : null}
            {transfer.notary.professionalPhone ? (
              <>
                <dt>{t('transfers.notaryPhone')}</dt>
                <dd>
                  <a className="m-appt-link" href={'tel:' + transfer.notary.professionalPhone.replace(/[^0-9+]/g, '')}>
                    {transfer.notary.professionalPhone}
                  </a>
                </dd>
              </>
            ) : null}
            {transfer.notary.professionalEmail ? (
              <>
                <dt>{t('transfers.notaryEmail')}</dt>
                <dd>
                  <a className="m-appt-link" href={'mailto:' + transfer.notary.professionalEmail}>
                    {transfer.notary.professionalEmail}
                  </a>
                </dd>
              </>
            ) : null}
          </dl>
        ) : (
          <p className="m-field__hint">{t('transfers.notaryPending')}</p>
        )}
        {transfer.scheduledAt ? <p>{t('transfers.scheduledAt', { when: format.crDateTime(transfer.scheduledAt) })}</p> : null}
        {transfer.statusNote ? <p>{t('transfers.note', { note: transfer.statusNote })}</p> : null}
        {transfer.cancellationReason ? (
          <p>{t('transfers.cancelledReason', { reason: transfer.cancellationReason })}</p>
        ) : null}
      </section>

      {transfer.status !== 'CANCELLED' ? (
        <section className="m-appt-section" aria-labelledby={titleId + '-consent'}>
          <h4 id={titleId + '-consent'}>{t('transfers.consentTitle')}</h4>
          <p>{t('transfers.consentText')}</p>
          <p className="m-field__hint">{t('transfers.consentVersion', { version: transfer.consentVersion })}</p>
          {mine.granted ? (
            <Alert
              tone="success"
              title={t('transfers.consentGiven', { date: format.dateTime(mine.grantedAt), version: mine.version ?? '' })}
            />
          ) : outdated ? (
            // La autorizacion anterior fue sobre otro texto: ya no vale (Ley 8968) y se pide de nuevo con el texto vigente.
            <Alert tone="warning" title={t('transfers.consentOutdated', { version: transfer.consentVersion })} />
          ) : (
            <Alert tone="warning" title={t('transfers.consentMissing')}>
              {mine.revokedAt ? <p>{t('transfers.consentRevoked', { date: format.dateTime(mine.revokedAt) })}</p> : null}
            </Alert>
          )}
          <p>
            {t('transfers.otherConsent')}{' '}
            <Badge tone={other.granted ? 'success' : 'neutral'}>
              {other.granted ? t('transfers.consentState.granted') : t('transfers.consentState.missing')}
            </Badge>
          </p>
          <div className="m-actions">
            {mine.granted ? (
              <Button
                variant="secondary"
                loading={consent.isPending}
                onClick={() => consent.mutate({ id: transfer.id, granted: false })}
              >
                {t('transfers.revoke')}
              </Button>
            ) : (
              <Button
                loading={consent.isPending}
                onClick={() => consent.mutate({ id: transfer.id, granted: true, consentVersion: transfer.consentVersion })}
              >
                {t('transfers.grant')}
              </Button>
            )}
          </div>
          <ErrorAlert error={consent.error} />
        </section>
      ) : null}

      {cancellable ? (
        <div className="m-appt-section">
          {confirming ? (
            <form
              className="m-form"
              onSubmit={(event) => {
                event.preventDefault();
                cancel.mutate({ id: transfer.id, reason: reason.trim() }, { onSuccess: () => setConfirming(false) });
              }}
            >
              <TextField
                label={t('transfers.cancelReason')}
                maxLength={500}
                value={reason}
                onChange={(event) => setReason(event.target.value)}
              />
              <div className="m-actions">
                <Button type="submit" variant="danger" loading={cancel.isPending}>
                  {t('transfers.cancelConfirm')}
                </Button>
                <Button type="button" variant="secondary" onClick={() => setConfirming(false)}>
                  {t('transfers.keep')}
                </Button>
              </div>
            </form>
          ) : (
            <Button variant="secondary" onClick={() => setConfirming(true)}>
              {t('transfers.cancel')}
            </Button>
          )}
          <ErrorAlert error={cancel.error} />
        </div>
      ) : null}
    </article>
  );
}
