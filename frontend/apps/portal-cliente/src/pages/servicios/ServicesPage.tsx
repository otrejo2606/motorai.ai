import { Link, Navigate, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  SERVICE_TABS,
  SERVICE_TAB_SLUGS,
  bestQuote,
  serviceTabFromSlug,
  useMyQuoteRequests,
  useServiceListing,
  useServicePacks,
  type ServiceListing,
  type ServicePack,
  type ServiceTab,
  type VehicleRef,
} from '@motoria/api';
import { ErrorAlert, Loading, useBuyerLocation } from '@motoria/ui';
import { usePageMeta } from '../../seo';
import { HowItWorks, RatingLabel, ServiceOfferRow, VehicleHero, useServiceVehicleRef, useServicesFormat, vehicleSearch } from './servicesUi';
import './servicios.css';

// «Servicios para su carro» (add-servicios-carro), como el mockup aprobado: el vehículo de Mi Garaje con su tamaño,
// una sugerencia (detailing antes de las fotos para quien vende, o un pack), las pestañas con sus conteos, las ofertas
// con el precio para ese tamaño y la tabla de los demás, y al lado: cotizar un golpe con fotos, polarizado y PPF, y
// cómo funciona. Abajo, los packs de Motoria y dónde más aparecen los servicios.

function Suggestion({ listing, packs, vehicle }: { listing: ServiceListing; packs: ServicePack[]; vehicle: VehicleRef | null }) {
  const { t } = useTranslation();
  const format = useServicesFormat();
  const offer = listing.sellerOffer;
  if (offer) {
    return (
      <section className="m-svc-suggest" aria-labelledby="svc-suggest">
        <span className="m-svc-flag">{t('carServices.suggestion.badge')}</span>
        <h2 id="svc-suggest">{t('carServices.suggestion.sellerTitle', { title: offer.service.title })}</h2>
        <ul className="m-svc-checks">
          {offer.service.includes.slice(0, 3).map((item) => (
            <li key={item}>{item}</li>
          ))}
        </ul>
        <div className="m-svc-suggest__total">
          <div>
            <s>{format.price(offer.price)}</s>
            <b>{format.price(offer.discountedPrice)}</b>
          </div>
          <span className="m-svc-save">{t('carServices.suggestion.sellerSave', { pct: offer.pct })}</span>
        </div>
        <p className="m-svc-muted m-svc-small">{t('carServices.suggestion.sellerHint')}</p>
        <Link className="m-btn m-btn--primary" to={'/servicios/servicio/' + encodeURIComponent(offer.service.id) + vehicleSearch(vehicle)}>
          {t('carServices.suggestion.book')}
        </Link>
      </section>
    );
  }
  const pack = packs.find((item) => item.available) ?? packs[0];
  if (!pack) return null;
  return (
    <section className="m-svc-suggest" aria-labelledby="svc-suggest">
      <span className="m-svc-flag">{t('carServices.suggestion.badge')}</span>
      <h2 id="svc-suggest">{t('carServices.suggestion.packTitle', { name: pack.name })}</h2>
      <ul className="m-svc-checks">
        {pack.services.map((item) => (item.service ? <li key={item.service.id}>{item.service.title}</li> : null))}
        {pack.products.map((item) => (
          <li key={item.offerId}>
            {item.quantity > 1 ? item.quantity + ' × ' : ''}
            {item.title}
          </li>
        ))}
      </ul>
      <div className="m-svc-suggest__total">
        {pack.size ? (
          <div>
            <s>{format.price(pack.listTotal)}</s>
            <b>{format.price(pack.total)}</b>
          </div>
        ) : (
          <p className="m-svc-muted m-svc-small">{t('carServices.packs.chooseSize')}</p>
        )}
        <span className="m-svc-save">{t('carServices.suggestion.packSave', { pct: pack.discountPct })}</span>
      </div>
      <Link className="m-btn m-btn--primary" to={'/servicios/pack/' + encodeURIComponent(pack.id) + vehicleSearch(vehicle)}>
        {t('carServices.suggestion.see')}
      </Link>
    </section>
  );
}

