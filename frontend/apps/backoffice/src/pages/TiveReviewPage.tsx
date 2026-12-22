import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  TIVE_MEASUREMENT_KINDS,
  TIVE_RATINGS,
  useCheckTive,
  useConfirmTive,
  useRejectTive,
  useTiveFile,
  useTiveReview,
  type TiveData,
  type TiveDefect,
  type TiveMeasurementKind,
  type TivePreview,
  type TiveRating,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  ErrorAlert,
  Loading,
  PageTitle,
  SelectField,
  TextAreaField,
  TextField,
  TiveChecks,
  TiveSummary,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../config';

const TEXT_FIELDS = ['plate', 'vin', 'brand', 'style', 'model', 'resultText', 'serviceType', 'cardNumber', 'station'] as const;
const NUMBER_FIELDS = ['modelYear', 'previousOdometerKm', 'odometerKm'] as const;
const DATE_FIELDS = ['inspectionDate', 'reinspectionDeadline'] as const;

function textOrNull(value: string): string | null {
  const trimmed = value.trim();
  return trimmed === '' ? null : trimmed;
}

function numberOrNull(value: string): number | null {
  const digits = value.replace(/[^0-9]/g, '');
  return digits === '' ? null : Number(digits);
}

/**
 * Revision de una tarjeta TIVE (add-lectura-tive-dekra): la imagen o el PDF original a un lado y los datos leidos al
 * otro. El analista corrige, ve las validaciones al momento y confirma; solo lo confirmado cuenta para el anuncio, el
 * semaforo y el sello. Tambien puede rechazarla con una nota para el vendedor.
 */
