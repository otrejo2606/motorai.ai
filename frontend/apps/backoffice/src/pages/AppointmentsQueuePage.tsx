import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  APPOINTMENT_STATUSES,
  useAppointmentAlternatives,
  useAppointmentDecision,
  useBackofficeAppointments,
  useBackofficeCancelAppointment,
  useProposeReschedule,
  type Appointment,
  type AppointmentStatus,
  type Contact,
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
const STATUS_VALUES = [ALL, ...APPOINTMENT_STATUSES] as const;

export const APPOINTMENT_STATUS_TONES: Record<AppointmentStatus, Tone | 'neutral'> = {
  REQUESTED: 'warning',
  CONFIRMED: 'success',
  RESCHEDULE_PROPOSED: 'info',
  CANCELLED_BY_BUYER: 'neutral',
  CANCELLED_BY_SELLER: 'neutral',
  CANCELLED_BY_MOTORIA: 'neutral',
  COMPLETED: 'success',
  NO_SHOW: 'error',
};

type Panel = 'none' | 'propose' | 'cancel';

/**
 * Bandeja de citas del backoffice (add-citas-y-compraventa, design D3 y D4): BACKOFFICE y ADMIN confirman, proponen otra
 * hora libre, cancelan con motivo y registran si la visita se realizo o si alguien no asistio. Horas en Costa Rica.
 */
export function AppointmentsQueuePage() {
  const { t } = useTranslation();
  const [searchParams, setSearchParams] = useSearchParams();
  const status = statusFrom(searchParams, STATUS_VALUES, ALL);
  const page = pageFrom(searchParams);
  const appointments = useBackofficeAppointments(status as AppointmentStatus | '', page);
  const statusOptions = [
    { value: ALL, label: t('appointments.backoffice.allActive') },
    ...useEnumOptions(APPOINTMENT_STATUSES, 'appointments.status'),
  ];
  const items = appointments.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('appointments.backoffice.intro')}>{t('appointments.backoffice.title')}</PageTitle>
      <div className="m-form-grid">
        <SelectField
          label={t('appointments.backoffice.statusFilter')}
          options={statusOptions}
          value={status}
          onChange={(event) => setSearchParams({ status: event.target.value })}
        />
      </div>
      {appointments.isLoading ? <Loading /> : null}
      <ErrorAlert error={appointments.error} />
      {appointments.data && items.length === 0 ? <EmptyState>{t('appointments.backoffice.empty')}</EmptyState> : null}
      <ul className="m-bo-list">
        {items.map((appointment) => (
          <li key={appointment.id}>
            <QueueItem appointment={appointment} />
          </li>
        ))}
      </ul>
      {appointments.data && appointments.data.total > appointments.data.size ? (
        <Pagination
          page={page}
          size={appointments.data.size}
          total={appointments.data.total}
          onChange={(next) => setSearchParams({ status, page: String(next) })}
        />
      ) : null}
    </>
  );
}

function ContactLine({ label, contact }: { label: string; contact: Contact | null }) {
  const { t } = useTranslation();
  return (
    <>
      <dt>{label}</dt>
      <dd>
        {contact
          ? [contact.fullName, contact.phone, contact.email].filter(Boolean).join(' · ') || t('appointments.contactMissing')
          : t('appointments.contactMissing')}
      </dd>
    </>
  );
}