function BodyPaintSide({ hours }: { hours: number }) {
  const { t } = useTranslation();
  const auth = useAuth();
  const format = useServicesFormat();
  const mine = useMyQuoteRequests(auth.isAuthenticated);
  const open = mine.data?.find((request) => request.status === 'OPEN' && request.category === 'BODY_PAINT');
  const quotes = open ? [...open.quotes].filter((quote) => quote.price !== null).sort((a, b) => (a.price ?? 0) - (b.price ?? 0)) : [];
  const best = open ? bestQuote(open.quotes) : null;
  return (
    <section className="m-svc-side" aria-labelledby="svc-body">
      <span className="m-svc-flag m-svc-flag--warn">{t('carServices.side.bodyBadge')}</span>
      <h2 id="svc-body">{t('carServices.side.bodyTitle')}</h2>
      <p className="m-svc-muted m-svc-small">{t('carServices.side.bodyText', { hours })}</p>
      <div className="m-svc-ph3" aria-hidden="true">
        <div>
          <i />
          {t('carServices.side.bodyPhoto1')}
        </div>
        <div>{t('carServices.side.bodyPhoto2')}</div>
        <div>{t('carServices.side.bodyPhoto3')}</div>
      </div>
      {open ? (
        <>
          <p className="m-svc-small">{t('carServices.side.bodyMine', { code: open.code, answered: open.answered, sent: open.sent })}</p>
          {quotes.slice(0, 3).map((quote) => (
            <div key={quote.id} className={quote.id === best?.id ? 'm-svc-q m-svc-q--best' : 'm-svc-q'}>
              <div>
                {quote.partner?.name}
                <div className="m-svc-q__t">
                  <RatingLabel partner={quote.partner} /> · {t('carServices.compare.days', { count: quote.workDays ?? 0 })}
                  {quote.warranty ? ' · ' + t('carServices.compare.warranty', { text: quote.warranty }) : ''}
                </div>
              </div>
              <b>{format.price(quote.price)}</b>
            </div>
          ))}
          <Link className="m-btn m-btn--primary m-svc-block" to={'/mis-servicios/cotizaciones/' + encodeURIComponent(open.id)}>
            {t('carServices.side.bodyCompare')}
          </Link>
        </>
      ) : (
        <Link className="m-btn m-btn--primary m-svc-block" to="/servicios/cotizar">
          {t('carServices.side.bodyCta')}
        </Link>
      )}
      <div className="m-svc-ia">
        🔍 <b>{t('carServices.side.inspection')}:</b> {t('carServices.side.inspectionText')}{' '}
        <Link to="/mi-garaje">{t('carServices.side.inspectionCta')}</Link>
      </div>
    </section>
  );
}

function TintSide({ listing, vehicle }: { listing: ServiceListing; vehicle: VehicleRef | null }) {
  const { t } = useTranslation();
  const format = useServicesFormat();
  const tint = useServiceListing('TINT_PPF', vehicle, null);
  const items = (listing.category === 'TINT_PPF' ? listing.services : (tint.data?.services ?? [])).slice(0, 2);
  return (
    <section className="m-svc-side" aria-labelledby="svc-tint">
      <span className="m-svc-flag">{t('carServices.side.tintBadge')}</span>
      <h2 id="svc-tint">{t('carServices.side.tintTitle')}</h2>
      {items.map((service) => (
        <Link key={service.id} className="m-svc-q m-svc-q--link" to={'/servicios/servicio/' + encodeURIComponent(service.id) + vehicleSearch(vehicle)}>
          <div>
            {service.title}
            <div className="m-svc-q__t">
              {service.partner?.name} · <RatingLabel partner={service.partner} />
            </div>
          </div>
          <b>{format.price(service.priceForSize ?? service.fromPrice)}</b>
        </Link>
      ))}
      {/* Nunca inventamos límites del polarizado: solo el texto que cargó el ADMIN con su fuente. */}
      {listing.info.tintInfoText ? (
        <p className="m-svc-note">
          {listing.info.tintInfoText}
          {listing.info.tintInfoSource ? <> {t('carServices.side.tintSource', { source: listing.info.tintInfoSource })}</> : null}
        </p>
      ) : (
        <p className="m-svc-note">{t('carServices.side.tintNoLimits')}</p>
      )}
    </section>
  );
}

function Packs({ packs, vehicle }: { packs: ServicePack[]; vehicle: VehicleRef | null }) {
  const { t } = useTranslation();
  const format = useServicesFormat();
  if (packs.length === 0) return null;
  return (
    <section className="m-svc-packs" aria-labelledby="svc-packs">
      <header className="m-svc-sec">
        <h2 id="svc-packs">{t('carServices.packs.title')}</h2>
        <p className="m-svc-muted">{t('carServices.packs.subtitle')}</p>
      </header>
      <div className="m-svc-packs__grid">
        {packs.map((pack) => (
          <article key={pack.id} className="m-svc-pack">
            <span className="m-svc-save">{t('carServices.packs.save', { pct: pack.discountPct })}</span>
            <h3>{pack.name}</h3>
            {pack.description ? <p className="m-svc-muted m-svc-small">{pack.description}</p> : null}
            <ul className="m-svc-checks">
              {pack.services.map((item, index) => (
                <li key={'s' + index}>{item.service?.title ?? '—'}</li>
              ))}
              {pack.products.map((item) => (
                <li key={item.offerId}>
                  {item.quantity > 1 ? item.quantity + ' × ' : ''}
                  {item.title}
                </li>
              ))}
            </ul>
            {pack.size ? (
              <p className="m-svc-pack__total">
                <s>{format.price(pack.listTotal)}</s> <b>{format.price(pack.total)}</b>
              </p>
            ) : (
              <p className="m-svc-muted m-svc-small">{t('carServices.packs.chooseSize')}</p>
            )}
            {pack.size && !pack.available ? <p className="m-svc-muted m-svc-small">{t('carServices.packs.unavailable')}</p> : null}
            <Link className="m-btn m-btn--secondary" to={'/servicios/pack/' + encodeURIComponent(pack.id) + vehicleSearch(vehicle)}>
              {t('carServices.packs.see')}
            </Link>
          </article>
        ))}
      </div>
    </section>
  );
}

