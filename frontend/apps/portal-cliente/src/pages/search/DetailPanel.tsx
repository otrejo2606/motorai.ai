import { forwardRef, useEffect, useState, type ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  useFairPrice,
  useListing,
  type FairPrice,
  type ListingDetail,
  type ListingSummary,
  sortPhotosForGallery,
} from '@motoria/api';
import { CertificationBadge, ErrorAlert, Loading, SpecFieldIcon, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { FavoriteButton } from '../../components/FavoriteButton';
import { useOpenSellerWhatsapp } from '../../components/ContactButtons';
import { ListingSealModules } from '../../components/ListingSealModules';
import { PhotoLightbox } from '../../components/PhotoLightbox';
import { SafetyTipsNote } from '../../components/SafetyTips';
import { NotInterestedButton, listingName } from './ResultCard';
import { daysSincePublished } from './resultTags';
import { fairPricePosition } from './fairPriceMeter';
import { FROM_SEARCH_STATE } from './searchReturn';
import { useListingPlaceText } from '../../components/location/DistanceLabel';

const GALLERY_THUMBS = 3;

function ShareIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
      <path d="M12 15V4M8 8l4-4 4 4" />
      <path d="M5 13v6h14v-6" />
    </svg>
  );
}

function CalendarIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
      <rect x="4" y="5" width="16" height="15" rx="2" />
      <path d="M4 10h16M9 3v4M15 3v4" />
    </svg>
  );
}

function PinIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
      <path d="M12 21s-6.5-5.8-6.5-11a6.5 6.5 0 0 1 13 0c0 5.2-6.5 11-6.5 11z" />
      <circle cx="12" cy="10" r="2.4" />
    </svg>
  );
}

/** Barra del precio justo con el precio del anuncio marcado (rango en el tercio central). */
export function FairPriceMeter({ fairPrice, price }: { fairPrice: FairPrice; price: number }) {
  const { t } = useTranslation();
  const format = useFormat(fairPrice.currency ?? appConfig.currency);
  if (fairPrice.low === null || fairPrice.high === null) return null;
  // Confianza baja: solo el rango como estimación preliminar, sin barra ni nivel de confianza.
  if (fairPrice.confidenceLevel === 'LOW' || fairPrice.status === 'LOW_CONFIDENCE') {
    return (
      <div className="m-fair-meter" data-testid="fair-price-preliminary">
        <p className="m-fair-meter__text">
          {t('ronda2.fair.preliminaryTitle')}:{' '}
          {t('ronda2.fair.preliminaryRange', {
            low: format.price(fairPrice.low, fairPrice.currency),
            high: format.price(fairPrice.high, fairPrice.currency),
          })}
        </p>
      </div>
    );
  }
  const position = fairPricePosition(price, fairPrice.low, fairPrice.high);
  return (
    <div className="m-fair-meter">
      <p className="m-fair-meter__text">
        {t('searchSplit.fair.estimate', {
          low: format.price(fairPrice.low, fairPrice.currency),
          high: format.price(fairPrice.high, fairPrice.currency),
        })}
        <span className="m-fair-meter__conf">
          {' · '}
          {t('searchSplit.fair.confidence', { level: t('pricing.confidenceLevel.' + fairPrice.confidenceLevel).toLowerCase() })}
        </span>
      </p>
      <div
        className="m-fair-meter__bar"
        role="img"
        aria-label={
          t('searchSplit.fair.meterLabel') + (fairPrice.position ? ': ' + t('searchSplit.fair.' + fairPrice.position) : '')
        }
      >
        <span className="m-fair-meter__range" aria-hidden="true" />
        <span className="m-fair-meter__mark" style={{ left: position + '%' }} aria-hidden="true" />
      </div>
    </div>
  );
}

