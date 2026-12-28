import { useMemo, useState, type ReactNode } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  SIZE_SLUGS,
  VEHICLE_SIZES,
  durationParts,
  safeCheckoutUrl,
  sizeFromSlug,
  useMyGarage,
  useServiceAvailability,
  useServiceVehicle,
  type ServiceCard,
  type ServicePartner,
  type ServiceSlot,
  type ServiceVehicle,
  type VehicleRef,
  type VehicleSize,
} from '@motoria/api';
import { Alert, Button, COSTA_RICA_TIME_ZONE, useFormat } from '@motoria/ui';
import { withReturnTo } from '../payments/paymentReturn';
import './servicios.css';

export const MY_SERVICES = '/mis-servicios';

// Piezas comunes de «Servicios para su carro» (add-servicios-carro): el vehículo de los precios (Mi Garaje, anuncio o
// tamaño a mano, en la dirección), la fila de una oferta con su tabla de precios por tamaño, el selector de citas y la
// duración legible.

export function useServicesFormat() {
  return useFormat('CRC');
}

/** El vehículo de la dirección: ?carro= (Mi Garaje), ?anuncio= (anuncio publicado) y ?tamano= (manda sobre el resto). */
export function vehicleFromParams(params: URLSearchParams): VehicleRef | null {
  const size = sizeFromSlug(params.get('tamano'));
  const garageCarId = params.get('carro');
  const listingId = params.get('anuncio');
  if (!size && !garageCarId && !listingId) return null;
  return { garageCarId, listingId, size };
}

/** Parámetros del vehículo para enlazar a otra página de servicios sin perder el precio. */
export function vehicleSearch(vehicle: VehicleRef | null): string {
  const params = new URLSearchParams();
  if (vehicle?.garageCarId) params.set('carro', vehicle.garageCarId);
  if (vehicle?.listingId) params.set('anuncio', vehicle.listingId);
  if (vehicle?.size) params.set('tamano', SIZE_SLUGS[vehicle.size]);
  const text = params.toString();
  return text ? '?' + text : '';
}

/**
 * El vehículo con el que se calculan los precios. Con sesión y sin nada en la dirección se usa el primer carro de Mi
 * Garaje, como en el mockup; el comprador puede cambiarlo o elegir el tamaño a mano.
 */
export function useServiceVehicleRef(): [VehicleRef | null, (next: VehicleRef | null) => void] {
  const [params, setParams] = useSearchParams();
  const auth = useAuth();
  const garage = useMyGarage(auth.isAuthenticated);
  const fromUrl = vehicleFromParams(params);
  const firstCar = garage.data?.cars[0]?.id ?? null;
  const vehicle = fromUrl ?? (firstCar ? { garageCarId: firstCar } : null);
  const update = (next: VehicleRef | null) => {
    const copy = new URLSearchParams(params);
    copy.delete('carro');
    copy.delete('anuncio');
    copy.delete('tamano');
    if (next?.garageCarId) copy.set('carro', next.garageCarId);
    if (next?.listingId) copy.set('anuncio', next.listingId);
    if (next?.size) copy.set('tamano', SIZE_SLUGS[next.size]);
    setParams(copy, { replace: true });
  };
  return [vehicle, update];
}

export function useDurationLabel() {
  const { t } = useTranslation();
  return (minutes: number) => {
    const parts = durationParts(minutes);
    if (parts.days > 0) return t('carServices.duration.days', { count: parts.days });
    if (parts.hours > 0 && parts.minutes > 0) return t('carServices.duration.hoursMinutes', { hours: parts.hours, minutes: parts.minutes });
    if (parts.hours > 0) return t('carServices.duration.hours', { count: parts.hours });
    return t('carServices.duration.minutes', { count: parts.minutes });
  };
}

