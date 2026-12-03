import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  useAcceptReschedule,
  useCancelAppointment,
  useMyAppointments,
  useRequestTransfer,
  useTransferConsentVersion,
  type Appointment,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  CheckboxField,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  TextField,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../../config';
import { ContactDetails } from './ContactDetails';
import { appointmentTone, isActiveAppointment } from './appointmentUtils';
import './appointments.css';

type Side = 'BUYER' | 'SELLER';
const SIDES: readonly Side[] = ['BUYER', 'SELLER'];

/**
 * «Mis citas» (add-citas-y-compraventa): como comprador o como vendedor. Cada parte puede cancelar una cita vigente; el
 * comprador acepta la hora que propone Motoria. El contacto de la otra parte solo aparece con la cita confirmada.
 */
export function MyAppointmentsPage() {
  const { t } = useTranslation();
  const [side, setSide] = useState<Side>('BUYER');
  const [page, setPage] = useState(0);
  const appointments = useMyAppointments(side, page);
  const items = appointments.data?.items ?? [];

  return (
    <>
      <PageTitle>{t('appointments.title')}</PageTitle>
      <p>{t('appointments.intro')}</p>
      <div className="m-appt-tabs" role="group" aria-label={t('appointments.tabsLabel')}>
        {SIDES.map((item) => (
          <button
            key={item}
            type="button"
            className={item === side ? 'm-appt-tab m-appt-tab--on' : 'm-appt-tab'}
            aria-pressed={item === side}
            onClick={() => {
              setSide(item);
              setPage(0);
            }}
          >
            {item === 'BUYER' ? t('appointments.asBuyer') : t('appointments.asSeller')}
          </button>
        ))}
      </div>
      {appointments.isLoading ? <Loading /> : null}
      <ErrorAlert error={appointments.error} />
      {appointments.data && items.length === 0 ? <EmptyState>{t('appointments.empty')}</EmptyState> : null}
      <ul className="m-appt-list">
        {items.map((appointment) => (
          <li key={appointment.id}>
            <AppointmentCard appointment={appointment} />
          </li>
        ))}
      </ul>
      {appointments.data && appointments.data.total > appointments.data.size ? (
        <Pagination page={page} size={appointments.data.size} total={appointments.data.total} onChange={setPage} />
      ) : null}
    </>
  );
}

