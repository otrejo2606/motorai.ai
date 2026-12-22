import { useTranslation } from 'react-i18next';
import { useFairPrice, type FairPrice, type PriceFactor, type PricePosition } from '@motoria/api';
import { Badge, Card, Loading, useFormat, type Tone } from '@motoria/ui';
import { appConfig } from '../../config';
import { MarketScatterPanel, PricePositionBar } from '../report/PriceComparison';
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

/** Hay rango para mostrar (con la confianza que sea). */
export function hasFairRange(fairPrice: Pick<FairPrice, 'low' | 'high'>): boolean {
  return fairPrice.low !== null && fairPrice.high !== null;
}

/** Confianza baja: el rango se presenta solo como «estimación preliminar». */
export function isPreliminary(fairPrice: Pick<FairPrice, 'confidenceLevel' | 'status'>): boolean {
  return fairPrice.confidenceLevel === 'LOW' || fairPrice.status === 'LOW_CONFIDENCE';
}

/** Resumen del precio justo: rango, posicion, confianza siempre visible y, si se pide, los factores. */
export function FairPriceSummary({
  fairPrice,
  showFactors,
  price,
}: {
  fairPrice: FairPrice;
  showFactors: boolean;
  /** Precio del anuncio: con él se dibuja la barra de posición (add-informe-vehiculo). */
  price?: number | null;
}) {
  const { t } = useTranslation();
  const format = useFormat(fairPrice.currency ?? appConfig.currency);
  const factorText = useFactorText();
  const hasRange = fairPrice.low !== null && fairPrice.high !== null;
  // Sin rango no hay nada que mostrar; con confianza baja, solo el rango como «estimación preliminar» (sin «Confianza
  // 0 %» ni «0 comparables», que no le dicen nada al comprador).
  if (!hasRange) return null;
  if (isPreliminary(fairPrice)) {
    return (
      <div className="m-fair-price m-fair-price--preliminary" data-testid="fair-price-preliminary">
        <p className="m-fair-price__range">
          <span className="m-fair-price__tag">{t('ronda2.fair.preliminaryTitle')}</span>{' '}
          {t('ronda2.fair.preliminaryRange', {
            low: format.price(fairPrice.low, fairPrice.currency),
            high: format.price(fairPrice.high, fairPrice.currency),
          })}
        </p>
        <p className="m-text-muted">{t('ronda2.fair.preliminaryNote')}</p>
      </div>
    );
  }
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
      {hasRange && price !== undefined && price !== null ? (
        <PricePositionBar
          data={{
            price,
            low: fairPrice.low,
            high: fairPrice.high,
            currency: fairPrice.currency,
            position: fairPrice.position,
            confidenceLevel: fairPrice.confidenceLevel,
            comparables: fairPrice.ownComparables + fairPrice.soldComparables + fairPrice.referenceCount,
          }}
        />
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
          {/* Las referencias de mercado nunca se cuentan como anuncios de Motoria ni se nombra su fuente. */}
          <p data-testid="fair-price-basis">
            {fairPrice.ownComparables + fairPrice.soldComparables === 0 && fairPrice.referenceCount > 0
              ? t('pricing.fairPrice.basisReferenceOnly')
              : fairPrice.referenceCount > 0
                ? t('pricing.fairPrice.basis', {
                    own: fairPrice.ownComparables,
                    sold: fairPrice.soldComparables,
                    refs: fairPrice.referenceCount,
                  })
                : t('pricing.fairPrice.basisOwnOnly', { own: fairPrice.ownComparables, sold: fairPrice.soldComparables })}
          </p>
          {fairPrice.referenceCount > 0 ? (
            <p data-testid="fair-price-method">{t('pricing.fairPrice.method')}</p>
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

/** Bloque del detalle del anuncio (solo anuncios publicados). Sin datos de precio justo, queda solo la comparación. */
export function FairPricePanel({ listingId, price }: { listingId: string; price?: number | null }) {
  const { t } = useTranslation();
  const fairPrice = useFairPrice(listingId);
  const showFair = fairPrice.data ? hasFairRange(fairPrice.data) : false;
  return (
    <Card title={showFair || fairPrice.isLoading ? t('pricing.fairPrice.title') : t('ronda2.fair.compareTitle')}>
      <div aria-live="polite" aria-busy={fairPrice.isLoading}>
        {fairPrice.isLoading ? <Loading /> : null}
        {fairPrice.data && showFair ? <FairPriceSummary fairPrice={fairPrice.data} showFactors price={price} /> : null}
      </div>
      {/* add-informe-vehiculo: «Comparación de precios», este vehículo frente a los demás publicados del mismo modelo. */}
      <div className={showFair ? 'm-fair-price__compare' : undefined}>
        {showFair ? <h3 className="m-fair-price__factors-title">{t('vehicleReport.price.title')}</h3> : null}
        <MarketScatterPanel listingId={listingId} />
      </div>
    </Card>
  );
}