function CrossSellBand() {
  const { t } = useTranslation();
  return (
    <section className="m-svc-band" aria-label={t('carServices.packs.title')}>
      <div>
        <b>{t('carServices.band.listingTitle')}</b>
        <p>{t('carServices.band.listingText')}</p>
      </div>
      <div>
        <b>{t('carServices.band.garageTitle')}</b>
        <p>{t('carServices.band.garageText')}</p>
      </div>
      <div>
        <b>{t('carServices.band.sellerTitle')}</b>
        <p>{t('carServices.band.sellerText')}</p>
      </div>
    </section>
  );
}

export function ServicesPage() {
  const { t } = useTranslation();
  const { category: slug } = useParams();
  const tab: ServiceTab | null = slug ? serviceTabFromSlug(slug) : 'DETAILING';
  const [vehicle, setVehicle] = useServiceVehicleRef();
  const { code: near, location } = useBuyerLocation();
  const listing = useServiceListing(tab ?? 'DETAILING', vehicle, near);
  const packs = useServicePacks(vehicle);
  const tabLabel = t('carServices.category.' + (tab ?? 'DETAILING'));
  usePageMeta(
    tab
      ? {
          title: slug ? t('carServices.seo.titleTab', { tab: tabLabel }) : t('carServices.seo.title'),
          description: t('carServices.seo.description'),
          canonicalPath: slug ? '/servicios/' + SERVICE_TAB_SLUGS[tab] : '/servicios',
        }
      : null,
  );
  if (!tab) return <Navigate replace to="/servicios" />;
  const data = listing.data;
  const size = data?.vehicle.size ?? vehicle?.size ?? null;
  const counts = new Map((data?.categories ?? []).map((item) => [item.category, item.count]));
  return (
    <div className="m-svc">
      <header className="m-svc__head">
        <h1>{t('carServices.list.title')}</h1>
        <p className="m-svc-muted">{t('carServices.list.subtitle')}</p>
      </header>
      <div className="m-svc-hero">
        <VehicleHero vehicle={vehicle} view={data?.vehicle ?? null} onChange={setVehicle} />
        {data ? <Suggestion listing={data} packs={packs.data ?? []} vehicle={vehicle} /> : null}
      </div>
      <nav className="m-svc-tabs" aria-label={t('carServices.list.tabs')}>
        {SERVICE_TABS.map((option) => (
          <Link
            key={option}
            to={'/servicios/' + SERVICE_TAB_SLUGS[option] + vehicleSearch(vehicle)}
            className={option === tab ? 'm-svc-tab m-svc-tab--on' : 'm-svc-tab'}
            aria-current={option === tab ? 'page' : undefined}
          >
            {t('carServices.category.' + option)} <em>{counts.get(option) ?? 0}</em>
          </Link>
        ))}
        {location ? <span className="m-svc-near">{t('carServices.list.near', { place: location.districtName ?? location.cantonName })}</span> : null}
      </nav>
      {listing.error ? <ErrorAlert error={listing.error} /> : null}
      {/* Reserva de altura mientras llegan los servicios: lo que va debajo no salta (CLS). */}
      {listing.isLoading ? (
        <div className="m-route-fallback">
          <Loading />
        </div>
      ) : null}
      {data ? (
        <div className="m-svc-cols">
          <div>
            {data.services.length === 0 ? <p className="m-svc-empty">{t('carServices.list.empty')}</p> : null}
            {data.services.map((service) => (
              <ServiceOfferRow key={service.id} service={service} size={size} vehicle={vehicle} />
            ))}
            {tab === 'WRAP' ? <p className="m-svc-note">{t('carServices.list.wrapNote')}</p> : null}
          </div>
          <aside className="m-svc-aside">
            <BodyPaintSide hours={data.info.quoteResponseHours} />
            <TintSide listing={data} vehicle={vehicle} />
            <HowItWorks />
          </aside>
        </div>
      ) : null}
      <Packs packs={packs.data ?? []} vehicle={vehicle} />
      <CrossSellBand />
    </div>
  );
}
