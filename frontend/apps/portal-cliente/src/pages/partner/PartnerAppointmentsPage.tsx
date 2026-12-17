import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useCheckIn, useMarkNoShow, usePortalAppointments } from '@motoria/api';
import { Badge, Button, EmptyState, ErrorAlert, Loading, PageTitle, TextField, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';

function today(): string {
  const now = new Date();
  return now.getFullYear() + '-' + String(now.getMonth() + 1).padStart(2, '0') + '-' + String(now.getDate()).padStart(2, '0');
}

/** Referencia corta y visible de la cita (primeros 8 caracteres del id), para distinguir reservas. */
function appointmentReference(id: string): string {
  return id.replace(/-/g, '').slice(0, 8).toUpperCase();
}

/**
 * Citas del dia del aliado (rol PARTNER). La llegada, la ausencia y la captura pasan por /inspections (design D10).
 */
export function PartnerAppointmentsPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [date, setDate] = useState(today());
  const appointments = usePortalAppointments(date);
  const checkIn = useCheckIn();
  const noShow = useMarkNoShow();
  const items = appointments.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('partnerPortal.subtitle')}>{t('partnerPortal.title')}</PageTitle>
      <TextField label={t('partnerPortal.date')} type="date" value={date} onChange={(event) => setDate(event.target.value)} />
      {appointments.isLoading ? <Loading /> : null}
      <ErrorAlert error={appointments.error ?? checkIn.error ?? noShow.error} />
      {appointments.data && items.length === 0 ? <EmptyState>{t('partnerPortal.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('partnerPortal.title')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('fields.startsAt')}</th>
                <th scope="col">{t('partnerPortal.columnReference')}</th>
                <th scope="col">{t('partnerPortal.columnVehicle')}</th>
                <th scope="col">{t('backoffice.partners.name')}</th>
                <th scope="col">{t('fields.status')}</th>
                <th scope="col">{t('backoffice.columns.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((appointment) => {
                const vehicle = [appointment.brand, appointment.model, appointment.year].filter(Boolean).join(' ');
                return (
                  <tr key={appointment.id}>
                    <td>{format.crDateTime(appointment.startsAt)}</td>
                    <td>
                      <code title={appointment.id}>{appointmentReference(appointment.id)}</code>
                    </td>
                    <td>
                      {vehicle || (appointment.plate ? null : t('partnerPortal.vehicleUnknown'))}
                      {appointment.plate ? (
                        <>
                          {vehicle ? <br /> : null}
                          {t('partnerPortal.plate', { plate: appointment.plate })}
                        </>
                      ) : null}
                    </td>
                    <td>{appointment.partnerName}</td>
                    <td>
                      <Badge tone="neutral">{t('partnerAppointmentStatus.' + appointment.status)}</Badge>
                    </td>
                    <td>
                      <div className="m-actions">
                        {appointment.status === 'BOOKED' ? (
                          <>
                            <Button
                              loading={checkIn.isPending && checkIn.variables === appointment.inspectionId}
                              onClick={() => checkIn.mutate(appointment.inspectionId)}
                            >
                              {t('partnerPortal.checkIn')}
                            </Button>
                            <Button
                              variant="secondary"
                              loading={noShow.isPending && noShow.variables === appointment.inspectionId}
                              onClick={() => noShow.mutate(appointment.inspectionId)}
                            >
                              {t('partnerPortal.noShow')}
                            </Button>
                          </>
                        ) : null}
                        {appointment.status === 'CHECKED_IN' ? (
                          <Link
                            className="m-btn m-btn--primary"
                            to={'/partner/inspections/' + encodeURIComponent(appointment.inspectionId)}
                          >
                            {t('partnerPortal.capture')}
                          </Link>
                        ) : null}
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      ) : null}
    </>
  );
}
