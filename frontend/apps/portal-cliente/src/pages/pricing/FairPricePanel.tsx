import { useTranslation } from 'react-i18next';
import { useFairPrice, type FairPrice, type PriceFactor, type PricePosition } from '@motoria/api';
import { Badge, Card, Loading, useFormat, type Tone } from '@motoria/ui';
import { appConfig } from '../../config';
import './pricing.css';

const POSITION_TONE: Record<PricePosition, Tone | 'neutral'> = {
  BELOW: 'success',
  WITHIN: 'info',
  ABOVE: 'warning',
};

/** Texto de un factor con sus valores; el efecto con signo solo en los que mueven el precio. */
export function useFactorText() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  return (factor: PriceFactor) => {
    const text = t('pricing.factor.' + factor.code, {
      subject: format.number(factor.subjectValue),
      market: format.number(factor.marketValue),
      count: factor.count ?? 0,
    });
    if (factor.impact === null || factor.impact === 0) return text;
    const sign = factor.impact > 0 ? '+' : '';
    return text + ' (' + t('pricing.impact', { value: sign + format.percent(factor.impact) }) + ')';
  };
}

/** Resumen del precio justo: rango, posicion, confianza siempre visible y, si se pide, los factores. */
export function FairPriceSummary({ fairPrice, showFactors }: { fairPrice: FairPrice; showFactors: boolean }) {
  const { t } = useTranslation();
  const format = useFormat(fairPrice.currency ?? appConfig.currency);
  const factorText = useFactorText();
  const hasRange = fairPrice.low !== null && fairPrice.high !== null;
  const confidence = t('pricing.fairPrice.confidence', {
    level: t('pricing.confidenceLevel.' + fairPrice.confidenceLevel),
    value: format.percent(fairPrice.confidence),
  });
  return (
    <div className="m-fair-price">
      {hasRange ? (
        <p className="m-fair-price__range">
          {t('pricing.fairPrice.range', {
            low: format.price(fairPrice.low, fairPrice.currency),
            high: format.price(fairPrice.high, fairPrice.currency),
          })}
        </p>
      ) : null}
      {hasRange && fairPrice.position ? (
        <p>
          <Badge tone={POSITION_TONE[fairPrice.position]}>{t('pricing.position.' + fairPrice.position)}</Badge>
        </p>
      ) : null}
      <p className="m-fair-price__confidence">{confidence}</p>
      <p>{t('pricing.estimateStatus.' + fairPrice.status, { min: fairPrice.minComparables })}</p>
      {showFactors ? (
        <>
          {hasRange && fairPrice.center !== null ? (
            <p>{t('pricing.fairPrice.center', { center: format.price(fairPrice.center, fairPrice.currency) })}</p>
          ) : null}
          {hasRange && fairPrice.deviation !== null ? (
            <p>
              {t('pricing.fairPrice.deviation', {
                value: (fairPrice.deviation > 0 ? '+' : '') + format.percent(fairPrice.deviation),
              })}
            </p>
          ) : null}
          <p>
            {t('pricing.fairPrice.basis', {
              own: fairPrice.ownComparables,
              sold: fairPrice.soldComparables,
              refs: fairPrice.referenceCount,
            })}
          </p>
          {fairPrice.referenceSources && fairPrice.referenceSources.length > 0 ? (
            <p>{t('pricing.fairPrice.sources', { sources: fairPrice.referenceSources.join(', ') })}</p>
          ) : fairPrice.ownComparables > 0 ? (
            <p>{t('pricing.fairPrice.sourcesOnlyOwn')}</p>
          ) : null}
          {fairPrice.soldComparables > 0 ? <p className="m-text-muted">{t('pricing.fairPrice.soldNote')}</p> : null}
          {fairPrice.referenceCount > 0 ? (
            <p className="m-text-muted">
              {t('pricing.fairPrice.referenceNote', { weight: format.percent(fairPrice.referenceWeight) })}
            </p>
          ) : null}
          {fairPrice.factors.length > 0 ? (
            <>
              <h3 className="m-fair-price__factors-title">{t('pricing.fairPrice.factorsTitle')}</h3>
              <ul className="m-fair-price__factors">
                {fairPrice.factors.map((factor) => (
                  <li key={factor.code}>{factorText(factor)}</li>
                ))}
              </ul>
            </>
          ) : null}
          <p className="m-text-muted">
            {t('pricing.fairPrice.disclaimer')} {t('pricing.fairPrice.computedAt', { date: format.dateTime(fairPrice.computedAt) })}
          </p>
        </>
      ) : null}
    </div>
  );
}

/** Bloque del detalle del anuncio (solo anuncios publicados). */
export function FairPricePanel({ listingId }: { listingId: string }) {
  const { t } = useTranslation();
  const fairPrice = useFairPrice(listingId);
  return (
    <Card title={t('pricing.fairPrice.title')}>
      <div aria-live="polite" aria-busy={fairPrice.isLoading}>
        {fairPrice.isLoading ? <Loading /> : null}
        {fairPrice.error ? <p>{t('pricing.fairPrice.unavailable')}</p> : null}
        {fairPrice.data ? <FairPriceSummary fairPrice={fairPrice.data} showFactors /> : null}
      </div>
    </Card>
  );
}
