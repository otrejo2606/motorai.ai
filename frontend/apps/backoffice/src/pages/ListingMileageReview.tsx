import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { mileageNeedsReview, useHealthyMileage, useReviewMileage, type ListingDetail, type MileageReviewDecision } from '@motoria/api';
import { Badge, Button, Card, ErrorAlert, useFormat } from '@motoria/ui';
import { appConfig } from '../config';

/**
 * Decisión del analista sobre un kilometraje por verificar: lee la explicación del vendedor y la acepta, la rechaza o
 * cierra la inconsistencia con una nota. Mientras siga abierta el anuncio no recibe el sello de confianza. Se muestra
 * si hay una inconsistencia confirmada, una explicación del vendedor o un cierre anterior.
 */
export function ListingMileageReview({ listing }: { listing: ListingDetail }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const healthy = useHealthyMileage(listing.id);
  const decide = useReviewMileage();
  const [note, setNote] = useState('');
  const [noteMissing, setNoteMissing] = useState(false);
  const review = listing.mileageReview ?? null;
  const flagged =
    mileageNeedsReview(healthy.data) || Boolean(listing.trustSeal?.suspensionReasons?.includes('MILEAGE_INCONSISTENCY'));
  if (!flagged && !review) return null;
  const closed = Boolean(review?.closedAt);
  const base = 'ronda2.mileage.staff.';
  const send = (decision: MileageReviewDecision) => {
    const text = note.trim();
    if (decision === 'CLOSE' && !text) {
      setNoteMissing(true);
      return;
    }
    setNoteMissing(false);
    decide.mutate({ listingId: listing.id, decision, note: text || null }, { onSuccess: () => setNote('') });
  };
  const fieldId = 'km-nota-' + listing.id;
  return (
    <Card title={t(base + 'title')}>
      <div data-testid="listing-mileage-review">
        <p>
          <Badge tone={closed ? 'success' : 'warning'}>
            {closed ? t(base + 'closed', { date: format.date(review?.closedAt ?? '') }) : t(base + 'open')}
          </Badge>
        </p>
        <h3>{t(base + 'explanationTitle')}</h3>
        {review?.explanation ? (
          <>
            <p className="m-pre" data-testid="mileage-explanation">
              {review.explanation}
            </p>
            <p className="m-text-muted">
              {review.explanationAt ? t(base + 'explanationAt', { date: format.dateTime(review.explanationAt) }) + ' · ' : ''}
              {review.explanationStatus ? t(base + 'explanationStatus.' + review.explanationStatus) : ''}
            </p>
          </>
        ) : (
          <p className="m-text-muted">{t(base + 'noExplanation')}</p>
        )}
        {review?.note ? <p>{t('ronda2.mileage.analystNote', { note: review.note })}</p> : null}
        <div className="m-field">
          <label className="m-field__label" htmlFor={fieldId}>
            {t(base + 'note')}
          </label>
          <textarea
            id={fieldId}
            className="m-input m-textarea"
            rows={2}
            maxLength={500}
            value={note}
            aria-describedby={fieldId + '-hint'}
            aria-invalid={noteMissing || undefined}
            onChange={(event) => setNote(event.target.value)}
          />
          <p className="m-field__hint" id={fieldId + '-hint'}>
            {t(base + 'noteHint')}
          </p>
          {noteMissing ? (
            <p className="m-field__error" role="alert">
              {t(base + 'noteRequired')}
            </p>
          ) : null}
        </div>
        <ErrorAlert error={decide.error} />
        <div className="m-actions">
          {review?.explanation && review.explanationStatus !== 'ACCEPTED' ? (
            <Button loading={decide.isPending} onClick={() => send('ACCEPT_EXPLANATION')}>
              {t(base + 'accept')}
            </Button>
          ) : null}
          {review?.explanation && review.explanationStatus !== 'REJECTED' ? (
            <Button variant="secondary" loading={decide.isPending} onClick={() => send('REJECT_EXPLANATION')}>
              {t(base + 'reject')}
            </Button>
          ) : null}
          {!closed ? (
            <Button variant="secondary" loading={decide.isPending} onClick={() => send('CLOSE')}>
              {t(base + 'close')}
            </Button>
          ) : null}
        </div>
        {review?.explanation && review.explanationStatus !== 'ACCEPTED' ? (
          <p className="m-field__hint">{t(base + 'publicEffect')}</p>
        ) : null}
      </div>
    </Card>
  );
}
