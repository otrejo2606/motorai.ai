import { useTranslation } from 'react-i18next';
import { useHealthyMileage } from '@motoria/api';
import { Alert, useFormat } from '@motoria/ui';
import { appConfig } from '../config';

/** Fecha de la revisión como dd/mm/aaaa, tal como la imprime la tarjeta (sin pasar por husos horarios). */
function dayMonthYear(isoDate: string | null): string {
  const [year, month, day] = (isoDate ?? '').slice(0, 10).split('-');
  return year && month && day ? day + '/' + month + '/' + year : '';
}

/**
 * Alerta para el analista en la revisión del anuncio: kilometraje declarado frente a la tarjeta de revisión técnica
 * (DEKRA) que entregó el vendedor, o una baja en el historial de Motoria. Es un dato por verificar: no suspende el
 * sello ni bloquea la publicación por sí sola; decide el analista. Sin nada que avisar no se muestra.
 */
export function ListingMileageCheck({ listingId }: { listingId: string }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const query = useHealthyMileage(listingId);
  const healthy = query.data;
  const review = healthy?.review ?? null;
  if (!healthy) return null;
  const base = 'vehicleReport.mileage.review.';
  const reviewFlag = review !== null && (review.status === 'DECLARED_BELOW_REVIEW' || review.status === 'UNUSUAL_INCREASE' || review.previousHigher);
  const historyFlag = healthy.verify === 'HISTORY_INCONSISTENCY';
  if (!reviewFlag && !historyFlag) return null;
  const km = (value: number | null) => (value === null ? '' : format.number(value));
  return (
    <Alert tone={review?.status === 'UNUSUAL_INCREASE' && !review.previousHigher && !historyFlag ? 'info' : 'warning'} title={t(base + 'staffTitle')}>
      <div data-testid="listing-mileage-check">
        {review && reviewFlag ? (
          <>
            {review.status !== 'CONSISTENT' && review.status !== 'NO_DECLARED' ? (
              <p>
                {t(base + 'detail.' + review.status + (review.inspectionDate || review.status === 'UNUSUAL_INCREASE' ? '' : '_NO_DATE'), {
                  declared: km(review.declaredKm),
                  review: km(review.reviewKm),
                  date: dayMonthYear(review.inspectionDate),
                  difference: km(review.differenceKm === null ? null : Math.abs(review.differenceKm)),
                })}
              </p>
            ) : null}
            {review.previousHigher ? (
              <p>{t(base + 'previousHigher', { review: km(review.reviewKm), previous: km(review.previousKm) })}</p>
            ) : null}
            <p>{review.confirmed ? t(base + 'confirmed') : t(base + 'unconfirmed.' + (review.readingSource ?? 'AI'))}</p>
          </>
        ) : null}
        {historyFlag ? <p>{t(base + 'staffHistory')}</p> : null}
        <p>{t(base + 'staffAdvice')}</p>
      </div>
    </Alert>
  );
}
