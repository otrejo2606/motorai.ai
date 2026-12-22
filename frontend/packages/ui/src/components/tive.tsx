import { useTranslation } from 'react-i18next';
import {
  formatTiveMonth,
  sortTiveDefects,
  tiveCheckTone,
  tiveOutcomeTone,
  tiveRatingTone,
  type TiveAssessment,
  type TiveCard,
  type TiveCheck,
  type TiveData,
  type TiveOutcome,
  type TiveRating,
} from '@motoria/api';
import { useFormat } from '../format';
import { Badge } from './feedback';

// Tarjeta TIVE de DEKRA (add-lectura-tive-dekra): resultado, vigencia, defectos con su calificacion (leve ambar, grave
// y muy grave rojo), mediciones y la fuente. Solo el nombre de la fuente: nunca logos de DEKRA, MOPT ni COSEVI.

export function TiveRatingBadge({ rating }: { rating: TiveRating | null | undefined }) {
  const { t } = useTranslation();
  return <Badge tone={tiveRatingTone(rating)}>{rating ? t('tive.rating.' + rating) : t('tive.rating.none')}</Badge>;
}

export function TiveOutcomeBadge({ outcome }: { outcome: TiveOutcome | null | undefined }) {
  const { t } = useTranslation();
  if (!outcome) return null;
  return <Badge tone={tiveOutcomeTone(outcome)}>{t('tive.outcome.' + outcome)}</Badge>;
}

/** Texto de una validacion en el idioma activo; si falta la traduccion, el mensaje del servidor. */
export function useTiveCheckText() {
  const { t, i18n } = useTranslation();
  const format = useFormat('CRC');
  const locale = i18n.language === 'en' ? 'en-US' : 'es-CR';
  return (check: TiveCheck): string => {
    const params = check.params.filter((value) => value !== '');
    const values: Record<string, string> = {};
    params.forEach((value, index) => {
      let shown = value;
      if (/^\d{4}-\d{2}-\d{2}$/.test(value)) shown = format.date(value);
      else if (/^\d{4}-\d{2}$/.test(value)) shown = formatTiveMonth(value, locale);
      else if (check.code.startsWith('ODOMETER') && /^\d+$/.test(value)) shown = format.number(Number(value));
      values['p' + index] = shown;
    });
    const key = 'tive.check.' + check.code + '.' + check.level + '_' + params.length;
    return i18n.exists(key) ? t(key, values) : check.message;
  };
}

export function TiveChecks({ checks, onlyProblems = false }: { checks: TiveCheck[]; onlyProblems?: boolean }) {
  const { t } = useTranslation();
  const text = useTiveCheckText();
  const shown = onlyProblems ? checks.filter((check) => check.level !== 'OK') : checks;
  if (shown.length === 0) return onlyProblems ? <p className="m-tive__ok">{t('tive.checksAllOk')}</p> : null;
  const order = { ERROR: 0, ALERT: 1, OK: 2 } as const;
  return (
    <ul className="m-tive__checks">
      {[...shown]
        .sort((a, b) => order[a.level] - order[b.level])
        .map((check) => (
          <li key={check.code + check.level + check.params.join()} className={'m-tive__check m-tive__check--' + check.level}>
            <Badge tone={tiveCheckTone(check.level)}>{t('tive.checkLevel.' + check.level)}</Badge> <span>{text(check)}</span>
          </li>
        ))}
    </ul>
  );
}

/**
 * Resumen de la tarjeta: resultado global, fechas, odometro, aviso de reinspeccion (grave) o de suspension del sello
 * (muy grave), defectos del mas grave al mas leve y mediciones. {@code identity} muestra placa y VIN (vendedor,
 * taller y backoffice; nunca el publico).
 */
