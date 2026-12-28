import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import type { HighEndBadge, ListingSummary } from '@motoria/api';
import { useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { AdvisorButton } from './AdvisorDialog';
import { ClassicIllustration } from './ClassicIllustration';
import { cardChips, hasPublicPrice } from './highEndFormat';

/** Tarjeta grande de la vitrina: foto, etiquetas de inspección y sello, datos clave, precio o «Precio a consultar». */
export function HighEndCard({ listing, badge }: { listing: ListingSummary; badge: HighEndBadge | undefined }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const name = listing.title || [listing.brand, listing.model].filter(Boolean).join(' ') || t('listing.untitled');
  const collection = Boolean(badge?.collection);
  const href = '/listings/' + encodeURIComponent(listing.id);
  const meta = [
    listing.modelYear ? String(listing.modelYear) : null,
    typeof listing.mileage === 'number' ? t('listing.mileageValue', { value: format.number(listing.mileage) }) : null,
    listing.fuel ? t('fuel.' + listing.fuel) : null,
    listing.place?.cantonName ?? (listing.province ? t('province.' + listing.province) : null),
  ].filter(Boolean);
  const chips = collection && badge?.restorationLevel
    ? [t('highEnd.restoration.' + badge.restorationLevel)]
    : cardChips(listing, badge).map((chip) => t('highEnd.card.chips.' + chip));
  const priced = hasPublicPrice(listing.price) && !badge?.priceOnRequest;
  const inspectionLabel =
    badge?.extendedInspection === 'SPECIALIST'
      ? t('highEnd.card.specialistInspection')
      : badge?.extendedInspection === 'EXTENDED'
        ? t('highEnd.card.extendedInspection')
        : null;
  return (
    <article className={collection ? 'm-he-card m-he-card--classic' : 'm-he-card'}>
      <div className="m-he-card__media">
        {listing.coverPhotoUrl ? (
          <img src={listing.coverPhotoUrl} alt="" loading="lazy" decoding="async" />
        ) : (
          <div className="m-he-card__art">
            <ClassicIllustration kind={listing.bodyType === 'SEDAN' || listing.bodyType === 'COUPE' ? 'sedan' : 'offroad'} />
          </div>
        )}
        {collection && listing.modelYear ? (
          <span className="m-he-tag m-he-tag--dark">{t('highEnd.card.collectionYear', { year: listing.modelYear })}</span>
        ) : inspectionLabel ? (
          <span className="m-he-tag">{inspectionLabel}</span>
        ) : null}
        {badge?.reservedUntil ? (
          <span className="m-he-card__seal m-he-card__seal--reserved">{t('highEnd.card.reserved')}</span>
        ) : listing.trustSeal || listing.certificationLevel ? (
          <span className="m-he-card__seal">{t('highEnd.card.seal')}</span>
        ) : null}
      </div>
      <div className="m-he-card__body">
        <h3>
          <Link to={href} className="m-he-card__link">
            {name}
          </Link>
        </h3>
        {meta.length ? <p className="m-he-card__meta">{meta.join(' · ')}</p> : null}
        {chips.length ? (
          <ul className="m-he-card__chips">
            {chips.map((chip, index) => (
              <li key={chip} className={index === 0 ? 'on' : undefined}>
                {chip}
              </li>
            ))}
          </ul>
        ) : null}
        <div className="m-he-card__foot">
          <p className={priced ? 'm-he-card__price' : 'm-he-card__price m-he-card__price--ask'}>
            {priced ? format.price(listing.price, listing.currency) : t('highEnd.card.priceOnRequest')}
          </p>
          <AdvisorButton listingId={listing.id} kind={priced ? 'ADVISOR' : 'PRICE'} className="m-he-card__cta">
            {priced ? t('highEnd.card.talkAdvisor') : t('highEnd.card.askPrice')} →
          </AdvisorButton>
        </div>
      </div>
    </article>
  );
}
