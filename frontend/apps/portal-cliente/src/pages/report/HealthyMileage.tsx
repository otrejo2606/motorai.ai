import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  useHealthyMileage,
  type HealthyMileage,
  type HealthyMileageClass,
  type ReportMileageInconsistency,
  type ReportMileagePoint,
  type ReviewMileage,
} from '@motoria/api';
import { Badge, useFormat, type Tone } from '@motoria/ui';
import { appConfig } from '../../config';
import { HealthyMileageChart } from './HealthyMileageChart';
import './report.css';

const CLASS_TONE: Record<HealthyMileageClass, Tone | 'neutral'> = {
  SUSPICIOUSLY_LOW: 'warning',
  LOW: 'info',
  EXPECTED: 'success',
  HIGH: 'warning',
};

/** Frase de con qué se comparó: del grupo más específico (marca, modelo y año) a la estimación general. */
export function useComparedText() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  return (healthy: HealthyMileage, variant: 'compared' | 'short' = 'compared') => {
    const base = 'vehicleReport.mileage.' + variant + '.';
    const count = healthy.sampleSize;
    switch (healthy.basis) {
      case 'MODEL_YEAR':
        return t(base + 'MODEL_YEAR', {
          count,
          brand: healthy.comparedBrand ?? '',
          model: healthy.comparedModel ?? '',
          year: healthy.comparedModelYear ?? '',
        });
      case 'BODY_AGE':
        return healthy.comparedBodyType
          ? t(base + 'BODY_AGE', {
              count,
              body: t('specs.bodyType.' + healthy.comparedBodyType, { defaultValue: t('vehicleReport.mileage.bodyFallback') }),
              age: healthy.comparedAgeYears ?? 0,
            })
          : t(base + 'BODY_AGE_ANY', { count, age: healthy.comparedAgeYears ?? 0 });
      case 'SEGMENT':
        return t(base + 'SEGMENT', { count, segment: t('vehicleReport.mileage.segment.' + healthy.segment) });
      default:
        return t(base + 'CONFIGURED_AVERAGE', { count: format.number(count), min: healthy.minSample });
    }
  };
}

/** Fecha de la revisión como dd/mm/aaaa, tal como la imprime la tarjeta (sin pasar por husos horarios). */
function dayMonthYear(isoDate: string | null): string {
  const [year, month, day] = (isoDate ?? '').slice(0, 10).split('-');
  return year && month && day ? day + '/' + month + '/' + year : '';
}

const REVIEW_TONE: Record<ReviewMileage['status'], Tone | 'neutral'> = {
  NO_CARD: 'neutral',
  NO_DECLARED: 'neutral',
  CONSISTENT: 'success',
  DECLARED_BELOW_REVIEW: 'warning',
  UNUSUAL_INCREASE: 'info',
};

/**
 * Kilometraje declarado frente a la tarjeta de revisión técnica (DEKRA) que entregó el vendedor: siempre con su
 * fuente, y redactado como un dato por verificar. `seller` añade qué puede hacer el vendedor con su propio anuncio.
 */
export function ReviewMileageBlock({ review, seller = false }: { review: ReviewMileage; seller?: boolean }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const base = 'vehicleReport.mileage.review.';
  const km = (value: number | null) => (value === null ? '' : format.number(value));
  const flagged = review.status === 'DECLARED_BELOW_REVIEW' || review.previousHigher;
  return (
    <section className="m-hm-review" data-testid="review-mileage" aria-label={t(base + 'title')}>
      <h3>{t(base + 'title')}</h3>
      {review.status === 'NO_CARD' ? (
        <div className="m-report-empty">
          <p className="m-report-empty__title">{t(base + 'noData')}</p>
          {review.meta.reason ? <p>{t('vehicleReport.reason.' + review.meta.reason, { defaultValue: '' })}</p> : null}
        </div>
      ) : (
        <>
          <p className="m-hm-review__verdict">
            <Badge tone={REVIEW_TONE[review.status]}>{t(base + 'status.' + review.status)}</Badge>
            <Badge tone={review.confirmed ? 'info' : 'neutral'}>
              {review.confirmed ? t(base + 'confirmed') : t(base + 'unconfirmed.' + (review.readingSource ?? 'AI'))}
            </Badge>
          </p>
          <p>
            {t(base + 'detail.' + review.status + (review.inspectionDate || review.status === 'UNUSUAL_INCREASE' ? '' : '_NO_DATE'), {
              declared: km(review.declaredKm),
              review: km(review.reviewKm),
              date: dayMonthYear(review.inspectionDate),
              difference: km(review.differenceKm === null ? null : Math.abs(review.differenceKm)),
            })}
          </p>
          {review.previousHigher ? (
            <p>{t(base + 'previousHigher', { review: km(review.reviewKm), previous: km(review.previousKm) })}</p>
          ) : review.previousKm !== null ? (
            <p className="m-report-muted">{t(base + 'previous', { previous: km(review.previousKm) })}</p>
          ) : null}
          {flagged ? <p>{seller ? t(base + 'sellerAdvice') : t(base + 'advice')}</p> : null}
          {!review.confirmed ? <p className="m-report-muted">{t(base + 'unconfirmedNote')}</p> : null}
          <p className="m-report-muted">
            {review.status === 'UNUSUAL_INCREASE'
              ? t(base + 'assumption', { max: format.number(review.maxKmPerYear), tolerance: format.number(review.toleranceKm) })
              : t(base + 'toleranceNote', { tolerance: format.number(review.toleranceKm) })}
          </p>
        </>
      )}
      <p className="m-report-muted">{t(base + 'source')}</p>
    </section>
  );
}