export function TiveSummary({
  data,
  assessment,
  confirmed,
  reviewedAt,
  identity = false,
}: {
  data: TiveData;
  assessment: TiveAssessment;
  confirmed: boolean;
  reviewedAt?: string | null;
  identity?: boolean;
}) {
  const { t, i18n } = useTranslation();
  const format = useFormat('CRC');
  const locale = i18n.language === 'en' ? 'en-US' : 'es-CR';
  const defects = sortTiveDefects(assessment.defects);
  return (
    <div className="m-tive">
      <p className="m-tive__head">
        <TiveOutcomeBadge outcome={assessment.outcome} />
        {data.resultText ? <span className="m-tive__result">«{data.resultText}»</span> : null}
        {confirmed ? <Badge tone="success">{t('tive.verifiedBadge')}</Badge> : <Badge tone="neutral">{t('tive.unverifiedBadge')}</Badge>}
      </p>
      {assessment.requiresReinspection ? (
        <p className="m-tive__notice m-tive__notice--error" role="status">
          {assessment.reinspectionDeadline
            ? t('tive.reinspectionBy', { date: format.date(assessment.reinspectionDeadline) })
            : t('tive.reinspection')}
        </p>
      ) : null}
      {assessment.suspendsSeal ? (
        <p className="m-tive__notice m-tive__notice--error" role="status">
          {t('tive.sealSuspended')}
        </p>
      ) : null}
      <dl className="m-tive__facts">
        {identity && data.plate ? (
          <div>
            <dt>{t('tive.field.plate')}</dt>
            <dd>{data.plate}</dd>
          </div>
        ) : null}
        {identity && data.vin ? (
          <div>
            <dt>{t('tive.field.vin')}</dt>
            <dd>{data.vin}</dd>
          </div>
        ) : null}
        <div>
          <dt>{t('tive.field.inspectionDate')}</dt>
          <dd>{data.inspectionDate ? format.date(data.inspectionDate) : '-'}</dd>
        </div>
        <div>
          <dt>{t('tive.field.validUntil')}</dt>
          <dd>
            {formatTiveMonth(data.validUntil, locale)}
            {data.validUntil && !assessment.valid ? ' ' + t('tive.expired') : ''}
          </dd>
        </div>
        {data.odometerKm !== null ? (
          <div>
            <dt>{t('tive.field.odometerKm')}</dt>
            <dd>{format.number(data.odometerKm)} km</dd>
          </div>
        ) : null}
        {data.serviceType ? (
          <div>
            <dt>{t('tive.field.serviceType')}</dt>
            <dd>{data.serviceType}</dd>
          </div>
        ) : null}
      </dl>
      <h4 className="m-tive__subtitle">{t('tive.defectsTitle')}</h4>
      {defects.length === 0 ? (
        <p>{t('tive.noDefects')}</p>
      ) : (
        <ul className="m-tive__defects">
          {defects.map((defect, index) => (
            <li key={index} className={'m-tive__defect m-tive__defect--' + tiveRatingTone(defect.rating)}>
              <TiveRatingBadge rating={defect.rating} />{' '}
              <span>
                {[defect.code, defect.group, defect.description].filter(Boolean).join(' · ')}
              </span>
            </li>
          ))}
        </ul>
      )}
      {data.measurements.length > 0 ? (
        <>
          <h4 className="m-tive__subtitle">{t('tive.measurementsTitle')}</h4>
          <ul className="m-tive__measurements">
            {data.measurements.map((measurement, index) => (
              <li key={index}>
                <strong>{t('tive.measurement.' + measurement.kind)}:</strong> {measurement.value}
              </li>
            ))}
          </ul>
        </>
      ) : null}
      <p className="m-tive__source">
        {t('tive.source')}
        {confirmed && reviewedAt ? ' · ' + t('tive.verifiedOn', { date: format.date(reviewedAt) }) : ''}
      </p>
    </div>
  );
}

/** Tarjeta guardada (vendedor, ficha, taller). */
export function TiveCardView({ card, identity = false }: { card: TiveCard; identity?: boolean }) {
  return (
    <TiveSummary
      data={card.data}
      assessment={card.assessment}
      confirmed={card.confirmed}
      reviewedAt={card.reviewedAt}
      identity={identity}
    />
  );
}