/** «4,9 ★ (128)» o «Sin calificaciones todavía», con la cantidad real de reservas calificadas. */
export function RatingLabel({ partner }: { partner: ServicePartner | null }) {
  const { t, i18n } = useTranslation();
  if (!partner || partner.rating === null || partner.ratingCount === 0) return <>{t('carServices.card.noRating')}</>;
  const rating = new Intl.NumberFormat(i18n.language === 'en' ? 'en-US' : 'es-CR', { maximumFractionDigits: 1, minimumFractionDigits: 1 }).format(partner.rating);
  return <>{t('carServices.card.rating', { rating, count: partner.ratingCount })}</>;
}

/** Hero oscuro con el vehículo de los precios y cómo cambiarlo (Mi Garaje o tamaño a mano). */
export function VehicleHero({
  vehicle,
  view,
  onChange,
}: {
  vehicle: VehicleRef | null;
  /** La vista del vehículo si la página ya la tiene (el listado la trae); si no, se pide aquí. */
  view?: ServiceVehicle | null;
  onChange: (next: VehicleRef | null) => void;
}) {
  const { t } = useTranslation();
  const auth = useAuth();
  const garage = useMyGarage(auth.isAuthenticated);
  const fetched = useServiceVehicle(view === undefined ? vehicle : null);
  view = view === undefined ? fetched.data : view;
  const cars = garage.data?.cars ?? [];
  const size = (view?.size ?? vehicle?.size ?? null) as VehicleSize | null;
  const source =
    view?.source === 'GARAGE'
      ? t('carServices.vehicle.fromGarage')
      : view?.source === 'LISTING'
        ? t('carServices.vehicle.fromListing')
        : size
          ? t('carServices.vehicle.manual')
          : t('carServices.vehicle.none');
  return (
    <section className="m-svc-car" aria-label={t('carServices.vehicle.change')}>
      {view?.photoUrl ? <img src={view.photoUrl} alt="" className="m-svc-car__img" /> : <div className="m-svc-car__img m-svc-car__img--empty" aria-hidden="true">🚙</div>}
      <div className="m-svc-car__info">
        <p className="m-svc-car__source">{source}</p>
        <h2 className="m-svc-car__title">{view?.title ?? (size ? t('carServices.size.' + size) : t('carServices.vehicle.none'))}</h2>
        <div className="m-svc-car__chips">
          {size ? <span className="m-svc-car__chip m-svc-car__chip--size">{t('carServices.vehicle.sizeChip', { size: t('carServices.size.' + size) })}</span> : null}
          {view?.drivetrain ? <span className="m-svc-car__chip">{view.drivetrain === 'FOUR_WD' || view.drivetrain === 'AWD' ? '4x4' : view.drivetrain}</span> : null}
        </div>
        <p className="m-svc-car__hint">{size ? t('carServices.vehicle.pricesFor') : t('carServices.vehicle.noneHint')}</p>
        <div className="m-svc-car__pickers">
          {cars.length > 0 ? (
            <label className="m-svc-car__picker">
              <span>{t('carServices.vehicle.pickCar')}</span>
              <select
                value={vehicle?.garageCarId ?? ''}
                onChange={(event) => onChange(event.target.value ? { garageCarId: event.target.value } : { size: size ?? 'SEDAN' })}
              >
                <option value="">{t('carServices.vehicle.noCar')}</option>
                {cars.map((car) => (
                  <option key={car.id} value={car.id}>
                    {[car.brand, car.model, car.modelYear].filter(Boolean).join(' ') || car.plate}
                  </option>
                ))}
              </select>
            </label>
          ) : null}
          <label className="m-svc-car__picker">
            <span>{t('carServices.vehicle.pickSize')}</span>
            <select
              value={size ?? ''}
              disabled={view?.sizeVerified === true}
              onChange={(event) => {
                const picked = event.target.value as VehicleSize | '';
                onChange(picked ? { garageCarId: vehicle?.garageCarId ?? null, listingId: vehicle?.listingId ?? null, size: picked } : null);
              }}
            >
              <option value="">—</option>
              {VEHICLE_SIZES.map((option) => (
                <option key={option} value={option}>
                  {t('carServices.size.' + option)}
                </option>
              ))}
            </select>
          </label>
          {view?.sizeVerified === true ? <p className="m-svc-car__hint">{t('carServices.vehicle.sizeVerified')}</p> : null}
        </div>
        {view?.source === 'GARAGE' || view?.source === 'LISTING' ? <p className="m-svc-car__hint m-svc-car__hint--small">{t('carServices.vehicle.sizeFromBody')}</p> : null}
      </div>
    </section>
  );
}