function AppointmentCard({ appointment }: { appointment: Appointment }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const cancel = useCancelAppointment();
  const accept = useAcceptReschedule();
  const [confirming, setConfirming] = useState(false);
  const [reason, setReason] = useState('');
  const isBuyer = appointment.viewerRole === 'BUYER';
  const active = isActiveAppointment(appointment.status);
  const contact = isBuyer ? appointment.sellerContact : appointment.buyerContact;
  const titleId = 'appt-' + appointment.id;

  return (
    <article className="m-card m-appt-card" aria-labelledby={titleId}>
      <header className="m-appt-card__header">
        <h3 id={titleId} className="m-appt-card__title">
          {appointment.listingTitle || t('appointments.untitled')}
        </h3>
        <Badge tone={appointmentTone(appointment.status)}>{t('appointments.status.' + appointment.status)}</Badge>
      </header>
      <dl className="m-appt-dl">
        <dt>{t('appointments.when')}</dt>
        <dd>{format.crDateTime(appointment.startsAt)}</dd>
        <dt>{t('appointments.where')}</dt>
        <dd>
          {appointment.safePoint ? (
            <>
              <strong>{appointment.safePoint.name}</strong>
              <br />
              {appointment.safePoint.address}, {appointment.safePoint.canton}, {t('province.' + appointment.safePoint.province)}
            </>
          ) : (
            '—'
          )}
        </dd>
      </dl>
      <p>
        <Link className="m-appt-link" to={'/listings/' + appointment.listingId}>
          {t('appointments.viewListing')}
        </Link>
      </p>

      {appointment.status === 'RESCHEDULE_PROPOSED' && appointment.proposedStartsAt ? (
        <Alert tone="warning" title={t('appointments.proposedTitle')}>
          <p>{t('appointments.proposedBody', { when: format.crDateTime(appointment.proposedStartsAt) })}</p>
          {isBuyer ? (
            <Button loading={accept.isPending} onClick={() => accept.mutate(appointment.id)}>
              {t('appointments.acceptProposal')}
            </Button>
          ) : null}
        </Alert>
      ) : null}
      <ErrorAlert error={accept.error} />

      {appointment.cancellationReason ? (
        <p>{t('appointments.cancelledReason', { reason: appointment.cancellationReason })}</p>
      ) : null}

      <section className="m-appt-section" aria-label={t('appointments.contactTitle')}>
        {contact ? (
          <ContactDetails
            title={isBuyer ? t('appointments.sellerContact') : t('appointments.buyerContact')}
            contact={contact}
          />
        ) : active ? (
          <p className="m-field__hint">{t('appointments.contactHidden')}</p>
        ) : null}
      </section>

      {active ? (
        <div className="m-appt-section">
          {confirming ? (
            <form
              className="m-form"
              onSubmit={(event) => {
                event.preventDefault();
                cancel.mutate(
                  { id: appointment.id, reason: reason.trim() },
                  { onSuccess: () => setConfirming(false) },
                );
              }}
            >
              <TextField
                label={t('appointments.cancelReason')}
                maxLength={500}
                value={reason}
                onChange={(event) => setReason(event.target.value)}
              />
              <div className="m-actions">
                <Button type="submit" variant="danger" loading={cancel.isPending}>
                  {t('appointments.cancelConfirm')}
                </Button>
                <Button type="button" variant="secondary" onClick={() => setConfirming(false)}>
                  {t('appointments.keep')}
                </Button>
              </div>
            </form>
          ) : (
            <Button variant="secondary" onClick={() => setConfirming(true)}>
              {t('appointments.cancel')}
            </Button>
          )}
          <ErrorAlert error={cancel.error} />
        </div>
      ) : null}

      {appointment.status === 'COMPLETED' ? <TransferRequestPanel appointment={appointment} /> : null}
    </article>
  );
}

/** Despues de una visita realizada, cualquiera de las partes puede pedir el traspaso con notario aliado. */
function TransferRequestPanel({ appointment }: { appointment: Appointment }) {
  const { t } = useTranslation();
  const request = useRequestTransfer();
  const [share, setShare] = useState(false);
  const consentVersion = useTransferConsentVersion();
  const shareId = 'share-' + appointment.id;

  if (request.isSuccess) {
    return (
      <Alert tone="success" title={t('appointments.transferRequested')}>
        <p>
          <Link className="m-appt-link" to="/my-transfers">
            {t('appointments.goToTransfers')}
          </Link>
        </p>
      </Alert>
    );
  }
  return (
    <section className="m-appt-section" aria-labelledby={shareId + '-title'}>
      <h4 id={shareId + '-title'}>{t('appointments.transferTitle')}</h4>
      <p>{t('appointments.transferIntro')}</p>
      <p className="m-field__hint">{t('transfers.intro')}</p>
      {/* El texto completo se lee antes de la casilla (Ley 8968: consentimiento informado). */}
      <h5 className="m-appt-contact__title">{t('transfers.consentTitle')}</h5>
      <p>{t('transfers.consentText')}</p>
      {consentVersion.data ? (
        <p className="m-field__hint">{t('transfers.consentVersion', { version: consentVersion.data.version })}</p>
      ) : null}
      <CheckboxField
        label={t('appointments.transferShare')}
        checked={share}
        onChange={(event) => setShare(event.target.checked)}
      />
      <ErrorAlert error={consentVersion.error} />
      <Button
        loading={request.isPending}
        disabled={share && !consentVersion.data}
        onClick={() =>
          request.mutate({
            appointmentId: appointment.id,
            shareContactWithNotary: share,
            // Se envia la version del texto que la persona vio; si cambio, el backend responde
            // TRANSFER_CONSENT_VERSION_OUTDATED.
            consentVersion: share ? consentVersion.data?.version ?? null : null,
          })
        }
      >
        {t('appointments.requestTransfer')}
      </Button>
      <ErrorAlert error={request.error} />
    </section>
  );
}
