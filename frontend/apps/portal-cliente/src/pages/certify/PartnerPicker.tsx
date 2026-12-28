import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  useBookPartnerAppointment,
  usePartnerAvailability,
  usePartners,
  type PartnerService,
  type Uuid,
} from '@motoria/api';
import {
  Badge,
  Button,
  Card,
  EmptyState,
  ErrorAlert,
  Loading,
  Pagination,
  TextField,
  sortByDistance,
  useBuyerLocation,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../../config';
import { DistanceLabel } from '../../components/location/DistanceLabel';
import '../../components/location/location.css';

/** Fecha de hoy en formato YYYY-MM-DD de la zona del navegador. */
function today(): string {
  const now = new Date();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  const day = String(now.getDate()).padStart(2, '0');
  return now.getFullYear() + '-' + month + '-' + day;
}

/**
 * Aliados activos y sus horarios libres; reservar un horario agenda la inspeccion (inspection.scheduled).
 * Los horarios vienen en UTC y se muestran en la hora de Costa Rica (motoria.partner.zone), como las citas de
 * add-citas-y-compraventa (useFormat().crTime).
 * La lista es paginada; cambiar la provincia o el servicio vuelve a la primera pagina y quita el aliado elegido y sus
 * horarios, para no reservar con un aliado que ya no cumple los filtros.
 */
export function PartnerPicker({
  inspectionId,
  province,
  service,
}: {
  inspectionId: Uuid;
  province: string;
  service: PartnerService | '';
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<{ id: Uuid; name: string } | null>(null);
  const [filters, setFilters] = useState({ province, service });
  if (filters.province !== province || filters.service !== service) {
    // Ajuste durante el render (patron de React para derivar estado de props): sin un render con datos viejos.
    setFilters({ province, service });
    setPage(0);
    setSelected(null);
  }
  const partners = usePartners(province, service, page);
  const buyer = useBuyerLocation();
  const partnerId = selected?.id;
  const [date, setDate] = useState(today());
  const availability = usePartnerAvailability(partnerId, date);
  const book = useBookPartnerAppointment();

  if (partners.isLoading) return <Loading />;
  // add-ubicacion-cercania: con ubicacion del comprador, los aliados de la pagina se ordenan por cercania.
  const items = sortByDistance(partners.data?.items ?? [], buyer.location, (partner) => partner);

  return (
    <>
      <ErrorAlert error={partners.error ?? book.error} />
      {partners.data && items.length === 0 ? <EmptyState>{t('certify.noPartners')}</EmptyState> : null}
      <div className="m-grid">
        {items.map((partner) => (
          <Card key={partner.id} title={partner.name}>
            <p>
              <Badge tone="neutral">{t('partnerKind.' + partner.kind)}</Badge> {t('province.' + partner.province)}{' '}
              <DistanceLabel place={partner} />
            </p>
            <p>{partner.address}</p>
            <ul>
              {partner.services.map((offered) => (
                <li key={offered}>{t('partnerService.' + offered)}</li>
              ))}
            </ul>
            <Button
              variant={partnerId === partner.id ? 'primary' : 'secondary'}
              aria-pressed={partnerId === partner.id}
              onClick={() => setSelected({ id: partner.id, name: partner.name })}
            >
              {partner.name}
            </Button>
          </Card>
        ))}
      </div>
      {partners.data && partners.data.total > partners.data.size ? (
        <Pagination page={page} size={partners.data.size} total={partners.data.total} onChange={setPage} />
      ) : null}
      {selected && partnerId ? (
        <section aria-live="polite">
          <h3>{t('certify.slotsFor', { name: selected.name })}</h3>
          <TextField label={t('certify.date')} type="date" value={date} min={today()} onChange={(event) => setDate(event.target.value)} />
          {availability.isLoading ? <Loading /> : null}
          <ErrorAlert error={availability.error} />
          {availability.data && availability.data.slots.length === 0 ? <EmptyState>{t('certify.noSlots')}</EmptyState> : null}
          <div className="m-actions">
            {(availability.data?.slots ?? []).map((slot) => (
              <Button
                key={slot.startsAt}
                variant="secondary"
                disabled={slot.remaining <= 0}
                loading={book.isPending && book.variables?.startsAt === slot.startsAt}
                onClick={() => book.mutate({ inspectionId, partnerId, startsAt: slot.startsAt })}
              >
                {t('certify.slot', { time: format.crTime(slot.startsAt), count: slot.remaining })}
              </Button>
            ))}
          </div>
        </section>
      ) : null}
    </>
  );
}