/** Tabla «Sedán ₡… / SUV grande ₡…» con el tamaño del vehículo resaltado. */
export function PriceTable({ service, size }: { service: ServiceCard; size: VehicleSize | null }) {
  const { t } = useTranslation();
  const format = useServicesFormat();
  if (service.prices.length === 0) return null;
  return (
    <table className="m-svc-prices">
      <caption className="m-visually-hidden">{t('carServices.card.otherSizes')}</caption>
      <tbody>
        {service.prices.map((price) => (
          <tr key={price.size} className={price.size === size ? 'm-svc-prices__on' : undefined}>
            <th scope="row">{t('carServices.size.' + price.size)}</th>
            <td>{format.price(price.amount)}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

function categoryIcon(category: string): string {
  switch (category) {
    case 'DETAILING':
      return '✨';
    case 'BODY_PAINT':
      return '🔧';
    case 'WRAP':
      return '🎨';
    case 'TINT_PPF':
      return '🛡️';
    case 'PHOTO_SESSION':
      return '📷';
    case 'MAINTENANCE':
      return '🛠️';
    default:
      return '🔩';
  }
}

export function ServiceIcon({ category }: { category: string }) {
  return (
    <div className={'m-svc-offer__ph m-svc-offer__ph--' + category.toLowerCase()} aria-hidden="true">
      {categoryIcon(category)}
    </div>
  );
}

/** Una oferta como en el mockup: quién, qué incluye, precio para el tamaño, tabla de los otros y la próxima cita. */
export function ServiceOfferRow({ service, size, vehicle, children }: { service: ServiceCard; size: VehicleSize | null; vehicle: VehicleRef | null; children?: ReactNode }) {
  const { t } = useTranslation();
  const format = useServicesFormat();
  const duration = useDurationLabel();
  const href = '/servicios/servicio/' + encodeURIComponent(service.id) + vehicleSearch(vehicle);
  const quoted = service.mode === 'QUOTE';
  const partner = service.partner;
  const where = [partner?.name, partner?.address?.split(',')[0], partner?.distanceKm !== null && partner?.distanceKm !== undefined ? t('carServices.card.distance', { km: partner.distanceKm }) : null]
    .filter(Boolean)
    .join(' · ');
  return (
    <article className="m-svc-offer" aria-labelledby={'svc-' + service.id}>
      <ServiceIcon category={service.category} />
      <div className="m-svc-offer__main">
        <span className={quoted ? 'm-svc-flag m-svc-flag--warn' : 'm-svc-flag'}>
          {t('carServices.card.verified')} · <RatingLabel partner={partner} />
        </span>
        <h3 id={'svc-' + service.id} className="m-svc-offer__title">
          <Link to={href}>{service.title}</Link>
        </h3>
        <p className="m-svc-offer__who">
          <b>{where}</b> · {duration(service.durationMinutes)}
          {service.mobileAvailable ? ' · ' + t('carServices.card.mobile') : ''}
        </p>
        {service.includes.length > 0 ? (
          <ul className="m-svc-checks">
            {service.includes.slice(0, 4).map((item) => (
              <li key={item}>{item}</li>
            ))}
          </ul>
        ) : null}
        {service.colors.length > 0 ? (
          <div className="m-svc-swatches" aria-label={t('carServices.card.colors')}>
            {service.colors.map((color) => (
              <span key={color.hex} className="m-svc-swatch" style={{ background: color.hex }} title={color.name} role="img" aria-label={color.name} />
            ))}
          </div>
        ) : null}
        {service.finishes.length > 0 ? (
          <div className="m-svc-finishes" aria-label={t('carServices.card.finishes')}>
            {service.finishes.map((finish) => (
              <span key={finish} className="m-svc-finish">
                {t('carServices.finish.' + finish)}
              </span>
            ))}
          </div>
        ) : null}
        {children}
      </div>
      <div className="m-svc-offer__price">
        <div>
          {service.priceForSize !== null && size ? (
            <>
              <p className="m-svc-offer__label">{t('carServices.card.priceFor', { size: t('carServices.size.' + size) })}</p>
              <p className="m-svc-offer__amount">{format.price(service.priceForSize)}</p>
            </>
          ) : service.fromPrice !== null ? (
            <>
              <p className="m-svc-offer__label">{t('carServices.card.priceFrom')}</p>
              <p className="m-svc-offer__amount">{format.price(service.fromPrice)}</p>
              {!size ? <small className="m-svc-offer__small">{t('carServices.card.chooseSize')}</small> : null}
            </>
          ) : null}
          {service.mobileAvailable && service.mobileSurcharge ? (
            <small className="m-svc-offer__small">{t('carServices.card.mobileSurcharge', { amount: format.price(service.mobileSurcharge) })}</small>
          ) : null}
          {service.sellerPrice !== null && service.sellerPrice !== undefined ? (
            <small className="m-svc-offer__seller">{t('carServices.card.sellerPrice', { amount: format.price(service.sellerPrice) })}</small>
          ) : null}
          {quoted && service.fromPrice !== null ? <small className="m-svc-offer__small">{t('carServices.card.quoteFirst')}</small> : null}
          <PriceTable service={service} size={size} />
        </div>
        {!quoted ? <p className="m-svc-slot">{service.nextSlot ? t('carServices.card.nextSlot', { when: slotLabel(service.nextSlot) }) : t('carServices.card.noSlot')}</p> : null}
        <Link className={quoted ? 'm-btn m-btn--secondary m-svc-offer__cta' : 'm-btn m-btn--primary m-svc-offer__cta'} to={href}>
          {quoted ? t('carServices.card.quote') : t('carServices.card.book')}
        </Link>
      </div>
    </article>
  );
}

/** «jueves 9:00» en la hora de Costa Rica. */
export function slotLabel(value: string): string {
  return new Intl.DateTimeFormat('es-CR', { weekday: 'long', day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit', timeZone: COSTA_RICA_TIME_ZONE }).format(new Date(value));
}

/** Fecha de hoy en Costa Rica (AAAA-MM-DD), y los próximos días para elegir. */
export function costaRicaDays(count: number, from = new Date()): string[] {
  const days: string[] = [];
  for (let i = 0; i < count; i += 1) {
    const day = new Date(from.getTime() + i * 86_400_000);
    days.push(new Intl.DateTimeFormat('en-CA', { timeZone: COSTA_RICA_TIME_ZONE }).format(day));
  }
  return days;
}

/** Elegir día y hora en la agenda del aliado (solo horas libres; el servidor vuelve a validar al reservar). */
export function SlotPicker({
  serviceId,
  value,
  onChange,
  label,
  firstSlot,
}: {
  serviceId: string;
  value: string | null;
  onChange: (slot: ServiceSlot | null) => void;
  label?: string;
  firstSlot?: string | null;
}) {
  const { t, i18n } = useTranslation();
  const days = useMemo(() => costaRicaDays(14), []);
  const initial = firstSlot ? new Intl.DateTimeFormat('en-CA', { timeZone: COSTA_RICA_TIME_ZONE }).format(new Date(firstSlot)) : days[0]!;
  const [day, setDay] = useState<string>(days.includes(initial) ? initial : days[0]!);
  const availability = useServiceAvailability(serviceId, day);
  // Sin datos y con error: la agenda no se pudo consultar (no confundir con una agenda sin cupo).
  const failed = availability.isError && !availability.data;
  const locale = i18n.language === 'en' ? 'en-US' : 'es-CR';
  const dayLabel = (value: string) =>
    new Intl.DateTimeFormat(locale, { weekday: 'short', day: 'numeric', month: 'short', timeZone: 'UTC' }).format(new Date(value + 'T12:00:00Z'));
  const timeLabel = (value: string) => new Intl.DateTimeFormat(locale, { hour: 'numeric', minute: '2-digit', timeZone: COSTA_RICA_TIME_ZONE }).format(new Date(value));
  return (
    <fieldset className="m-svc-slots">
      {label ? <legend>{label}</legend> : null}
      <div className="m-svc-slots__days" role="group" aria-label={t('carServices.detail.date')}>
        {days.map((option) => (
          <button
            key={option}
            type="button"
            className={option === day ? 'm-chip m-chip--on' : 'm-chip'}
            aria-pressed={option === day}
            onClick={() => {
              setDay(option);
              onChange(null);
            }}
          >
            {dayLabel(option)}
          </button>
        ))}
      </div>
      <p className="m-svc-slots__label">{t('carServices.detail.slots')}</p>
      {/* Tres estados distintos (F16): consultando, fallo recuperable y agenda sin cupo. Un fallo no es «sin horas». */}
      <p className="m-svc-muted m-svc-slots__status" role="status" aria-live="polite">
        {availability.isLoading ? t('carServices.detail.slotsLoading') : ''}
        {!failed && availability.data && availability.data.slots.length === 0 ? t('carServices.detail.noSlots') : ''}
      </p>
      {failed ? (
        <Alert tone="error" title={t('carServices.detail.slotsError')}>
          <p>{t('carServices.detail.slotsErrorHint')}</p>
          <Button variant="secondary" loading={availability.isFetching} onClick={() => void availability.refetch()}>
            {t('carServices.detail.slotsRetry')}
          </Button>
        </Alert>
      ) : null}
      <div className="m-svc-slots__times" role="group" aria-label={t('carServices.detail.slots')}>
        {(availability.data?.slots ?? []).map((slot) => (
          <button
            key={slot.startsAt}
            type="button"
            className={slot.startsAt === value ? 'm-chip m-chip--on' : 'm-chip'}
            aria-pressed={slot.startsAt === value}
            title={t('carServices.detail.remaining', { count: slot.remaining })}
            onClick={() => onChange(slot)}
          >
            {timeLabel(slot.startsAt)}
          </button>
        ))}
      </div>
    </fieldset>
  );
}

/** «Cómo funciona» en 4 pasos. */
export function HowItWorks() {
  const { t } = useTranslation();
  return (
    <section className="m-svc-how" aria-labelledby="svc-how">
      <h2 id="svc-how">{t('carServices.side.howTitle')}</h2>
      <ol>
        <li>{t('carServices.side.how1')}</li>
        <li>{t('carServices.side.how2')}</li>
        <li>{t('carServices.side.how3')}</li>
        <li>{t('carServices.side.how4')}</li>
      </ol>
    </section>
  );
}

/** Lleva a la página del cobro (interna o del proveedor) y vuelve a Mis servicios al terminar. */
export function useGoToCheckout() {
  const navigate = useNavigate();
  return (checkoutUrl: string | null | undefined) => {
    const url = safeCheckoutUrl(checkoutUrl, window.location.origin);
    if (url && url.startsWith('/')) navigate(withReturnTo(url, MY_SERVICES));
    else if (url) window.location.assign(url);
    else navigate(MY_SERVICES);
  };
}