/** Conclusión, cifras (este vehículo, típico, rango, km por año), con qué se comparó y la gráfica. */
export function HealthyMileageSummary({
  healthy,
  history,
  inconsistencies,
  seller = false,
}: {
  healthy: HealthyMileage;
  history?: ReportMileagePoint[];
  inconsistencies?: ReportMileageInconsistency[];
  /** Quien lee es el vendedor del anuncio: el aviso le dice qué puede corregir. */
  seller?: boolean;
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const compared = useComparedText();
  return (
    <div className="m-hm">
      {healthy.verify ? (
        // Con una inconsistencia abierta no se clasifica el kilometraje: primero hay que verificarlo.
        <div className="m-hm__verdict" data-testid="mileage-to-verify">
          <Badge tone="warning">{t('vehicleReport.mileage.verify.title')}</Badge>
          <p>
            {t('vehicleReport.mileage.verify.reason.' + healthy.verify)} {t('vehicleReport.mileage.verify.explain')}
          </p>
        </div>
      ) : healthy.classification ? (
        <div className="m-hm__verdict">
          <Badge tone={CLASS_TONE[healthy.classification]}>{t('vehicleReport.mileage.class.' + healthy.classification)}</Badge>
          <p>{t('vehicleReport.mileage.explain.' + healthy.classification)}</p>
        </div>
      ) : healthy.meta.reason ? (
        <p>{t('vehicleReport.reason.' + healthy.meta.reason)}</p>
      ) : null}
      <dl className="m-hm__figures">
        {healthy.km !== null ? (
          <div>
            <dt>{t('vehicleReport.mileage.figures.vehicle')}</dt>
            <dd>
              {t('vehicleReport.mileage.km', { km: format.number(healthy.km) })}
              {healthy.kmSource ? <span className="m-hm__note">{t('vehicleReport.mileage.kmSource.' + healthy.kmSource)}</span> : null}
            </dd>
          </div>
        ) : null}
        {healthy.median !== null ? (
          <div>
            <dt>{t('vehicleReport.mileage.figures.typical')}</dt>
            <dd>{t('vehicleReport.mileage.km', { km: format.number(healthy.median) })}</dd>
          </div>
        ) : null}
        {healthy.low !== null && healthy.high !== null ? (
          <div>
            <dt>{t('vehicleReport.mileage.figures.range')}</dt>
            <dd>
              {t('vehicleReport.mileage.figures.rangeValue', { low: format.number(healthy.low), high: format.number(healthy.high) })}
            </dd>
          </div>
        ) : null}
        {healthy.kmPerYear !== null ? (
          <div>
            <dt>{t('vehicleReport.mileage.figures.perYear')}</dt>
            <dd>{t('vehicleReport.mileage.figures.perYearValue', { km: format.number(healthy.kmPerYear) })}</dd>
          </div>
        ) : null}
      </dl>
      <p className="m-hm__compared">
        {compared(healthy)} {t('vehicleReport.mileage.onlyOwnData')}
      </p>
      {healthy.km === null ? (
        // Sin un kilometraje del vehículo la banda sola no dice nada de él: se explica en lugar de dibujarla.
        <p className="m-report-muted" data-testid="hm-no-vehicle">
          {t('vehicleReport.mileage.noVehicleKm')}
        </p>
      ) : (
        <HealthyMileageChart healthy={healthy} history={history} inconsistencies={inconsistencies} />
      )}
      {healthy.review ? <ReviewMileageBlock review={healthy.review} seller={seller} /> : null}
    </div>
  );
}

/**
 * Resumen junto al kilometraje de la página del anuncio: conclusión, kilometraje típico, km por año y con qué se
 * comparó, con enlace a la gráfica del informe. No se muestra si no hay conclusión o si la consulta falla.
 */
export function HealthyMileageChip({ listingId }: { listingId: string }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const compared = useComparedText();
  const query = useHealthyMileage(listingId);
  const healthy = query.data;
  if (!healthy) return null;
  if (healthy.verify) {
    return (
      <div className="m-hm-chip" data-testid="healthy-mileage-chip">
        <Badge tone="warning">{t('vehicleReport.mileage.verify.title')}</Badge>
        <span className="m-hm-chip__detail">{t('vehicleReport.mileage.verify.reason.' + healthy.verify)}</span>
        <span className="m-hm-chip__basis">
          <Link to={'/informe-motoria/anuncio/' + encodeURIComponent(listingId) + '#kilometraje'}>
            {t('vehicleReport.mileage.chip.verifyMore')}
          </Link>
        </span>
      </div>
    );
  }
  if (!healthy.classification) return null;
  return (
    <div className="m-hm-chip" data-testid="healthy-mileage-chip">
      <Badge tone={CLASS_TONE[healthy.classification]}>{t('vehicleReport.mileage.class.' + healthy.classification)}</Badge>
      <span className="m-hm-chip__detail">
        {healthy.median !== null && healthy.kmPerYear !== null
          ? t('vehicleReport.mileage.chip.detail', {
              median: format.number(healthy.median),
              perYear: format.number(healthy.kmPerYear),
            })
          : null}
      </span>
      <span className="m-hm-chip__basis">
        {compared(healthy, 'short')}
        {' · '}
        <Link to={'/informe-motoria/anuncio/' + encodeURIComponent(listingId) + '#kilometraje'}>
          {t('vehicleReport.mileage.chip.more')}
        </Link>
      </span>
    </div>
  );
}
