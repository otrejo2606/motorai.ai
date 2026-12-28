import { useTranslation } from 'react-i18next';
import { hasRecentPriceDrop, type ListingSummary } from '@motoria/api';
import { useFormat } from '@motoria/ui';
import { appConfig } from '../config';
import '../pages/market/market.css';

/** Rotulo «Bajó de precio» con el precio anterior tachado; solo 14 dias desde la baja (design D3). */
export function PriceDropBadge({
  listing,
}: {
  listing: Pick<ListingSummary, 'price' | 'previousPrice' | 'priceDroppedAt' | 'currency'>;
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  if (!hasRecentPriceDrop(listing) || typeof listing.previousPrice !== 'number') return null;
  const previous = format.price(listing.previousPrice, listing.currency);
  return (
    <span className="m-price-drop">
      <span className="m-price-drop__label">{t('market.priceDrop.badge')}</span>{' '}
      <span className="m-visually-hidden">{t('market.priceDrop.previous', { price: previous })}</span>
      <s className="m-price-drop__old" aria-hidden="true">
        {previous}
      </s>
    </span>
  );
}