function QueueItem({ appointment }: { appointment: Appointment }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const decision = useAppointmentDecision();
  const propose = useProposeReschedule();
  const cancel = useBackofficeCancelAppointment();
  const [panel, setPanel] = useState<Panel>('none');
  const [reason, setReason] = useState('');
  const [chosen, setChosen] = useState<string | null>(null);
  const alternatives = useAppointmentAlternatives(appointment.id, panel === 'propose');
  const titleId = 'bo-appt-' + appointment.id;
  const status = appointment.status;
  const started = new Date(appointment.startsAt).getTime() <= Date.now();
  const active = status === 'REQUESTED' || status === 'CONFIRMED' || status === 'RESCHEDULE_PROPOSED';
  const busy = decision.isPending || propose.isPending || cancel.isPending;

  return (
    <article className="m-card m-bo-card" aria-labelledby={titleId}>
      <header className="m-bo-card__header">
        <h2 id={titleId} className="m-bo-card__title">
          {appointment.listingTitle || t('appointments.untitled')}
        </h2>
        <Badge tone={APPOINTMENT_STATUS_TONES[status]}>{t('appointments.status.' + status)}</Badge>
      </header>
      <dl className="m-bo-dl">
        <dt>{t('appointments.when')}</dt>
        <dd>{format.crDateTime(appointment.startsAt)}</dd>
        {appointment.proposedStartsAt ? (
          <>
            <dt>{t('appointments.proposedTitle')}</dt>
            <dd>{format.crDateTime(appointment.proposedStartsAt)}</dd>
          </>
        ) : null}
        <dt>{t('appointments.where')}</dt>
        <dd>{appointment.safePoint ? appointment.safePoint.name + ', ' + appointment.safePoint.canton : '—'}</dd>
        <ContactLine label={t('appointments.backoffice.buyer')} contact={appointment.buyerContact} />
        <ContactLine label={t('appointments.backoffice.seller')} contact={appointment.sellerContact} />
      </dl>
      {appointment.cancellationReason ? (
        <p>{t('appointments.cancelledReason', { reason: appointment.cancellationReason })}</p>
      ) : null}

      {active ? (
        <div className="m-actions">
          {status === 'REQUESTED' ? (
            <Button loading={decision.isPending} disabled={busy} onClick={() => decision.mutate({ id: appointment.id, decision: 'confirm' })}>
              {t('appointments.backoffice.confirm')}
            </Button>
          ) : null}
          {status === 'CONFIRMED' && started ? (
            <>
              <Button disabled={busy} onClick={() => decision.mutate({ id: appointment.id, decision: 'complete' })}>
                {t('appointments.backoffice.complete')}
              </Button>
              <Button variant="secondary" disabled={busy} onClick={() => decision.mutate({ id: appointment.id, decision: 'no-show' })}>
                {t('appointments.backoffice.noShow')}
              </Button>
            </>
          ) : null}
          <Button
            variant="secondary"
            disabled={busy}
            aria-expanded={panel === 'propose'}
            onClick={() => setPanel(panel === 'propose' ? 'none' : 'propose')}
          >
            {t('appointments.backoffice.propose')}
          </Button>
          <Button
            variant="danger"
            disabled={busy}
            aria-expanded={panel === 'cancel'}
            onClick={() => setPanel(panel === 'cancel' ? 'none' : 'cancel')}
          >
            {t('appointments.backoffice.cancel')}
          </Button>
        </div>
      ) : null}
      <ErrorAlert error={decision.error} />

      {panel === 'propose' ? (
        <form
          className="m-form"
          onSubmit={(event) => {
            event.preventDefault();
            if (!chosen) return;
            propose.mutate({ id: appointment.id, startsAt: chosen }, { onSuccess: () => setPanel('none') });
          }}
        >
          <fieldset className="m-fieldset">
            <legend>{t('appointments.backoffice.proposeLegend')}</legend>
            {alternatives.isLoading ? <p aria-live="polite">{t('appointments.backoffice.loadingAlternatives')}</p> : null}
            <ErrorAlert error={alternatives.error} />
            {alternatives.data && alternatives.data.slots.length === 0 ? (
              <p>{t('appointments.backoffice.noAlternatives')}</p>
            ) : null}
            <div className="m-bo-slots">
              {(alternatives.data?.slots ?? []).slice(0, 48).map((slot) => (
                <label key={slot.startsAt} className={slot.startsAt === chosen ? 'm-bo-slot m-bo-slot--on' : 'm-bo-slot'}>
                  <input
                    type="radio"
                    name={'propose-' + appointment.id}
                    checked={slot.startsAt === chosen}
                    onChange={() => setChosen(slot.startsAt)}
                  />
                  <span>{format.crDateTime(slot.startsAt)}</span>
                </label>
              ))}
            </div>
          </fieldset>
          <ErrorAlert error={propose.error} />
          <div className="m-actions">
            <Button type="submit" loading={propose.isPending} disabled={!chosen}>
              {t('appointments.backoffice.proposeSubmit')}
            </Button>
            <Button type="button" variant="secondary" onClick={() => setPanel('none')}>
              {t('appointments.backoffice.close')}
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
            cancel.mutate({ id: appointment.id, reason: reason.trim() }, { onSuccess: () => setPanel('none') });
          }}
        >
          <TextField
            label={t('appointments.backoffice.reasonLabel')}
            hint={t('appointments.backoffice.reasonHint')}
            required
            maxLength={500}
            value={reason}
            onChange={(event) => setReason(event.target.value)}
          />
          <ErrorAlert error={cancel.error} />
          <div className="m-actions">
            <Button type="submit" variant="danger" loading={cancel.isPending} disabled={reason.trim() === ''}>
              {t('appointments.backoffice.cancelSubmit')}
            </Button>
            <Button type="button" variant="secondary" onClick={() => setPanel('none')}>
              {t('appointments.backoffice.close')}
            </Button>
          </div>
        </form>
      ) : null}
      {decision.isSuccess || propose.isSuccess || cancel.isSuccess ? (
        <Alert tone="success" title={t('appointments.backoffice.done')} />
      ) : null}
    </article>
  );
}
