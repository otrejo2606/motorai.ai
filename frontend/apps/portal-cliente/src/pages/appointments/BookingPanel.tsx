import { useEffect, useId, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  ApiError,
  useAvailableSlots,
  useRequestAppointment,
  useGeoPlaces,
  useSafePoints,
  type ListingDetail,
  type SafePoint,
} from '@motoria/api';
import { Alert, Button, ErrorAlert, Loading, sortByDistance, useBuyerLocation, useFormat, useSignIn } from '@motoria/ui';
import { appConfig } from '../../config';
import { cantonPointByName } from '../../components/location/places';
import { groupSlotsByDay } from './appointmentUtils';
import './appointments.css';

/**
 * «Agendar cita para ver el vehiculo» en el detalle del anuncio (add-citas-y-compraventa, design D3, D5, D6 y D11): el
 * comprador autenticado elige un punto seguro activo y una hora libre (hora de Costa Rica). Si la hora se ocupa entre tanto, el
 * backend responde APPOINTMENT_SLOT_TAKEN con otras horas libres y se ofrecen aqui. Hasta que Motoria confirme no se
 * comparten telefonos ni correos.
 */
const BOOKING_HASH = '#agendar';

/**
 * Salida cuando no se puede agendar (sin horas o sin puntos seguros): la pregunta pública al vendedor, que ya existe
 * en la ficha (#preguntas) y no expone teléfonos ni correos.
 */
function AskSellerInstead({ title }: { title: string }) {
  const { t } = useTranslation();
  return (
    <Alert tone="info" title={title}>
      <p>{t('appointments.booking.askInsteadBody')}</p>
      <p>
        <a className="m-btn m-btn--secondary" href="#preguntas">
          {t('appointments.booking.askInsteadLink')}
        </a>
      </p>
    </Alert>
  );
}

export function BookingPanel({ listing }: { listing: ListingDetail }) {
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const [open, setOpen] = useState(false);
  const headingRef = useRef<HTMLHeadingElement>(null);
  const panelId = useId();
  const ownListing = Boolean(listing.sellerId) && auth.user?.profile.sub === listing.sellerId;

  const location = useLocation();
  const sectionRef = useRef<HTMLElement>(null);

  // El foco va al título sin desplazar la página (el desplazamiento lo hace el ancla o reveal()).
  useEffect(() => {
    if (open) headingRef.current?.focus({ preventScroll: true });
  }, [open]);

  // «Contactar al vendedor» (#agendar) abre el panel, lo deja a la vista bajo la cabecera fija y le da el foco.
  // Se atiende el hash de la URL (al llegar desde la búsqueda) y cada clic en un enlace #agendar de la página,
  // porque repetir el clic con el mismo hash no cambia la URL.
  useEffect(() => {
    if (ownListing) return undefined;
    const reveal = () => {
      setOpen(true);
      window.requestAnimationFrame(() => {
        sectionRef.current?.scrollIntoView({ block: 'start' });
        headingRef.current?.focus({ preventScroll: true });
      });
    };
    if (location.hash === BOOKING_HASH) reveal();
    const onClick = (event: MouseEvent) => {
      const target = event.target instanceof Element ? event.target.closest('a[href]') : null;
      if (target && (target.getAttribute('href') ?? '').endsWith(BOOKING_HASH)) reveal();
    };
    document.addEventListener('click', onClick);
    return () => document.removeEventListener('click', onClick);
  }, [location.hash, location.key, ownListing]);

  if (ownListing) {
    return <p className="m-field__hint m-appt-booking__own">{t('appointments.booking.ownListing')}</p>;
  }

  return (
    <section ref={sectionRef} className="m-card m-appt-booking" aria-label={t('appointments.booking.title')}>
      {!open ? (
        <Button className="m-appt-booking__open" aria-expanded={false} aria-controls={panelId} onClick={() => setOpen(true)}>
          {t('appointments.booking.open')}
        </Button>
      ) : (
        <div id={panelId}>
          <h2 ref={headingRef} tabIndex={-1} className="m-card__title">
            {t('appointments.booking.title')}
          </h2>
          <p>{t('appointments.booking.intro')}</p>
          {auth.isAuthenticated ? (
            <BookingForm listing={listing} />
          ) : (
            <Alert tone="info" title={t('appointments.booking.signIn')}>
              <Button onClick={signIn}>{t('appointments.booking.signInButton')}</Button>
            </Alert>
          )}
          <div className="m-actions">
            <Button variant="secondary" aria-expanded aria-controls={panelId} onClick={() => setOpen(false)}>
              {t('appointments.booking.close')}
            </Button>
          </div>
        </div>
      )}
    </section>
  );
}

