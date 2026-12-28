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
import {
  Alert,
  Button,
  ErrorAlert,
  Loading,
  costaRicaDateKey,
  sortByDistance,
  useBuyerLocation,
  useFormat,
  useSignIn,
} from '@motoria/ui';
import { appConfig } from '../../config';
import { cantonPointByName } from '../../components/location/places';
import { groupSlotsByDay, groupSlotsByPeriod } from './appointmentUtils';
import './appointments.css';

/**
 * «Agendar cita para ver el vehiculo» en el detalle del anuncio (add-citas-y-compraventa, design D3, D5, D6 y D11): el
 * comprador elige un punto seguro activo y una hora libre (hora de Costa Rica). Si la hora se ocupa entre tanto, el
 * backend responde APPOINTMENT_SLOT_TAKEN con otras horas libres y se ofrecen aqui. Hasta que Motoria confirme no se
 * comparten telefonos ni correos.
 *
 * add-disponibilidad-publica-precio-tarjeta: el bloque se ve de una vez, sin boton de abrir, tambien sin sesion. El
 * primer punto seguro (el mas cercano si se conoce la ubicacion) queda elegido para que las horas libres salgan sin
 * clics. Sin sesion, el boton de enviar inicia sesion y guarda antes el punto y la hora en sessionStorage; al volver
 * con sesion se restauran y se borran.
 *
 * El dia se elige en una tira de dias (solo los que tienen horas libres) y debajo salen solo las horas de ese dia,
 * agrupadas en mañana, tarde y noche, en vez de repetir todos los dias con todas sus horas.
 */
const BOOKING_HASH = '#agendar';

/** Clave de sessionStorage con la eleccion pendiente de un anuncio mientras la persona inicia sesion. */
function pendingBookingKey(listingId: string): string {
  return 'motoria.booking.' + listingId;
}

interface PendingBooking {
  pointId: string;
  startsAt: string;
}

function savePendingBooking(listingId: string, pending: PendingBooking): void {
  try {
    window.sessionStorage.setItem(pendingBookingKey(listingId), JSON.stringify(pending));
  } catch {
    // Sin sessionStorage (modo privado estricto) solo se pierde la eleccion: la persona la repite al volver.
  }
}

