import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  DAMAGE_SEVERITIES,
  DAMAGE_TYPES,
  INSPECTION_LEVELS,
  VEHICLE_PANELS,
  useAddFinding,
  useApproveInspection,
  useCorrectReadings,
  useDownloadObdReportPdf,
  useObdReportFile,
  useInspectionReview,
  useReanalyzeInspection,
  useRejectInspection,
  useResolveAlert,
  useReviewFinding,
  useRevokeCertification,
  type DamageSeverity,
  type DamageType,
  type InspectionLevel,
  type MatchResult,
  type VehiclePanel,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  ComboboxField,
  ErrorAlert,
  Loading,
  ObdCodesTable,
  PageTitle,
  SelectField,
  TextAreaField,
  TextField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../config';
import { PrivateImage } from '../components/PrivateImage';
import { RejectForm } from '../components/RejectForm';
import { useReasonLabel } from './reasons';

const LEVEL_RANK: Record<InspectionLevel, number> = {
  NOT_CERTIFIED: 0,
  AI_INSPECTED: 1,
  PARTNER_INSPECTED: 2,
  MOTORIA_CERTIFIED: 3,
};

/**
 * Revision de una inspeccion por el analista (F2 design D1 paso 5): fotos, lecturas, danos, alertas, lista mecanica y
 * decision con un nivel no mayor que el maximo de las reglas.
 */