function BookingForm({ listing }: { listing: ListingDetail }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const points = useSafePoints();
  const buyer = useBuyerLocation();
  const places = useGeoPlaces(buyer.location !== null);
  const [pointId, setPointId] = useState<string | null>(null);
  const [startsAt, setStartsAt] = useState<string | null>(null);
  const slots = useAvailableSlots(listing.id, pointId);
  const request = useRequestAppointment();
  const pointLegendId = useId();
  const slotLegendId = useId();

  const taken = request.error instanceof ApiError && request.error.code === 'APPOINTMENT_SLOT_TAKEN';
  const alternatives = taken && request.error instanceof ApiError ? request.error.details : [];

  if (request.isSuccess) {
    return (
      <Alert tone="success" title={t('appointments.booking.success')}>
        <p>
          <Link className="m-appt-link" to="/my-appointments">
            {t('appointments.booking.goToMine')}
          </Link>
        </p>
      </Alert>
    );
  }

  const submit = (chosen: string) => {
    if (!pointId) return;
    request.mutate({ listingId: listing.id, safePointId: pointId, startsAt: chosen });
  };

  // add-ubicacion-cercania: con ubicacion del comprador, los puntos seguros mas cercanos primero (por su canton).
  const activePoints: SafePoint[] = sortByDistance(points.data ?? [], buyer.location, (point) =>
    cantonPointByName(places.data, point.province, point.canton),
  );
  const groups = groupSlotsByDay(slots.data?.slots ?? []);
  const slotCount = slots.data?.slots.length ?? 0;

  return (
    <form
      className="m-form"
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        if (startsAt) submit(startsAt);
      }}
    >
      {points.isLoading ? <Loading /> : null}
      <ErrorAlert error={points.error} />
      {points.data && activePoints.length === 0 ? <AskSellerInstead title={t('appointments.booking.noPoints')} /> : null}
      {activePoints.length > 0 ? (
        <fieldset className="m-fieldset" aria-labelledby={pointLegendId}>
          <legend id={pointLegendId}>{t('appointments.booking.pointLegend')}</legend>
          <div className="m-appt-options">
            {activePoints.map((point) => (
              <label key={point.id} className={point.id === pointId ? 'm-appt-option m-appt-option--on' : 'm-appt-option'}>
                <input
                  type="radio"
                  name="safePoint"
                  value={point.id}
                  checked={point.id === pointId}
                  onChange={() => {
                    setPointId(point.id);
                    setStartsAt(null);
                    request.reset();
                  }}
                />
                <span>
                  <strong>{point.name}</strong>
                  <br />
                  {point.address}, {point.canton}, {t('province.' + point.province)}
                  {point.openingHours.length > 0 ? (
                    <span className="m-appt-option__hours">
                      {t('appointments.booking.pointHours', {
                        hours: point.openingHours
                          .map((item) =>
                            t('appointments.window', {
                              day: t('appointments.weekday.' + item.day),
                              from: format.hhmm(item.startsAt),
                              to: format.hhmm(item.endsAt),
                            }),
                          )
                          .join('; '),
                      })}
                    </span>
                  ) : null}
                </span>
              </label>
            ))}
          </div>
        </fieldset>
      ) : null}

      {pointId ? (
        <fieldset className="m-fieldset" aria-labelledby={slotLegendId} aria-busy={slots.isFetching}>
          <legend id={slotLegendId}>{t('appointments.booking.slotLegend')}</legend>
          {slots.isLoading ? <p aria-live="polite">{t('appointments.booking.loadingSlots')}</p> : null}
          <ErrorAlert error={slots.error} />
          {slots.data && slotCount > 0 ? (
            <p className="m-field__hint" aria-live="polite">
              {t('appointments.booking.slotsCount', { count: slotCount })}
            </p>
          ) : null}
          {slots.data && slotCount === 0 ? (
            <div aria-live="polite">
              <AskSellerInstead
                title={t(activePoints.length > 1 ? 'appointments.booking.noSlots' : 'appointments.booking.noSlotsSinglePoint')}
              />
            </div>
          ) : null}
          {groups.map((group) => (
            <div key={group.day} className="m-appt-day" role="group" aria-label={format.crDay(group.slots[0].startsAt)}>
              <p className="m-appt-day__title">{format.crDay(group.slots[0].startsAt)}</p>
              <div className="m-appt-slots">
                {group.slots.map((slot) => (
                  <label
                    key={slot.startsAt}
                    className={slot.startsAt === startsAt ? 'm-appt-slot m-appt-slot--on' : 'm-appt-slot'}
                  >
                    <input
                      type="radio"
                      name="slot"
                      value={slot.startsAt}
                      checked={slot.startsAt === startsAt}
                      onChange={() => setStartsAt(slot.startsAt)}
                    />
                    <span>{format.crTime(slot.startsAt)}</span>
                  </label>
                ))}
              </div>
            </div>
          ))}
        </fieldset>
      ) : null}

      {taken ? (
        <Alert tone="warning" title={t('appointments.booking.takenTitle')}>
          {alternatives.length > 0 ? (
            <>
              <p>{t('appointments.booking.takenBody')}</p>
              <div className="m-appt-slots">
                {alternatives.map((item) => (
                  <Button key={item} type="button" variant="secondary" onClick={() => submit(item)}>
                    {format.crDateTime(item)}
                  </Button>
                ))}
              </div>
            </>
          ) : null}
        </Alert>
      ) : (
        <ErrorAlert error={request.error} />
      )}

      <div className="m-actions">
        <Button type="submit" loading={request.isPending} disabled={!pointId || !startsAt || request.isPending}>
          {t('appointments.booking.submit')}
        </Button>
      </div>
    </form>
  );
}
