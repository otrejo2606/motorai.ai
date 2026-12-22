import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  useHealthyMileage,
  type HealthyMileage,
  type HealthyMileageClass,
  type ReportMileageInconsistency,
  type ReportMileagePoint,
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

/** Conclusión, cifras (este vehículo, típico, rango, km por año), con qué se comparó y la gráfica. */
export function HealthyMileageSummary({
  healthy,
  history,
  inconsistencies,
}: {
  healthy: HealthyMileage;
  history?: ReportMileagePoint[];
  inconsistencies?: ReportMileageInconsistency[];
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const compared = useComparedText();
  return (
    <div className="m-hm">
      {healthy.classification ? (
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
      <HealthyMileageChart healthy={healthy} history={history} inconsistencies={inconsistencies} />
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
  if (!healthy || !healthy.classification) return null;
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
