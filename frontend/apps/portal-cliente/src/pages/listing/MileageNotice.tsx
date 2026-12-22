import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useExplainMileage, useHealthyMileage, useListing, type HealthyMileage, type ListingMileageReview } from '@motoria/api';
import { Alert, Button, ErrorAlert, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';

/**
 * Qué debe ver el vendedor: una inconsistencia confirmada (la misma del chip «por verificar») o, antes de que el
 * analista confirme la tarjeta, que el número leído ya es menor que el declarado (para corregir a tiempo).
 */
export function sellerMileageFlag(healthy: HealthyMileage | null | undefined): 'BELOW' | 'ORDER' | 'HISTORY' | null {
  if (!healthy) return null;
  const review = healthy.review ?? null;
  if (healthy.verify === 'REVIEW_DECLARED_BELOW' || review?.status === 'DECLARED_BELOW_REVIEW') return 'BELOW';
  if (healthy.verify === 'REVIEW_ODOMETER_ORDER' || review?.previousHigher) return 'ORDER';
  if (healthy.verify === 'HISTORY_INCONSISTENCY') return 'HISTORY';
  return null;
}

const MIN_EXPLANATION = 10;

/**
 * Aviso al vendedor en «Mis anuncios» y en «Verificar y enviar»: kilometraje por verificar, con enlace para corregirlo
 * y un espacio para explicar la diferencia al analista. Sin nada que avisar no se muestra.
 */
export function MileageNotice({
  listingId,
  fixHref,
  review,
  compact = false,
}: {
  listingId: string;
  /** Dónde se corrige el kilometraje (paso de datos del asistente). */
  fixHref: string;
  /** Explicación y decisión ya guardadas (ListingDetail.mileageReview); en «Mis anuncios» no se conoce. */
  review?: ListingMileageReview | null;
  compact?: boolean;
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const healthy = useHealthyMileage(listingId);
  const explain = useExplainMileage();
  const [open, setOpen] = useState(false);
  const [text, setText] = useState('');
  const [sent, setSent] = useState<ListingMileageReview | null>(null);
  const flag = sellerMileageFlag(healthy.data);
  // En «Mis anuncios» el listado no trae la explicación: se pide la ficha solo si hay algo que avisar.
  const detail = useListing(flag && review === undefined ? listingId : undefined);
  if (!flag) return null;
  const card = healthy.data?.review ?? null;
  const current = sent ?? review ?? detail.data?.mileageReview ?? null;
  const closed = Boolean(current?.closedAt);
  const km = (value: number | null | undefined) => (value == null ? '' : format.number(value));
  const tooShort = text.trim().length < MIN_EXPLANATION;
  const fieldId = 'km-explicacion-' + listingId;
  return (
    <Alert tone={closed ? 'info' : 'warning'} title={t('ronda2.mileage.noticeTitle')}>
      <div data-testid="mileage-notice" data-flag={flag}>
        <p>
          {flag === 'BELOW'
            ? t('ronda2.mileage.noticeBelow', { declared: km(card?.declaredKm), review: km(card?.reviewKm) })
            : flag === 'ORDER'
              ? t('ronda2.mileage.noticeOrder')
              : t('ronda2.mileage.noticeHistory')}
        </p>
        {closed ? (
          <p>{current?.explanationStatus === 'ACCEPTED' ? t('ronda2.mileage.status.ACCEPTED') : t('ronda2.mileage.closed')}</p>
        ) : (
          <>
            {compact ? null : <p>{t('ronda2.mileage.noticeConsequence')}</p>}
            {card && !card.confirmed && flag !== 'HISTORY' ? <p>{t('ronda2.mileage.noticeUnconfirmed')}</p> : null}
            {current?.explanationStatus === 'PENDING' || current?.explanationStatus === 'REJECTED' ? (
              <p>
                <strong>
                  {t('ronda2.mileage.status.' + current.explanationStatus, {
                    date: current.explanationAt ? format.date(current.explanationAt) : '',
                  })}
                </strong>
              </p>
            ) : null}
          </>
        )}
        {current?.note ? <p>{t('ronda2.mileage.analystNote', { note: current.note })}</p> : null}
        {closed ? null : (
          <div className="m-actions">
            <Link className="m-btn m-btn--secondary" to={fixHref}>
              {t('ronda2.mileage.fix')}
            </Link>
            <Button variant="secondary" aria-expanded={open} aria-controls={fieldId + '-form'} onClick={() => setOpen((value) => !value)}>
              {t('ronda2.mileage.explainToggle')}
            </Button>
          </div>
        )}
        {open && !closed ? (
          <form
            id={fieldId + '-form'}
            onSubmit={(event) => {
              event.preventDefault();
              if (tooShort) return;
              explain.mutate(
                { listingId, explanation: text.trim() },
                {
                  onSuccess: (detail) => {
                    setSent(detail.mileageReview ?? null);
                    setOpen(false);
                    setText('');
                  },
                },
              );
            }}
          >
            <div className="m-field">
              <label className="m-field__label" htmlFor={fieldId}>
                {t('ronda2.mileage.explainLabel')}
              </label>
              <textarea
                id={fieldId}
                className="m-input m-textarea"
                rows={3}
                maxLength={1000}
                value={text}
                aria-describedby={fieldId + '-hint'}
                onChange={(event) => setText(event.target.value)}
              />
              <p className="m-field__hint" id={fieldId + '-hint'}>
                {t('ronda2.mileage.explainHint')}
              </p>
            </div>
            <ErrorAlert error={explain.error} />
            <Button type="submit" disabled={tooShort || explain.isPending}>
              {t('ronda2.mileage.explainSend')}
            </Button>
            {tooShort && text.length > 0 ? <p className="m-field__hint">{t('ronda2.mileage.explainTooShort')}</p> : null}
          </form>
        ) : null}
      </div>
    </Alert>
  );
}
