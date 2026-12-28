import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useComparables, type PricingListingCard } from '@motoria/api';
import { Badge, Card, CertificationBadge, Loading, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { CompareToggle } from './CompareToggle';
import './pricing.css';

export function listingName(listing: PricingListingCard, untitled: string): string {
  return listing.title || [listing.brand, listing.model, listing.modelYear].filter(Boolean).join(' ') || untitled;
}

/** Tarjeta compacta de un anuncio para las alternativas y el asistente; «Patrocinado» solo como etiqueta. */
export function PricingCard({ listing, children }: { listing: PricingListingCard; children?: ReactNode }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const name = listingName(listing, t('listing.untitled'));
  const facts = [
    listing.modelYear ? String(listing.modelYear) : '',
    typeof listing.mileage === 'number' ? t('listing.mileageValue', { value: format.number(listing.mileage) }) : '',
    listing.fuel ? t('fuel.' + listing.fuel) : '',
    listing.transmission ? t('transmission.' + listing.transmission) : '',
  ].filter(Boolean);
  return (
    <article className="m-card m-pricing-card">
      {listing.coverPhotoUrl ? (
        <img className="m-photo m-pricing-card__photo" src={listing.coverPhotoUrl} alt={name} loading="lazy" />
      ) : null}
      <h3 className="m-card__title">
        <Link to={'/listings/' + encodeURIComponent(listing.id)}>{name}</Link>
      </h3>
      <p className="m-pricing-card__price">
        {listing.price == null ? t('highEnd.card.priceOnRequest') : format.price(listing.price, listing.currency)}
      </p>
      {facts.length > 0 ? <p className="m-text-muted">{facts.join(' · ')}</p> : null}
      <p className="m-pricing-card__badges">
        {listing.certificationLevel ? <CertificationBadge level={listing.certificationLevel} /> : null}
        {listing.sponsored ? <Badge tone="neutral">{t('pricing.sponsored')}</Badge> : null}
      </p>
      {children}
      <CompareToggle listingId={listing.id} name={name} />
    </article>
  );
}

/** Alternativas publicadas del mismo segmento, con el criterio visible. */
export function ComparablesPanel({ listingId }: { listingId: string }) {
  const { t } = useTranslation();
  const comparables = useComparables(listingId);
  const data = comparables.data;
  const format = useFormat(data?.criteria.currency ?? appConfig.currency);
  const criteria = data?.criteria;
  const complete =
    criteria &&
    criteria.minPrice !== null &&
    criteria.maxPrice !== null &&
    criteria.yearFrom !== null &&
    criteria.yearTo !== null &&
    criteria.minMileage !== null &&
    criteria.maxMileage !== null;
  return (
    <Card title={t('pricing.comparables.title')}>
      {comparables.isLoading ? <Loading /> : null}
      {comparables.error ? <p>{t('pricing.comparables.unavailable')}</p> : null}
      {criteria ? (
        <p className="m-text-muted">
          {complete
            ? t('pricing.comparables.criteria', {
                minPrice: format.price(criteria.minPrice, criteria.currency),
                maxPrice: format.price(criteria.maxPrice, criteria.currency),
                yearFrom: criteria.yearFrom,
                yearTo: criteria.yearTo,
                minMileage: format.number(criteria.minMileage),
                maxMileage: format.number(criteria.maxMileage),
              })
            : t('pricing.comparables.criteriaUnknown')}
        </p>
      ) : null}
      {data && data.items.length === 0 ? <p>{t('pricing.comparables.empty')}</p> : null}
      {data && data.items.length > 0 ? (
        <div className="m-pricing-grid">
          {data.items.map((item) => (
            <PricingCard key={item.id} listing={item} />
          ))}
        </div>
      ) : null}
    </Card>
  );
}