export function TiveReviewPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const { cardId } = useParams();
  const review = useTiveReview(cardId);
  const file = useTiveFile(cardId);
  const check = useCheckTive();
  const confirm = useConfirmTive();
  const reject = useRejectTive();
  const ratingOptions = useEnumOptions(TIVE_RATINGS, 'tive.rating');
  const kindOptions = useEnumOptions(TIVE_MEASUREMENT_KINDS, 'tive.measurement');
  const [data, setData] = useState<TiveData | null>(null);
  const [checked, setChecked] = useState<TivePreview | null>(null);
  const [note, setNote] = useState('');

  useEffect(() => {
    if (review.data && data === null) setData(review.data.card.data);
  }, [review.data, data]);

  if (review.isLoading || !cardId) return <Loading />;
  if (review.error || !review.data) return <ErrorAlert error={review.error} />;
  const card = review.data.card;
  const expected = review.data.expected;
  const current = data ?? card.data;
  const editable = card.status === 'PENDING_REVIEW' || card.status === 'CONFIRMED';
  const shown = checked ?? { checks: card.checks, assessment: card.assessment };

  const update = (patch: Partial<TiveData>) => {
    setData({ ...current, ...patch });
    setChecked(null);
  };
  const updateDefect = (index: number, patch: Partial<TiveDefect>) =>
    update({ defects: current.defects.map((defect, i) => (i === index ? { ...defect, ...patch } : defect)) });

  const runCheck = async () => {
    try {
      setChecked(await check.mutateAsync({ id: card.id, data: current }));
    } catch {
      // El error queda en check.error.
    }
  };

  const expectedOf = (field: string): string | null => {
    if (!expected) return null;
    switch (field) {
      case 'plate':
        return expected.plate;
      case 'vin':
        return expected.vin;
      case 'brand':
        return expected.brand;
      case 'style':
        return expected.model;
      case 'modelYear':
        return expected.modelYear === null ? null : String(expected.modelYear);
      case 'odometerKm':
        return expected.declaredKm === null ? null : format.number(expected.declaredKm) + ' km';
      default:
        return null;
    }
  };

  const isImage = (file.data?.contentType ?? card.contentType ?? '').startsWith('image/');

  return (
    <>
      <PageTitle subtitle={t('tive.bo.reviewSubtitle')}>{t('tive.bo.reviewTitle')}</PageTitle>
      <p>
        <Link to="/tive-cards">{t('tive.bo.back')}</Link> ·{' '}
        <Link to={'/listings/' + encodeURIComponent(card.listingId)}>{t('tive.bo.openListing')}</Link> ·{' '}
        <Badge tone="neutral">{t('tive.status.' + card.status)}</Badge> <Badge tone={card.source === 'MANUAL' ? 'warning' : 'neutral'}>{t('tive.readSource.' + (card.source ?? 'RULES'))}</Badge>
      </p>
      {review.data.otherConfirmed ? <Alert tone="info">{t('tive.bo.otherConfirmed')}</Alert> : null}
      {card.reviewNote ? <Alert tone="info" title={t('tive.bo.noteTitle')}><p>{card.reviewNote}</p></Alert> : null}
      <div className="m-tive-review">
        <div className="m-tive-review__image">
          <Card>
            <h2>{t('tive.bo.original')}</h2>
            {file.isLoading ? <Loading /> : null}
            <ErrorAlert error={file.error} />
            {file.data ? (
              isImage ? (
                <img src={file.data.url} alt={t('tive.bo.originalAlt')} />
              ) : (
                <>
                  <iframe src={file.data.url} title={t('tive.bo.originalAlt')} />
                  <p>
                    <a href={file.data.url} target="_blank" rel="noreferrer">
                      {t('tive.bo.openFile')}
                    </a>
                  </p>
                </>
              )
            ) : null}
          </Card>
        </div>
        <div>
          <Card>
            <h2>{t('tive.bo.data')}</h2>
            <div className="m-tive-review__grid">
              {TEXT_FIELDS.map((field) => (
                <TextField
                  key={field}
                  label={t('tive.field.' + field)}
                  value={current[field] ?? ''}
                  disabled={!editable}
                  hint={expectedOf(field) ? t('tive.bo.expected', { value: expectedOf(field) }) : undefined}
                  onChange={(event) => update({ [field]: textOrNull(event.target.value) } as Partial<TiveData>)}
                />
              ))}
              {NUMBER_FIELDS.map((field) => (
                <TextField
                  key={field}
                  label={t('tive.field.' + field)}
                  inputMode="numeric"
                  value={current[field] === null ? '' : String(current[field])}
                  disabled={!editable}
                  hint={expectedOf(field) ? t('tive.bo.expected', { value: expectedOf(field) }) : undefined}
                  onChange={(event) => update({ [field]: numberOrNull(event.target.value) } as Partial<TiveData>)}
                />
              ))}
              {DATE_FIELDS.map((field) => (
                <TextField
                  key={field}
                  type="date"
                  label={t('tive.field.' + field)}
                  value={current[field] ?? ''}
                  disabled={!editable}
                  onChange={(event) => update({ [field]: textOrNull(event.target.value) } as Partial<TiveData>)}
                />
              ))}
              <TextField
                type="month"
                label={t('tive.field.validUntil')}
                value={current.validUntil ?? ''}
                disabled={!editable}
                onChange={(event) => update({ validUntil: textOrNull(event.target.value) })}
              />
            </div>

            <h3>{t('tive.defectsTitle')}</h3>
            {current.defects.map((defect, index) => (
              <div key={index} className="m-tive-review__defect">
                <TextField
                  label={t('tive.field.defectCode')}
                  value={defect.code ?? ''}
                  disabled={!editable}
                  onChange={(event) => updateDefect(index, { code: textOrNull(event.target.value) })}
                />
                <TextField
                  label={t('tive.field.defectGroup')}
                  value={defect.group ?? ''}
                  disabled={!editable}
                  onChange={(event) => updateDefect(index, { group: textOrNull(event.target.value) })}
                />
                <TextField
                  label={t('tive.field.defectDescription')}
                  value={defect.description ?? ''}
                  disabled={!editable}
                  onChange={(event) => updateDefect(index, { description: textOrNull(event.target.value) })}
                />
                <SelectField
                  label={t('tive.field.rating')}
                  options={ratingOptions}
                  placeholder={t('common.select')}
                  value={defect.rating ?? ''}
                  disabled={!editable}
                  onChange={(event) => updateDefect(index, { rating: (event.target.value || null) as TiveRating | null })}
                />
                <Button
                  variant="secondary"
                  disabled={!editable}
                  onClick={() => update({ defects: current.defects.filter((_, i) => i !== index) })}
                >
                  {t('tive.bo.remove')}
                </Button>
              </div>
            ))}
            <p>
              <Button
                variant="secondary"
                disabled={!editable}
                onClick={() => update({ defects: [...current.defects, { code: null, group: null, description: null, rating: null }] })}
              >
                {t('tive.bo.addDefect')}
              </Button>
            </p>

            <h3>{t('tive.measurementsTitle')}</h3>
            {current.measurements.map((measurement, index) => (
              <div key={index} className="m-tive-review__grid">
                <SelectField
                  label={t('tive.field.measurementKind')}
                  options={kindOptions}
                  value={measurement.kind}
                  disabled={!editable}
                  onChange={(event) =>
                    update({
                      measurements: current.measurements.map((item, i) =>
                        i === index ? { ...item, kind: event.target.value as TiveMeasurementKind } : item,
                      ),
                    })
                  }
                />
                <TextField
                  label={t('tive.field.measurementValue')}
                  value={measurement.value}
                  disabled={!editable}
                  onChange={(event) =>
                    update({
                      measurements: current.measurements.map((item, i) => (i === index ? { ...item, value: event.target.value } : item)),
                    })
                  }
                />
              </div>
            ))}
            {editable ? (
              <p>
                <Button variant="secondary" loading={check.isPending} onClick={() => void runCheck()}>
                  {t('tive.bo.check')}
                </Button>
              </p>
            ) : null}
            <ErrorAlert error={check.error} />
          </Card>

          <Card>
            <h2>{t('tive.checksTitle')}</h2>
            {checked ? null : data !== card.data && editable ? <p className="m-field__hint">{t('tive.bo.checkStale')}</p> : null}
            <TiveChecks checks={shown.checks} />
            <h2>{t('tive.bo.classification')}</h2>
            <TiveSummary data={checked?.data ?? current} assessment={shown.assessment} confirmed={card.confirmed} reviewedAt={card.reviewedAt} identity />
          </Card>

          {editable ? (
            <Card>
              <TextAreaField
                label={t('tive.bo.note')}
                maxLength={500}
                value={note}
                onChange={(event) => setNote(event.target.value)}
              />
              <div className="m-actions">
                <Button
                  loading={confirm.isPending}
                  disabled={confirm.isPending || reject.isPending}
                  onClick={() =>
                    void confirm
                      .mutateAsync({ id: card.id, data: current, note })
                      .then((result) => {
                        setData(result.card.data);
                        setChecked(null);
                      })
                      .catch(() => undefined)
                  }
                >
                  {t('tive.bo.confirm')}
                </Button>
                {card.status === 'PENDING_REVIEW' ? (
                  <Button
                    variant="secondary"
                    loading={reject.isPending}
                    disabled={note.trim() === '' || confirm.isPending || reject.isPending}
                    onClick={() => reject.mutate({ id: card.id, note: note.trim() })}
                  >
                    {t('tive.bo.reject')}
                  </Button>
                ) : null}
              </div>
              {confirm.isSuccess ? <Alert tone="success">{t('tive.bo.confirmed')}</Alert> : null}
              <ErrorAlert error={confirm.error} />
              <ErrorAlert error={reject.error} />
            </Card>
          ) : null}
        </div>
      </div>
    </>
  );
}
