import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  useBookService,
  useRequestQuote,
  useServiceDetail,
  useServiceInfo,
  useServiceVehicle,
  type ServiceCard,
  type ServiceSlot,
  type VehicleRef,
  type WrapFinish,
} from '@motoria/api';
import { Alert, Button, ErrorAlert, Loading, TextAreaField, TextField, useBreadcrumbs, useBuyerLocation, useSignIn } from '@motoria/ui';
import { usePageMeta } from '../../seo';
import { PlacePicker } from './PlacePicker';
import {
  HowItWorks,
  PriceTable,
  RatingLabel,
  ServiceIcon,
  SlotPicker,
  VehicleHero,
  useDurationLabel,
  useGoToCheckout,
  useServiceVehicleRef,
  useServicesFormat,
} from './servicesUi';
import './servicios.css';

// Detalle de un servicio (add-servicios-carro): qué incluye, precio por tamaño y la agenda del aliado para reservar y
// pagar en línea; un wrap se cotiza eligiendo color y acabado; la latonería se cotiza con fotos.

function BookingBox({ service, vehicle }: { service: ServiceCard; vehicle: VehicleRef | null }) {
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const format = useServicesFormat();
  const book = useBookService();
  const goToCheckout = useGoToCheckout();
  const [slot, setSlot] = useState<ServiceSlot | null>(null);
  const [mobile, setMobile] = useState(false);
  const [address, setAddress] = useState('');
  const price = service.priceForSize;
  const surcharge = mobile && service.mobileSurcharge ? service.mobileSurcharge : 0;
  const discount = price !== null && service.sellerPrice !== null ? price - service.sellerPrice : 0;
  const total = price === null ? null : price + surcharge - discount;
  return (
    <section className="m-svc-box" aria-labelledby="svc-book">
      <h2 id="svc-book">{t('carServices.detail.book')}</h2>
      <SlotPicker serviceId={service.id} value={slot?.startsAt ?? null} onChange={setSlot} firstSlot={service.nextSlot} />
      {service.mobileAvailable ? (
        <label className="m-svc-check">
          <input type="checkbox" checked={mobile} onChange={(event) => setMobile(event.target.checked)} />{' '}
          {t('carServices.detail.mobile', { amount: format.price(service.mobileSurcharge ?? 0) })}
        </label>
      ) : null}
      {mobile ? <TextField label={t('carServices.detail.mobileAddress')} value={address} maxLength={300} onChange={(event) => setAddress(event.target.value)} /> : null}
      {price === null ? (
        <Alert tone="info">{t('carServices.detail.sizeFirst')}</Alert>
      ) : (
        <dl className="m-svc-sum">
          <dt>{t('carServices.detail.price')}</dt>
          <dd>{format.price(price)}</dd>
          {surcharge > 0 ? (
            <>
              <dt>{t('carServices.detail.surcharge')}</dt>
              <dd>{format.price(surcharge)}</dd>
            </>
          ) : null}
          {discount > 0 ? (
            <>
              <dt>{t('carServices.discountReason.SELLER')}</dt>
              <dd>−{format.price(discount)}</dd>
            </>
          ) : null}
          <dt>
            <b>{t('carServices.detail.total')}</b>
          </dt>
          <dd>
            <b>{format.price(total)}</b>
          </dd>
        </dl>
      )}
      {book.error ? <ErrorAlert error={book.error} /> : null}
      {auth.isAuthenticated ? (
        <Button
          disabled={!slot || price === null || (mobile && address.trim().length < 5)}
          loading={book.isPending}
          onClick={() =>
            slot &&
            book.mutate(
              { serviceId: service.id, startsAt: slot.startsAt, vehicle: vehicle ?? {}, mobile, address: mobile ? address.trim() : null },
              { onSuccess: (booking) => goToCheckout(booking.checkoutUrl) },
            )
          }
        >
          {t('carServices.detail.pay')}
        </Button>
      ) : (
        <Button onClick={() => signIn()}>{t('carServices.detail.signIn')}</Button>
      )}
      <p className="m-svc-muted m-svc-small">{t('carServices.detail.holdNote')}</p>
      <p className="m-svc-muted m-svc-small">{t('carServices.detail.cancelNote')}</p>
    </section>
  );
}