export function InspectionReviewPage() {
  const { inspectionId } = useParams();
  const { t, i18n } = useTranslation();
  const auth = useAuth();
  const format = useFormat(appConfig.currency);
  const reasonLabel = useReasonLabel();
  // El detalle de una alerta es una toma del protocolo (fotos) o un codigo de error (fallo del modelo).
  const detailLabel = (detail: string): string => {
    if (i18n.exists('photoProtocol.slots.' + detail + '.label')) return t('photoProtocol.slots.' + detail + '.label');
    if (i18n.exists('errors.' + detail)) return t('errors.' + detail);
    return detail;
  };
  const review = useInspectionReview(inspectionId);
  const correct = useCorrectReadings();
  const addFinding = useAddFinding();
  const reviewFinding = useReviewFinding();
  const resolveAlert = useResolveAlert();
  const approve = useApproveInspection();
  const reject = useRejectInspection();
  const reanalyze = useReanalyzeInspection();
  const revoke = useRevokeCertification();
  const obdPdf = useDownloadObdReportPdf();
  const obdFile = useObdReportFile();
  const panelOptions = useEnumOptions(VEHICLE_PANELS, 'panel');
  const typeOptions = useEnumOptions(DAMAGE_TYPES, 'damageType');
  const severityOptions = useEnumOptions(DAMAGE_SEVERITIES, 'damageSeverity');
  const levelOptions = useEnumOptions(
    INSPECTION_LEVELS.filter((level) => level !== 'NOT_CERTIFIED'),
    'inspectionLevel',
  );
  const [readings, setReadings] = useState({ odometerKm: '', vin: '', plate: '', color: '' });
  const [finding, setFinding] = useState<{ panel: VehiclePanel; damageType: DamageType; severity: DamageSeverity; notes: string }>(
    { panel: 'FRONT_BUMPER', damageType: 'SCRATCH', severity: 'MINOR', notes: '' },
  );
  const [notes, setNotes] = useState<Record<string, string>>({});
  const [level, setLevel] = useState<InspectionLevel | ''>('');
  const [decisionNotes, setDecisionNotes] = useState('');
  const [revokeReason, setRevokeReason] = useState('');

  if (review.isLoading) return <Loading />;
  if (!review.data) return <ErrorAlert error={review.error} />;
  const data = review.data;
  const id = data.inspection.id;
  const inReview = data.inspection.status === 'IN_REVIEW';
  const subject = auth.user?.profile.sub;
  const selfReview = subject !== undefined && (subject === data.sellerId || subject === data.checkedInBy);
  const maxRank = data.maxLevel ? LEVEL_RANK[data.maxLevel] : 0;
  const allowedLevels = levelOptions.filter((option) => LEVEL_RANK[option.value as InspectionLevel] <= maxRank);
  const match = (value: MatchResult | null) => (value ? t('matchResult.' + value) : '-');
  const vehicle = [data.brand, data.model, data.year].filter(Boolean).join(' ');

  const saveReadings = () => {
    correct.mutate({
      inspectionId: id,
      body: {
        odometerKm: readings.odometerKm.trim() ? Number(readings.odometerKm) : undefined,
        vin: readings.vin.trim() || undefined,
        plate: readings.plate.trim() || undefined,
        color: readings.color.trim() ? readings.color.trim().toUpperCase() : undefined,
      },
    });
  };

  return (
    <>
      <p>
        <Link to="/inspections">{t('backoffice.back')}</Link>
      </p>
      <PageTitle subtitle={t('backoffice.inspectionReview.vehicle', { vehicle: vehicle || '-' })}>
        {t('backoffice.inspectionReview.title', { plate: data.inspection.plate })}
      </PageTitle>
      <p>
        <Badge tone="info">{t('inspectionStatus.' + data.inspection.status)}</Badge>{' '}
        <Badge tone="neutral">{t('inspectionMode.' + data.inspection.mode)}</Badge>
      </p>
      {selfReview ? <Alert tone="warning" title={t('backoffice.inspectionReview.selfReview')} /> : null}
      <ErrorAlert
        error={
          correct.error ?? addFinding.error ?? reviewFinding.error ?? resolveAlert.error ?? approve.error ?? reject.error
            ?? reanalyze.error ?? revoke.error
        }
      />

      <div className="m-grid">
        <Card title={t('backoffice.inspectionReview.aiTitle')}>
          {data.ai.analyzedAt ? (
            <>
              <p>
                {t('backoffice.inspectionReview.ai', {
                  provider: data.ai.provider ?? '-',
                  model: data.ai.model ?? '-',
                  prompt: data.ai.promptVersion ?? '-',
                })}
              </p>
              <p>
                {t('backoffice.inspections.confidence')}: {format.percent(data.ai.confidence)} ·{' '}
                {format.dateTime(data.ai.analyzedAt)}
              </p>
            </>
          ) : (
            <p>{t('backoffice.inspectionReview.noAi')}</p>
          )}
        </Card>
        <Card title={t('backoffice.inspectionReview.levelsTitle')}>
          <p>
            {t('backoffice.inspectionReview.proposed', {
              level: data.proposedLevel ? t('inspectionLevel.' + data.proposedLevel) : '-',
            })}
          </p>
          <p>
            {t('backoffice.inspectionReview.maximum', {
              level: data.maxLevel ? t('inspectionLevel.' + data.maxLevel) : '-',
            })}
          </p>
          <h3>{t('backoffice.inspectionReview.reasons')}</h3>
          <ul>
            {data.reviewReasons.map((reason) => (
              <li key={reason}>{reasonLabel(reason)}</li>
            ))}
          </ul>
        </Card>
      </div>

      <Card title={t('backoffice.inspectionReview.photosTitle')}>
        <div className="m-grid">
          {data.photos.map((photo) => (
            <figure key={photo.slot} className="m-card">
              {photo.publicUrl ? (
                <img className="m-photo" src={photo.publicUrl} alt={t('photoProtocol.slots.' + photo.slot + '.label')} />
              ) : (
                <PrivateImage mediaId={photo.mediaId} alt={t('photoProtocol.slots.' + photo.slot + '.label')} />
              )}
              <figcaption>
                {t('photoProtocol.slots.' + photo.slot + '.label')}
                {photo.status === 'REJECTED' ? (
                  <>
                    {' '}
                    <Badge tone="error">
                      {t('backoffice.inspectionReview.photoRejected', { reason: reasonLabel(photo.rejectionReason ?? '') })}
                    </Badge>
                  </>
                ) : null}
                {photo.similarityDistance !== null ? (
                  <p>{t('backoffice.inspectionReview.similar', { distance: photo.similarityDistance })}</p>
                ) : null}
                {photo.outsideGeofence ? (
                  <p>{t('backoffice.inspectionReview.outside', { meters: photo.distanceMeters ?? 0 })}</p>
                ) : null}
              </figcaption>
            </figure>
          ))}
        </div>
      </Card>

      <Card title={t('backoffice.inspectionReview.readingsTitle')}>
        <div className="m-table-wrap">
          <table className="m-table">
            <thead>
              <tr>
                <th scope="col">{t('backoffice.columns.field')}</th>
                <th scope="col">{t('backoffice.inspectionReview.observed')}</th>
                <th scope="col">{t('backoffice.inspectionReview.registry')}</th>
                <th scope="col">{t('backoffice.inspectionReview.result')}</th>
              </tr>
            </thead>
            <tbody>
              <tr>
                <td>{t('backoffice.inspectionReview.odometer')}</td>
                <td>
                  {data.readings.odometerKm !== null
                    ? t('report.odometerValue', { value: format.number(data.readings.odometerKm) })
                    : '-'}{' '}
                  {format.percent(data.readings.odometerConfidence)}
                </td>
                <td>
                  {data.readings.declaredMileage !== null
                    ? t('backoffice.inspectionReview.declared', { value: format.number(data.readings.declaredMileage) })
                    : ''}
                  {data.readings.priorConfirmedMaxKm !== null ? (
                    <p>{t('backoffice.inspectionReview.priorConfirmed', { value: format.number(data.readings.priorConfirmedMaxKm) })}</p>
                  ) : null}
                  {data.readings.priorDeclaredMaxKm !== null ? (
                    <p>{t('backoffice.inspectionReview.priorDeclared', { value: format.number(data.readings.priorDeclaredMaxKm) })}</p>
                  ) : null}
                </td>
                <td>-</td>
              </tr>
              <tr>
                <td>{t('report.vin')}</td>
                <td>{data.readings.vinObserved ?? '-'}</td>
                <td>{data.readings.registryVin ?? '-'}</td>
                <td>{match(data.readings.vinMatch)}</td>
              </tr>
              <tr>
                <td>{t('report.plate')}</td>
                <td>{data.readings.plateObserved ?? '-'}</td>
                <td>{data.readings.registryPlate ?? '-'}</td>
                <td>{match(data.readings.plateMatch)}</td>
              </tr>
              <tr>
                <td>{t('report.color')}</td>
                <td>{data.readings.colorObserved ?? '-'}</td>
                <td>{data.readings.registryColor ?? '-'}</td>
                <td>{match(data.readings.colorMatch)}</td>
              </tr>
            </tbody>
          </table>
        </div>
        {inReview && !selfReview ? (
          <>
            <h3>{t('backoffice.inspectionReview.correctTitle')}</h3>
            <div className="m-form-grid">
              <TextField
                label={t('fields.odometerKm')}
                inputMode="numeric"
                value={readings.odometerKm}
                onChange={(event) => setReadings({ ...readings, odometerKm: event.target.value.replace(/[^0-9]/g, '') })}
              />
              <TextField label={t('fields.vin')} value={readings.vin} maxLength={40} onChange={(event) => setReadings({ ...readings, vin: event.target.value })} />
              <TextField label={t('fields.plate')} value={readings.plate} maxLength={20} onChange={(event) => setReadings({ ...readings, plate: event.target.value })} />
              <TextField label={t('fields.color')} value={readings.color} maxLength={10} onChange={(event) => setReadings({ ...readings, color: event.target.value })} />
            </div>
            <Button loading={correct.isPending} onClick={saveReadings}>
              {t('backoffice.inspectionReview.correct')}
            </Button>
          </>
        ) : null}
      </Card>

      <Card title={t('backoffice.inspectionReview.findingsTitle')}>
        {data.findings.length === 0 ? <p>{t('backoffice.inspectionReview.noFindings')}</p> : null}
        <ul>
          {data.findings.map((item) => (
            <li key={item.id}>
              {t('panel.' + item.panel)}: {t('damageType.' + item.damageType)} · {t('damageSeverity.' + item.severity)}
              {item.slot ? ' · ' + t('photoProtocol.slots.' + item.slot + '.label') : ''} ·{' '}
              <Badge tone="neutral">{t('findingSource.' + item.source)}</Badge>{' '}
              <Badge tone={item.status === 'DISMISSED' ? 'neutral' : 'info'}>{t('findingStatus.' + item.status)}</Badge>
              {item.confidence !== null ? ' ' + format.percent(item.confidence) : ''}
              {inReview && !selfReview ? (
                <span className="m-actions">
                  <Button
                    variant="secondary"
                    onClick={() => reviewFinding.mutate({ inspectionId: id, findingId: item.id, status: 'CONFIRMED' })}
                  >
                    {t('backoffice.inspectionReview.confirm')}
                  </Button>
                  <Button
                    variant="secondary"
                    onClick={() => reviewFinding.mutate({ inspectionId: id, findingId: item.id, status: 'DISMISSED' })}
                  >
                    {t('backoffice.inspectionReview.dismiss')}
                  </Button>
                </span>
              ) : null}
            </li>
          ))}
        </ul>
        {inReview && !selfReview ? (
          <>
            <h3>{t('backoffice.inspectionReview.addFindingTitle')}</h3>
            <div className="m-form-grid">
              <ComboboxField
                label={t('fields.panel')}
                options={panelOptions}
                value={finding.panel}
                onChange={(event) => setFinding({ ...finding, panel: event.target.value as VehiclePanel })}
              />
              <SelectField
                label={t('fields.damageType')}
                options={typeOptions}
                value={finding.damageType}
                onChange={(event) => setFinding({ ...finding, damageType: event.target.value as DamageType })}
              />
              <SelectField
                label={t('fields.severity')}
                options={severityOptions}
                value={finding.severity}
                onChange={(event) => setFinding({ ...finding, severity: event.target.value as DamageSeverity })}
              />
              <TextField
                label={t('fields.notes')}
                maxLength={500}
                value={finding.notes}
                onChange={(event) => setFinding({ ...finding, notes: event.target.value })}
              />
            </div>
            <Button
              loading={addFinding.isPending}
              onClick={() =>
                addFinding.mutate({
                  inspectionId: id,
                  body: {
                    panel: finding.panel,
                    damageType: finding.damageType,
                    severity: finding.severity,
                    notes: finding.notes.trim() || undefined,
                  },
                })
              }
            >
              {t('backoffice.inspectionReview.addFinding')}
            </Button>
          </>
        ) : null}
      </Card>

      <Card title={t('backoffice.inspectionReview.alertsTitle')}>
        {data.alerts.length === 0 ? <p>{t('backoffice.inspectionReview.noAlerts')}</p> : null}
        <ul>
          {data.alerts.map((alert) => (
            <li key={alert.id}>
              <Badge tone={alert.severity === 'HIGH' ? 'error' : alert.severity === 'MEDIUM' ? 'warning' : 'neutral'}>
                {t('alertSeverity.' + alert.severity)}
              </Badge>{' '}
              {t('alertCode.' + alert.code)}
              {alert.detail ? ' · ' + detailLabel(alert.detail) : ''}{' '}
              {alert.fraudSignal ? <Badge tone="error">{t('backoffice.inspectionReview.fraud')}</Badge> : null}{' '}
              {alert.blocking ? <Badge tone="error">{t('backoffice.inspectionReview.blocking')}</Badge> : null}{' '}
              <Badge tone="neutral">{t('alertStatus.' + alert.status)}</Badge>
              {alert.resolutionNote ? <p>{alert.resolutionNote}</p> : null}
              {inReview && !selfReview && alert.status === 'OPEN' ? (
                <div className="m-form-grid">
                  <TextField
                    label={t('backoffice.inspectionReview.note')}
                    maxLength={500}
                    value={notes[alert.id] ?? ''}
                    onChange={(event) => setNotes({ ...notes, [alert.id]: event.target.value })}
                  />
                  <div className="m-actions">
                    <Button
                      variant="secondary"
                      onClick={() =>
                        resolveAlert.mutate({ inspectionId: id, alertId: alert.id, status: 'CONFIRMED', note: notes[alert.id] })
                      }
                    >
                      {t('backoffice.inspectionReview.confirm')}
                    </Button>
                    <Button
                      variant="secondary"
                      disabled={alert.fraudSignal && !(notes[alert.id] ?? '').trim()}
                      onClick={() =>
                        resolveAlert.mutate({ inspectionId: id, alertId: alert.id, status: 'DISMISSED', note: notes[alert.id] })
                      }
                    >
                      {t('backoffice.inspectionReview.dismiss')}
                    </Button>
                  </div>
                </div>
              ) : null}
            </li>
          ))}
        </ul>
      </Card>

      {data.checklistResults.length > 0 || data.obdCodes.length > 0 || data.obdReport ? (
        <Card title={t('backoffice.inspectionReview.checklistTitle')}>
          <ul>
            {data.checklistResults.map((line) => (
              <li key={line.code}>
                {t('checklist.items.' + line.code, { defaultValue: line.code })}: {t('checklistOutcome.' + line.result)}
                {line.notes ? ' · ' + line.notes : ''}
              </li>
            ))}
          </ul>
          <h3>{t('backoffice.inspectionReview.obdTitle')}</h3>
          {data.obdReport ? (
            <p>
              {data.obdReport.noCodes
                ? t('obd.import.lastReportNoCodes', { file: data.obdReport.fileName ?? t('obd.import.pastedText') })
                : t('obd.import.lastReport', { file: data.obdReport.fileName ?? t('obd.import.pastedText'), count: data.obdReport.codeCount })}
              {data.obdReport.aiUsed ? <> · <Badge tone="info">{t('obd.origin.AI')}</Badge></> : null}
              {data.obdReport.detectedVin ? ' · VIN ' + data.obdReport.detectedVin : ''}
              {data.obdReport.detectedKm !== null ? ' · ' + format.number(data.obdReport.detectedKm) + ' km' : ''}
            </p>
          ) : null}
          <ObdCodesTable codes={data.obdCodes} showOrigin />
          <ErrorAlert error={obdPdf.error ?? obdFile.error} />
          <div className="m-actions">
            <Button
              variant="secondary"
              loading={obdPdf.isPending}
              onClick={() =>
                obdPdf.mutate(
                  { inspectionId: id, language: i18n.language },
                  {
                    onSuccess: (blob) => {
                      const url = URL.createObjectURL(blob);
                      window.open(url, '_blank', 'noopener');
                      window.setTimeout(() => URL.revokeObjectURL(url), 60000);
                    },
                  },
                )
              }
            >
              {t('obd.print')}
            </Button>
            {data.obdReport ? (
              <Button
                variant="secondary"
                loading={obdFile.isPending}
                onClick={() => obdFile.mutate(id, { onSuccess: (file) => window.open(file.url, '_blank', 'noopener') })}
              >
                {t('obd.originalFile')}
              </Button>
            ) : null}
          </div>
        </Card>
      ) : null}

      <Card title={t('backoffice.inspectionReview.decisionTitle')}>
        {data.reviewer ? <p>{t('backoffice.inspectionReview.decided', { user: data.reviewer })}</p> : null}
        {data.decisionNotes ? <p className="m-pre">{data.decisionNotes}</p> : null}
        {inReview && !selfReview ? (
          <>
            <div className="m-form-grid">
              <SelectField
                label={t('backoffice.inspectionReview.approveLevel')}
                placeholder={t('common.select')}
                options={allowedLevels}
                value={level}
                onChange={(event) => setLevel(event.target.value as InspectionLevel | '')}
              />
              <TextAreaField
                label={t('backoffice.inspectionReview.notes')}
                rows={2}
                maxLength={1000}
                value={decisionNotes}
                onChange={(event) => setDecisionNotes(event.target.value)}
              />
            </div>
            <div className="m-actions">
              <Button
                disabled={!level}
                loading={approve.isPending}
                onClick={() =>
                  level ? approve.mutate({ inspectionId: id, level, notes: decisionNotes.trim() || undefined }) : undefined
                }
              >
                {t('backoffice.inspectionReview.approve')}
              </Button>
              <Button variant="secondary" loading={reanalyze.isPending} onClick={() => reanalyze.mutate({ inspectionId: id })}>
                {t('backoffice.inspectionReview.reanalyze')}
              </Button>
            </div>
            <RejectForm loading={reject.isPending} onReject={(reason) => reject.mutate({ inspectionId: id, reason })} />
          </>
        ) : null}
      </Card>

      {data.inspection.certification ? (
        <Card title={t('backoffice.inspectionReview.certificationTitle')}>
          <p>
            {t('certificationLevel.' + data.inspection.certification.level)} ·{' '}
            {t('certificationStatus.' + data.inspection.certification.status)} ·{' '}
            {format.date(data.inspection.certification.validUntil)}
          </p>
          {data.inspection.certification.status === 'ACTIVE' ? (
            <>
              <TextAreaField
                label={t('backoffice.inspectionReview.revokeReason')}
                rows={2}
                maxLength={500}
                value={revokeReason}
                onChange={(event) => setRevokeReason(event.target.value)}
              />
              <Button
                variant="danger"
                disabled={revokeReason.trim().length < 5}
                loading={revoke.isPending}
                onClick={() =>
                  revoke.mutate({
                    certificationId: data.inspection.certification?.id ?? '',
                    inspectionId: id,
                    reason: revokeReason.trim(),
                  })
                }
              >
                {t('backoffice.inspectionReview.revoke')}
              </Button>
            </>
          ) : null}
        </Card>
      ) : null}
    </>
  );
}