function Fact({ icon, label, value }: { icon: ReactNode; label: string; value: string }) {
  return (
    <li className="m-panel-fact">
      <span className="m-panel-fact__icon">{icon}</span>
      <span>
        <span className="m-panel-fact__label">{label}</span>
        <span className="m-panel-fact__value">{value}</span>
      </span>
    </li>
  );
}

export interface DetailPanelProps {
  id: string;
  /** Resumen del listado: se muestra al instante mientras llega la ficha. */
  summary: ListingSummary | undefined;
  onHide: (id: string, name: string) => void;
  onShare: () => void;
}

/**
 * Panel lateral de la vista dividida: encabezado fijo (titulo, resumen, precio y estado de precio justo), botones,
 * galeria grande, resumen con iconos y barra de precio justo, sello con su semaforo y la descripcion. Desplazamiento
 * propio; reusa los componentes de la ficha (favoritos, visor, sello).
 */
export const DetailPanel = forwardRef<HTMLElement, DetailPanelProps>(function DetailPanel({ id, summary, onHide, onShare }, ref) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const listing = useListing(id);
  const fairPrice = useFairPrice(id);
  const [viewerIndex, setViewerIndex] = useState<number | null>(null);
  useEffect(() => setViewerIndex(null), [id]);

  const detail: ListingDetail | undefined = listing.data?.id === id ? listing.data : undefined;
  const base = detail ?? summary;
  const titleId = 'search-panel-title';
  // add-ubicacion-cercania: cantón del anuncio y, con ubicación del comprador, «a ~12 km».
  const placeText = useListingPlaceText(base ?? {});
  const { open: openSeller, whatsapp } = useOpenSellerWhatsapp(id);

  if (!base) {
    return (
      <section ref={ref} className="m-panel" role="region" aria-labelledby={titleId} tabIndex={-1}>
        <h2 id={titleId} className="m-visually-hidden">
          {t('searchSplit.panel.label')}
        </h2>
        <div className="m-panel__body">
          {listing.error ? <ErrorAlert error={listing.error} /> : <Loading label={t('searchSplit.panel.loading')} />}
        </div>
      </section>
    );
  }

  let name = listingName(base, t('listing.untitled'));
  if (base.modelYear && !name.includes(String(base.modelYear))) name += ' ' + base.modelYear;
  const days = daysSincePublished(base.publishedAt);
  const published =
    days === null
      ? null
      : days === 0
        ? t('searchSplit.panel.publishedToday')
        : days === 1
          ? t('searchSplit.panel.publishedYesterday')
          : t('searchSplit.panel.publishedDaysAgo', { count: days });
  const sub = [
    typeof base.mileage === 'number' ? t('listing.mileageValue', { value: format.number(base.mileage) }) : null,
    base.transmission ? t('transmission.' + base.transmission) : null,
    base.fuel ? t('fuel.' + base.fuel) : null,
    placeText,
    published,
  ].filter(Boolean);
  const fair = fairPrice.data && fairPrice.data.low !== null && fairPrice.data.high !== null ? fairPrice.data : null;
  const drivetrain = summary?.drivetrain ?? detail?.equipment?.drivetrain ?? null;

  const photos = detail
    ? sortPhotosForGallery(detail.photos.filter((photo) => Boolean(photo.publicUrl)))
    : summary?.coverPhotoUrl
      ? [{ slot: 'COVER', publicUrl: summary.coverPhotoUrl }]
      : [];
  const photoLabel = (slot: string) => t('photoProtocol.slots.' + slot + '.label', { defaultValue: name });
  const thumbs = photos.slice(1, 1 + GALLERY_THUMBS);
  const remaining = photos.length - GALLERY_THUMBS;

  const facts: { key: string; icon: ReactNode; label: string; value: string }[] = [];
  if (base.modelYear) facts.push({ key: 'year', icon: <CalendarIcon />, label: t('searchSplit.panel.year'), value: String(base.modelYear) });
  if (typeof base.mileage === 'number') {
    facts.push({
      key: 'mileage',
      icon: <SpecFieldIcon field="mileage" size={18} />,
      label: t('searchSplit.panel.mileage'),
      value: t('listing.mileageValue', { value: format.number(base.mileage) }),
    });
  }
  if (base.transmission) {
    facts.push({
      key: 'transmission',
      icon: <SpecFieldIcon field="transmission" size={18} />,
      label: t('searchSplit.panel.transmission'),
      value: t('transmission.' + base.transmission),
    });
  }
  if (base.fuel) {
    facts.push({ key: 'fuel', icon: <SpecFieldIcon field="fuel" size={18} />, label: t('searchSplit.panel.fuel'), value: t('fuel.' + base.fuel) });
  }
  if (drivetrain) {
    facts.push({
      key: 'drivetrain',
      icon: <SpecFieldIcon field="drivetrain" size={18} />,
      label: t('searchSplit.panel.drivetrain'),
      value: t('specs.drivetrain.' + drivetrain),
    });
  }
  if (placeText) {
    facts.push({ key: 'location', icon: <PinIcon />, label: t('searchSplit.panel.location'), value: placeText });
  }

  const fullHref = '/listings/' + encodeURIComponent(id);
  const seal = detail?.trustSeal ?? null;
  const certification = detail?.certification ?? null;
  const hasSealBox = Boolean(seal || certification);

  return (
    <section ref={ref} className="m-panel" role="region" aria-labelledby={titleId} tabIndex={-1}>
      <header className="m-panel__head">
        <div className="m-panel__heading">
          <h2 id={titleId} className="m-panel__title">
            {name}
          </h2>
          {sub.length > 0 ? <p className="m-panel__sub">{sub.join(' · ')}</p> : null}
        </div>
        <div className="m-panel__price">
          <p className="m-panel__amount">{format.price(base.price, base.currency)}</p>
          {fair?.position ? (
            <p className={'m-panel__fair m-panel__fair--' + fair.position.toLowerCase()}>
              {fair.position === 'WITHIN' ? <span aria-hidden="true">✓ </span> : null}
              {t('searchSplit.fair.' + fair.position)}
            </p>
          ) : null}
        </div>
      </header>

      <div className="m-panel__actions">
        {detail?.sellerWhatsapp ? (
          <button type="button" className="m-panel__btn m-panel__btn--primary" onClick={openSeller} disabled={whatsapp.isPending}>
            {t('searchSplit.panel.contact')}
          </button>
        ) : (
          <Link className="m-panel__btn m-panel__btn--primary" to={{ pathname: fullHref, hash: '#agendar' }} state={FROM_SEARCH_STATE}>
            {t('searchSplit.panel.contact')}
          </Link>
        )}
        <Link className="m-panel__btn m-panel__btn--accent" to={fullHref + '/financing'}>
          {t('searchSplit.panel.financing')}
        </Link>
        <span className="m-panel__square">
          <FavoriteButton listingId={id} name={name} compact />
        </span>
        <button type="button" className="m-panel__icon-btn" aria-label={t('searchSplit.panel.share')} title={t('searchSplit.panel.share')} onClick={onShare}>
          <ShareIcon />
        </button>
        <NotInterestedButton name={name} className="m-panel__icon-btn" onClick={() => onHide(id, name)} />
        {whatsapp.error ? <ErrorAlert error={whatsapp.error} /> : null}
        <Link className="m-panel__full" to={fullHref} state={FROM_SEARCH_STATE} aria-label={t('searchSplit.panel.fullListingLabel', { name })}>
          {t('searchSplit.panel.fullListing')} <span aria-hidden="true">↗</span>
        </Link>
      </div>
      <SafetyTipsNote compact />

      <div className="m-panel__body">
        {photos.length > 0 ? (
          <section className={'m-panel-gallery' + (thumbs.length === 0 ? ' m-panel-gallery--single' : '')} aria-label={t('searchSplit.panel.photos', { name })}>
            <button
              type="button"
              className="m-panel-gallery__main"
              aria-haspopup="dialog"
              aria-label={t('searchSplit.panel.photoOpen', { index: 1, total: photos.length })}
              onClick={() => (detail ? setViewerIndex(0) : undefined)}
            >
              <img src={photos[0].publicUrl ?? ''} alt="" />
            </button>
            {thumbs.length > 0 ? (
              <div className="m-panel-gallery__thumbs">
                {thumbs.map((photo, offset) => {
                  const index = offset + 1;
                  const more = offset === thumbs.length - 1 && remaining > 1 && photos.length > 1 + GALLERY_THUMBS;
                  return (
                    <button
                      key={photo.slot + index}
                      type="button"
                      className="m-panel-gallery__thumb"
                      aria-haspopup="dialog"
                      aria-label={
                        more
                          ? t('searchSplit.panel.morePhotosLabel', { total: photos.length })
                          : t('searchSplit.panel.photoOpen', { index: index + 1, total: photos.length })
                      }
                      onClick={() => setViewerIndex(index)}
                    >
                      <img src={photo.publicUrl ?? ''} alt="" loading="lazy" />
                      {more ? (
                        <span className="m-panel-gallery__more" aria-hidden="true">
                          {t('searchSplit.panel.morePhotos', { count: remaining })}
                        </span>
                      ) : null}
                    </button>
                  );
                })}
              </div>
            ) : null}
          </section>
        ) : null}
        {detail ? (
          <PhotoLightbox
            photos={photos.map((photo) => ({ src: photo.publicUrl ?? '', caption: photoLabel(photo.slot) }))}
            index={viewerIndex}
            name={name}
            onChange={setViewerIndex}
            onClose={() => setViewerIndex(null)}
          />
        ) : null}

        <div className={'m-panel__row' + (hasSealBox ? '' : ' m-panel__row--single')}>
          {facts.length > 0 || fair ? (
            <section className="m-panel-box" aria-labelledby="search-panel-summary">
              <h3 id="search-panel-summary" className="m-panel-box__title">
                {t('searchSplit.panel.summary')}
              </h3>
              {facts.length > 0 ? (
                <ul className="m-panel-facts">
                  {facts.map((fact) => (
                    <Fact key={fact.key} icon={fact.icon} label={fact.label} value={fact.value} />
                  ))}
                </ul>
              ) : null}
              {fair ? <FairPriceMeter fairPrice={fair} price={base.price} /> : null}
            </section>
          ) : null}
          {hasSealBox ? (
            <section className="m-panel-box m-panel-box--seal" aria-label={t('searchSplit.panel.sealTitle')}>
              {certification ? (
                <div className="m-panel-cert">
                  <CertificationBadge level={certification.level} />
                  <span>{t('searchSplit.panel.certifiedUntil', { date: format.date(certification.validUntil) })}</span>
                  {certification.inspectionId ? (
                    <Link to={'/inspections/' + encodeURIComponent(certification.inspectionId) + '/report'}>
                      {t('searchSplit.panel.viewReport')}
                    </Link>
                  ) : null}
                </div>
              ) : null}
              {seal ? <ListingSealModules seal={seal} inspectionId={certification?.inspectionId ?? null} /> : null}
            </section>
          ) : null}
        </div>

        {detail?.description ? (
          <section className="m-panel-desc" aria-labelledby="search-panel-desc">
            <h3 id="search-panel-desc" className="m-panel-box__title">
              {t('searchSplit.panel.description')}
            </h3>
            <p className="m-panel-desc__text">{detail.description}</p>
            <Link to={fullHref} state={FROM_SEARCH_STATE}>
              {t('searchSplit.panel.readMore')}
            </Link>
          </section>
        ) : null}
        {listing.isLoading ? <Loading label={t('searchSplit.panel.loading')} /> : null}
        {listing.error ? <p role="alert">{t('searchSplit.panel.error')}</p> : null}
      </div>
    </section>
  );
});
