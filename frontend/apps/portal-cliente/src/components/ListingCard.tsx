import type { MouseEvent, ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import type { ListingSummary } from '@motoria/api';
import { BodyTypeIcon, SpecFieldIcon, TrustSealBadge, useFormat } from '@motoria/ui';
import { appConfig } from '../config';
import { CompareToggle } from '../pages/pricing/CompareToggle';
import { FavoriteButton } from './FavoriteButton';
import { PriceDropBadge } from './PriceDrop';
import { useListingPlaceText } from './location/DistanceLabel';
import './listing-card.css';

/** Sello sobre la foto: el nivel de certificacion si lo hay; si no, los datos registrales verificados. */
function MediaSeal({ listing }: { listing: ListingSummary }) {
  const { t } = useTranslation();
  if (listing.certificationLevel) {
    return (
      <span className={'m-lcard__seal m-lcard__seal--' + listing.certificationLevel.toLowerCase()}>
        <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" aria-hidden="true">
          <path d="M12 3l7 3v5c0 4.5-3 8.2-7 10-4-1.8-7-5.5-7-10V6z" />
          <path d="M9 12l2 2 4-4" />
        </svg>
        {t('certificationLevel.' + listing.certificationLevel)}
      </span>
    );
  }
  if (listing.trustLevel === 'REGISTRY_VERIFIED') {
    return (
      <span className="m-lcard__seal">
        <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" aria-hidden="true">
          <path d="M5 12l4 4 10-10" />
        </svg>
        {t('trust.REGISTRY_VERIFIED')}
      </span>
    );
  }
  return null;
}

/** Rotulo del destacado pagado (add-promocion-redes): solo se muestra; no cambia el orden de la busqueda. */
export function FeaturedBadge({ className = 'm-lcard__featured' }: { className?: string }) {
  const { t } = useTranslation();
  return (
    <span className={className}>
      <svg width="13" height="13" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true" focusable="false">
        <path d="M12 3l2.7 5.6 6.1.8-4.5 4.2 1.1 6.1L12 16.8 6.6 19.7l1.1-6.1-4.5-4.2 6.1-.8z" />
      </svg>
      {t('featured.badge')}
    </span>
  );
}

/**
 * Tarjeta de un anuncio en la busqueda y el inicio. Todo el bloque es clicable (enlace estirado sobre el titulo) y el
 * boton de comparar queda por encima. El precio domina; los datos clave van con icono y a lo sumo dos etiquetas.
 */
export interface ListingCardProps {
  listing: ListingSummary;
  /** Busqueda en computadora: un clic normal abre el carro en el panel lateral en vez de navegar a la ficha. */
  onOpen?: (id: string) => void;
  /** Estado de navegacion del enlace a la ficha (p. ej. para la barra «k de N»). */
  linkState?: unknown;
  /** Acciones extra junto al corazon (p. ej. «No me interesa»). */
  extraActions?: ReactNode;
}

/** Clave de la etiqueta del veredicto de precio justo (searchSplit.tags.*); null para ABOVE o sin veredicto. */
function fairPriceTagKey(position: ListingSummary['fairPricePosition']): 'fairPrice' | 'belowMarket' | null {
  if (position === 'WITHIN') return 'fairPrice';
  if (position === 'BELOW') return 'belowMarket';
  return null;
}

/** Clic normal (sin teclas modificadoras ni boton central): se puede interceptar para abrir el panel lateral. */
export function isPlainClick(event: MouseEvent): boolean {
  return event.button === 0 && !event.metaKey && !event.ctrlKey && !event.shiftKey && !event.altKey;
}

export function ListingCard({ listing, onOpen, linkState, extraActions }: ListingCardProps) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const name =
    listing.title || [listing.brand, listing.model, listing.modelYear].filter(Boolean).join(' ') || t('listing.untitled');
  // add-ubicacion-cercania: cantón del anuncio y, con ubicación del comprador, «a ~12 km».
  const placeText = useListingPlaceText(listing);
  const eyebrow = [listing.modelYear ? String(listing.modelYear) : '', placeText ?? '']
    .filter(Boolean)
    .join(' · ');
  // add-disponibilidad-publica-precio-tarjeta: el veredicto guardado de precio justo va primero («Precio justo» o
  // «Bajo el mercado»; ABOVE no lleva etiqueta) y la tarjeta sigue mostrando a lo sumo dos etiquetas.
  const fairPrice = fairPriceTagKey(listing.fairPricePosition);
  const tags = [
    listing.taxPaid === true ? t('search.card.taxPaid') : '',
    listing.inspectionCurrent === true ? t('search.card.inspectionCurrent') : '',
    listing.acceptsTradeIn === true ? t('search.card.tradeIn') : '',
  ]
    .filter(Boolean)
    .slice(0, fairPrice ? 1 : 2);
  return (
    <article className="m-lcard">
      <div className="m-lcard__media">
        {listing.coverPhotoUrl ? (
          <img className="m-lcard__img" src={listing.coverPhotoUrl} alt="" loading="lazy" decoding="async" />
        ) : (
          <div className="m-lcard__img m-lcard__img--empty">
            <BodyTypeIcon value={listing.bodyType ?? 'SEDAN'} size={56} />
          </div>
        )}
        <MediaSeal listing={listing} />
        {listing.featuredUntil ? <FeaturedBadge /> : null}
        <TrustSealBadge seal={listing.trustSeal} className="m-lcard__trust" />
      </div>
      <div className="m-lcard__body">
        {listing.sellerKind === 'DEALER' ? (
          // add-atajos-agencia-premium: marca de los anuncios de agencia, nuevo o usado.
          <p className={listing.stock === 'NEW' ? 'm-lcard__dealer m-lcard__dealer--new' : 'm-lcard__dealer'}>
            {t('sellerKind.DEALER')} · {t('vehicleStock.' + (listing.stock ?? 'USED'))}
          </p>
        ) : null}
        {eyebrow ? <p className="m-lcard__eyebrow">{eyebrow}</p> : null}
        <h3 className="m-lcard__title">
          <Link
            className="m-lcard__link"
            to={'/listings/' + encodeURIComponent(listing.id)}
            state={linkState}
            onClick={(event) => {
              if (onOpen && isPlainClick(event)) {
                event.preventDefault();
                onOpen(listing.id);
              }
            }}
          >
            {name}
          </Link>
        </h3>
        <p className="m-lcard__price">
          {/* add-gama-alta-coleccion: «Precio a consultar» llega sin precio público. */}
          <span>{listing.price == null ? t('highEnd.card.priceOnRequest') : format.price(listing.price, listing.currency)}</span>
          {listing.negotiable ? <span className="m-lcard__nego">{t('search.card.negotiable')}</span> : null}
        </p>
        <PriceDropBadge listing={listing} />
        <ul className="m-lcard__specs">
          {typeof listing.mileage === 'number' ? (
            <li>
              <SpecFieldIcon field="mileage" size={16} />
              {t('listing.mileageValue', { value: format.number(listing.mileage) })}
            </li>
          ) : null}
          {listing.fuel ? (
            <li>
              <SpecFieldIcon field="fuel" size={16} />
              {t('fuel.' + listing.fuel)}
            </li>
          ) : null}
          {listing.transmission ? (
            <li>
              <SpecFieldIcon field="transmission" size={16} />
              {t('transmission.' + listing.transmission)}
            </li>
          ) : null}
        </ul>
        {tags.length > 0 || fairPrice ? (
          <ul className="m-lcard__tags" aria-label={t('search.card.badges')}>
            {fairPrice ? (
              <li className="m-lcard__fair" title={t('searchSplit.tags.fairPriceTitle')}>
                {t('searchSplit.tags.' + fairPrice)}
              </li>
            ) : null}
            {tags.map((tag) => (
              <li key={tag}>{tag}</li>
            ))}
          </ul>
        ) : null}
        <div className="m-lcard__actions">
          <CompareToggle listingId={listing.id} name={name} />
          <FavoriteButton listingId={listing.id} name={name} compact />
          {extraActions}
        </div>
      </div>
    </article>
  );
}
