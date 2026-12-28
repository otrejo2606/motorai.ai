import { forwardRef } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import type { ListingSummary } from '@motoria/api';
import { BodyTypeIcon, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { FavoriteButton } from '../../components/FavoriteButton';
import { isPlainClick } from '../../components/ListingCard';
import { FROM_SEARCH_STATE } from './searchReturn';
import { FAIR_PRICE_TAGS, NEW_LISTING_DAYS, resultTags, type ResultTag } from './resultTags';
import { useListingPlaceText } from '../../components/location/DistanceLabel';

export function listingName(listing: Pick<ListingSummary, 'title' | 'brand' | 'model' | 'modelYear'>, fallback: string) {
  return listing.title || [listing.brand, listing.model, listing.modelYear].filter(Boolean).join(' ') || fallback;
}

export function NotInterestedIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true" focusable="false">
      <circle cx="12" cy="12" r="8.5" />
      <path d="M6 6l12 12" />
    </svg>
  );
}

/** Boton «No me interesa» (solo icono, con nombre accesible). */
export function NotInterestedButton({ name, onClick, className = 'm-rcard__icon-btn' }: { name: string; onClick: () => void; className?: string }) {
  const { t } = useTranslation();
  return (
    <button
      type="button"
      className={className}
      aria-label={t('searchSplit.notInterestedLabel', { name })}
      title={t('searchSplit.notInterested')}
      onClick={onClick}
    >
      <NotInterestedIcon />
    </button>
  );
}

function useTagLabel() {
  const { t } = useTranslation();
  return (tag: ResultTag) => (tag.kind === 'priceDrop' ? t('searchSplit.tags.priceDrop') : t('searchSplit.tags.' + tag.kind));
}

/**
 * Tarjeta compacta de la lista de la vista dividida: foto 132×96, titulo, año · km · transmision · provincia, precio y
 * a lo sumo dos etiquetas mas «+N». Toda la tarjeta abre el carro en el panel (el enlace estirado sigue llevando a la
 * ficha con clic central o Ctrl/Cmd+clic). La abierta lleva aria-current.
 */
export const ResultCard = forwardRef<HTMLLIElement, {
  listing: ListingSummary;
  selected: boolean;
  onOpen: (id: string) => void;
  onHide: (listing: ListingSummary) => void;
}>(function ResultCard({ listing, selected, onOpen, onHide }, ref) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const tagLabel = useTagLabel();
  const name = listingName(listing, t('listing.untitled'));
  const placeText = useListingPlaceText(listing);
  const sub = [
    listing.modelYear ? String(listing.modelYear) : null,
    typeof listing.mileage === 'number' ? t('listing.mileageValue', { value: format.number(listing.mileage) }) : null,
    listing.transmission ? t('transmission.' + listing.transmission) : null,
    // add-ubicacion-cercania: cantón del anuncio y, con ubicación del comprador, «a ~12 km».
    placeText,
  ].filter(Boolean);
  const tags = resultTags(listing);
  const shown = tags.slice(0, 2);
  const rest = tags.slice(2);
  const drop = tags.find((tag) => tag.kind === 'priceDrop');
  return (
    <li ref={ref} className={'m-rcard' + (selected ? ' m-rcard--on' : '')} aria-current={selected ? 'true' : undefined}>
      <div className="m-rcard__media">
        {listing.coverPhotoUrl ? (
          <img className="m-rcard__img" src={listing.coverPhotoUrl} alt="" loading="lazy" decoding="async" />
        ) : (
          <div className="m-rcard__img m-rcard__img--empty">
            <BodyTypeIcon value={listing.bodyType ?? 'SEDAN'} size={40} />
          </div>
        )}
      </div>
      <div className="m-rcard__body">
        <h3 className="m-rcard__title">
          <Link
            className="m-rcard__link"
            to={'/listings/' + encodeURIComponent(listing.id)}
            state={FROM_SEARCH_STATE}
            aria-label={t('searchSplit.openHere', { name })}
            onClick={(event) => {
              if (isPlainClick(event)) {
                event.preventDefault();
                onOpen(listing.id);
              }
            }}
          >
            {name}
          </Link>
        </h3>
        {sub.length > 0 ? <p className="m-rcard__sub">{sub.join(' · ')}</p> : null}
        <p className="m-rcard__price">
          {format.price(listing.price, listing.currency)}
          {drop?.amount ? (
            <span className="m-rcard__drop">
              <span aria-hidden="true">↓ </span>
              {t('searchSplit.priceDropAmount', { amount: format.price(drop.amount, listing.currency) })}
            </span>
          ) : null}
        </p>
        {shown.length > 0 ? (
          <ul className="m-rcard__tags" aria-label={t('search.card.badges')}>
            {shown.map((tag) => (
              <li
                key={tag.kind}
                className={'m-rtag m-rtag--' + tag.kind}
                title={
                  tag.kind === 'new'
                    ? t('searchSplit.tags.newTitle', { days: NEW_LISTING_DAYS })
                    : FAIR_PRICE_TAGS.includes(tag.kind)
                      ? t('searchSplit.tags.fairPriceTitle')
                      : undefined
                }
              >
                {tag.kind === 'seal' || tag.kind === 'inspected' ? <span aria-hidden="true">✓ </span> : null}
                {tagLabel(tag)}
              </li>
            ))}
            {rest.length > 0 ? (
              <li className="m-rtag" title={t('searchSplit.tags.moreLabel', { list: rest.map(tagLabel).join(', ') })}>
                <span aria-hidden="true">{t('searchSplit.tags.more', { count: rest.length })}</span>
                <span className="m-visually-hidden">{t('searchSplit.tags.moreLabel', { list: rest.map(tagLabel).join(', ') })}</span>
              </li>
            ) : null}
          </ul>
        ) : null}
      </div>
      <div className="m-rcard__actions">
        <FavoriteButton listingId={listing.id} name={name} compact />
        <NotInterestedButton name={name} onClick={() => onHide(listing)} />
      </div>
    </li>
  );
});