function WrapQuoteBox({ service, vehicle }: { service: ServiceCard; vehicle: VehicleRef | null }) {
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const request = useRequestQuote();
  const { code } = useBuyerLocation();
  const [color, setColor] = useState(service.colors[0]?.hex ?? '');
  const [finish, setFinish] = useState<WrapFinish | ''>(service.finishes[0] ?? '');
  const [description, setDescription] = useState('');
  const [place, setPlace] = useState<string | null>(code);
  return (
    <section className="m-svc-box" aria-labelledby="svc-wrap">
      <h2 id="svc-wrap">{t('carServices.detail.wrapTitle')}</h2>
      <fieldset className="m-svc-fieldset">
        <legend>{t('carServices.detail.wrapColor')}</legend>
        <div className="m-svc-swatches m-svc-swatches--big">
          {service.colors.map((option) => (
            <button
              key={option.hex}
              type="button"
              className={option.hex === color ? 'm-svc-swatch m-svc-swatch--on' : 'm-svc-swatch'}
              style={{ background: option.hex }}
              aria-pressed={option.hex === color}
              aria-label={option.name}
              title={option.name}
              onClick={() => setColor(option.hex)}
            />
          ))}
        </div>
        <p className="m-svc-small">{service.colors.find((option) => option.hex === color)?.name}</p>
      </fieldset>
      <fieldset className="m-svc-fieldset">
        <legend>{t('carServices.detail.wrapFinish')}</legend>
        <div className="m-svc-finishes">
          {service.finishes.map((option) => (
            <button key={option} type="button" className={option === finish ? 'm-chip m-chip--on' : 'm-chip'} aria-pressed={option === finish} onClick={() => setFinish(option)}>
              {t('carServices.finish.' + option)}
            </button>
          ))}
        </div>
      </fieldset>
      <TextAreaField label={t('carServices.detail.wrapDescription')} value={description} maxLength={1000} onChange={(event) => setDescription(event.target.value)} />
      <PlacePicker label={t('carServices.detail.place')} value={place} onChange={setPlace} />
      {request.error ? <ErrorAlert error={request.error} /> : null}
      {request.data ? <Alert tone="success">{t('carServices.quote.sent', { code: request.data.code, count: request.data.sent })}</Alert> : null}
      {auth.isAuthenticated ? (
        <Button
          disabled={!color || !finish || description.trim().length < 10 || Boolean(request.data)}
          loading={request.isPending}
          onClick={() =>
            request.mutate({
              category: 'WRAP',
              serviceId: service.id,
              description: description.trim(),
              photos: [],
              vehicle: vehicle ?? {},
              placeCode: place,
              wrapColorHex: color,
              wrapFinish: finish || null,
            })
          }
        >
          {t('carServices.detail.sendQuote')}
        </Button>
      ) : (
        <Button onClick={() => signIn()}>{t('carServices.quote.signIn')}</Button>
      )}
      <p className="m-svc-note">{t('carServices.list.wrapNote')}</p>
      <p className="m-svc-muted m-svc-small">{t('carServices.quote.privacy')}</p>
    </section>
  );
}

export function ServiceDetailPage() {
  const { t } = useTranslation();
  const { id } = useParams();
  const [vehicle, setVehicle] = useServiceVehicleRef();
  const { code } = useBuyerLocation();
  const detail = useServiceDetail(id, vehicle, code);
  const vehicleView = useServiceVehicle(vehicle);
  const info = useServiceInfo();
  const duration = useDurationLabel();
  const service = detail.data;
  useBreadcrumbs(service ? { current: service.title } : null);
  usePageMeta(service ? { title: service.title + ' · ' + (service.partner?.name ?? '') + ' | Motoria', description: service.summary ?? t('carServices.seo.description') } : null);
  if (detail.isLoading) return <Loading />;
  if (detail.error || !service) return <ErrorAlert error={detail.error} />;
  const size = vehicleView.data?.size ?? vehicle?.size ?? null;
  return (
    <div className="m-svc">
      <div className="m-svc-cols">
        <div>
          <header className="m-svc-detail__head">
            <ServiceIcon category={service.category} />
            <div>
              <span className="m-svc-flag">
                {t('carServices.category.' + service.category)} · {t('carServices.card.verified')} · <RatingLabel partner={service.partner} />
              </span>
              <h1>{service.title}</h1>
              {service.summary ? <p className="m-svc-muted">{service.summary}</p> : null}
            </div>
          </header>
          <VehicleHero vehicle={vehicle} view={vehicleView.data} onChange={setVehicle} />
          <section className="m-svc-box">
            <dl className="m-svc-facts">
              <dt>{t('carServices.detail.partner')}</dt>
              <dd>
                {service.partner?.name}
                {service.partner?.distanceKm !== null && service.partner?.distanceKm !== undefined ? ' · ' + t('carServices.card.distance', { km: service.partner.distanceKm }) : ''}
              </dd>
              <dt>{t('carServices.detail.address')}</dt>
              <dd>{service.partner?.address}</dd>
              <dt>{t('carServices.detail.duration')}</dt>
              <dd>{duration(service.durationMinutes)}</dd>
              {service.warranty ? (
                <>
                  <dt>{t('carServices.detail.warranty')}</dt>
                  <dd>{service.warranty}</dd>
                </>
              ) : null}
            </dl>
            {service.includes.length > 0 ? (
              <>
                <h2>{t('carServices.detail.includes')}</h2>
                <ul className="m-svc-checks">
                  {service.includes.map((item) => (
                    <li key={item}>{item}</li>
                  ))}
                </ul>
              </>
            ) : null}
            {service.prices.length > 0 ? (
              <>
                <h2>{t('carServices.detail.prices')}</h2>
                <PriceTable service={service} size={size} />
              </>
            ) : null}
            {service.category === 'TINT_PPF' ? (
              <p className="m-svc-note">
                {info.data?.tintInfoText
                  ? info.data.tintInfoText + (info.data.tintInfoSource ? ' ' + t('carServices.side.tintSource', { source: info.data.tintInfoSource }) : '')
                  : t('carServices.side.tintNoLimits')}
              </p>
            ) : null}
          </section>
        </div>
        <aside className="m-svc-aside">
          {service.category === 'WRAP' ? (
            <WrapQuoteBox service={service} vehicle={vehicle} />
          ) : service.category === 'BODY_PAINT' ? (
            <section className="m-svc-box">
              <p>{t('carServices.detail.bodyPaintCta')}</p>
              <Link className="m-btn m-btn--primary" to="/servicios/cotizar">
                {t('carServices.side.bodyCta')}
              </Link>
            </section>
          ) : (
            <BookingBox service={service} vehicle={vehicle} />
          )}
          <HowItWorks />
        </aside>
      </div>
    </div>
  );
}