/** Lee y borra la eleccion pendiente del anuncio; null si no hay o no es valida. */
function takePendingBooking(listingId: string): PendingBooking | null {
  try {
    const key = pendingBookingKey(listingId);
    const raw = window.sessionStorage.getItem(key);
    if (raw === null) return null;
    window.sessionStorage.removeItem(key);
    const value: unknown = JSON.parse(raw);
    if (typeof value !== 'object' || value === null) return null;
    const { pointId, startsAt } = value as Record<string, unknown>;
    return typeof pointId === 'string' && typeof startsAt === 'string' ? { pointId, startsAt } : null;
  } catch {
    return null;
  }
}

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
  const headingRef = useRef<HTMLHeadingElement>(null);
  const headingId = useId();
  const ownListing = Boolean(listing.sellerId) && auth.user?.profile.sub === listing.sellerId;

  const location = useLocation();
  const sectionRef = useRef<HTMLElement>(null);

  // «Contactar al vendedor» (#agendar) deja el bloque a la vista bajo la cabecera fija y le da el foco al título.
  // Se atiende el hash de la URL (al llegar desde la búsqueda o al volver de iniciar sesión) y cada clic en un enlace
  // #agendar de la página, porque repetir el clic con el mismo hash no cambia la URL.
  useEffect(() => {
    if (ownListing) return undefined;
    const reveal = () => {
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
    <section ref={sectionRef} className="m-card m-appt-booking" aria-labelledby={headingId}>
      <h2 id={headingId} ref={headingRef} tabIndex={-1} className="m-card__title">
        {t('appointments.booking.title')}
      </h2>
      <p>{t('appointments.booking.intro')}</p>
      <BookingForm listing={listing} signedIn={auth.isAuthenticated} />
    </section>
  );
}

function BookingForm({ listing, signedIn }: { listing: ListingDetail; signedIn: boolean }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const signIn = useSignIn();
  const points = useSafePoints();
  const buyer = useBuyerLocation();
  const places = useGeoPlaces(buyer.location !== null);
  // Punto y hora que la persona eligio a mano (o que se restauraron al volver de iniciar sesion). Sin eleccion vale
  // el primer punto de la lista ordenada; la hora solo vale para el punto en que se eligio.
  const [chosenPointId, setChosenPointId] = useState<string | null>(null);
  const [chosenSlot, setChosenSlot] = useState<PendingBooking | null>(null);
  // Dia (AAAA-MM-DD de Costa Rica) elegido en la tira de dias; sin eleccion vale el de la hora elegida o el primero.
  const [chosenDay, setChosenDay] = useState<string | null>(null);
  const request = useRequestAppointment();
  const pointLegendId = useId();
  const slotLegendId = useId();
  const dayLabelId = useId();

  // Al volver con sesion se restaura la eleccion guardada antes de iniciar sesion y se borra de sessionStorage.
  useEffect(() => {
    if (!signedIn) return;
    const pending = takePendingBooking(listing.id);
    if (pending) {
      setChosenPointId(pending.pointId);
      setChosenSlot(pending);
    }
  }, [signedIn, listing.id]);

  // add-ubicacion-cercania: con ubicacion del comprador, los puntos seguros mas cercanos primero (por su canton).
  const activePoints: SafePoint[] = sortByDistance(points.data ?? [], buyer.location, (point) =>
    cantonPointByName(places.data, point.province, point.canton),
  );
  const pointId =
    chosenPointId !== null && activePoints.some((point) => point.id === chosenPointId)
      ? chosenPointId
      : (activePoints[0]?.id ?? null);
  const slots = useAvailableSlots(listing.id, pointId);
  const freeSlots = slots.data?.slots ?? [];
  const startsAt =
    chosenSlot !== null && chosenSlot.pointId === pointId && freeSlots.some((slot) => slot.startsAt === chosenSlot.startsAt)
      ? chosenSlot.startsAt
      : null;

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
    if (!signedIn) {
      // Sin sesion: se guarda la eleccion y se vuelve a este bloque (#agendar) al terminar de iniciar sesion.
      savePendingBooking(listing.id, { pointId, startsAt: chosen });
      signIn(window.location.pathname + window.location.search + BOOKING_HASH);
      return;
    }
    request.mutate({ listingId: listing.id, safePointId: pointId, startsAt: chosen });
  };

  const groups = groupSlotsByDay(freeSlots);
  const slotCount = freeSlots.length;
  const startsAtDay = startsAt ? costaRicaDateKey(startsAt) : null;
  const activeDay =
    groups.find((group) => group.day === chosenDay)?.day ??
    groups.find((group) => group.day === startsAtDay)?.day ??
    groups[0]?.day ??
    null;
  const daySlots = groups.find((group) => group.day === activeDay)?.slots ?? [];
  const periods = groupSlotsByPeriod(daySlots);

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
                    setChosenPointId(point.id);
                    setChosenSlot(null);
                    setChosenDay(null);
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
          {slots.data && slotCount === 0 ? (
            <div aria-live="polite">
              <AskSellerInstead
                title={t(activePoints.length > 1 ? 'appointments.booking.noSlots' : 'appointments.booking.noSlotsSinglePoint')}
              />
            </div>
          ) : null}
          {groups.length > 0 ? (
            <>
              <p id={dayLabelId} className="m-appt-period__title">
                {t('appointments.booking.dayLegend')}
              </p>
              <div className="m-appt-days" role="radiogroup" aria-labelledby={dayLabelId}>
                {groups.map((group) => {
                  const parts = format.crDayParts(group.slots[0].startsAt);
                  const on = group.day === activeDay;
                  return (
                    <label key={group.day} className={on ? 'm-appt-daychip m-appt-daychip--on' : 'm-appt-daychip'}>
                      <input
                        type="radio"
                        name="day"
                        value={group.day}
                        checked={on}
                        aria-label={format.crDay(group.slots[0].startsAt)}
                        onChange={() => {
                          setChosenDay(group.day);
                          setChosenSlot(null);
                          request.reset();
                        }}
                      />
                      <span className="m-appt-daychip__weekday" aria-hidden="true">
                        {parts.weekday}
                      </span>
                      <span className="m-appt-daychip__day" aria-hidden="true">
                        {parts.day}
                      </span>
                      <span className="m-appt-daychip__month" aria-hidden="true">
                        {parts.month}
                      </span>
                    </label>
                  );
                })}
              </div>
              <p className="m-field__hint" aria-live="polite">
                {t('appointments.booking.slotsCount', { count: daySlots.length })}
              </p>
            </>
          ) : null}
          {periods.map((group) => (
            <div
              key={group.period}
              className="m-appt-period"
              role="group"
              aria-label={t('appointments.booking.period.' + group.period)}
            >
              <p className="m-appt-period__title">{t('appointments.booking.period.' + group.period)}</p>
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
                      onChange={() => {
                        if (pointId) setChosenSlot({ pointId, startsAt: slot.startsAt });
                      }}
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

      {!signedIn ? <p className="m-field__hint">{t('appointments.booking.signInHint')}</p> : null}
      <div className="m-actions">
        <Button type="submit" loading={request.isPending} disabled={!pointId || !startsAt || request.isPending}>
          {t(signedIn ? 'appointments.booking.submit' : 'appointments.booking.signInToConfirm')}
        </Button>
      </div>
    </form>
  );
}
