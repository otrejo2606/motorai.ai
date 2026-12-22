import { useState, type SyntheticEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  inspectionReportModules,
  useDownloadObdReportPdf,
  useDownloadReportPdf,
  useInspectionReport,
  useInspectionDamages,
  type InspectionReport,
} from '@motoria/api';
import { Alert, Badge, Button, Card, ErrorAlert, Loading, ObdCodesTable, PageTitle, ReviewModules, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { InsuranceContactCard } from '../coverage/InsuranceContactDialog';

/**
 * Foto publica con las cajas de los danos marcadas encima (coordenadas relativas 0..1 de la imagen original). La foto se
 * muestra completa, con su proporcion natural (sin el recorte 4:3 de .m-photo), y el contenedor de las cajas tiene
 * exactamente el tamano de la imagen: asi cada caja senala la zona correcta sea cual sea la proporcion de la foto.
 */
function MarkedPhoto({ photo, findings, alt }: {
  photo: InspectionReport['photos'][number];
  findings: InspectionReport['findings'];
  alt: string;
}) {
  const boxes = findings.filter(
    (finding) => finding.slot === photo.slot && finding.boxX !== null && finding.boxY !== null
      && finding.boxWidth !== null && finding.boxHeight !== null,
  );
  // 4:3 mientras carga (proporcion habitual del protocolo); luego la proporcion real de la imagen.
  const [ratio, setRatio] = useState<number>(4 / 3);
  const measure = (image: HTMLImageElement | null) => {
    if (image && image.complete && image.naturalWidth > 0 && image.naturalHeight > 0) {
      setRatio(image.naturalWidth / image.naturalHeight);
    }
  };
  return (
    <figure className="m-card" style={{ position: 'relative' }}>
      <div style={{ position: 'relative', width: '100%', aspectRatio: String(ratio) }}>
        <img
          ref={measure}
          className="m-photo m-photo--contain"
          style={{ display: 'block', width: '100%', height: '100%' }}
          src={photo.publicUrl}
          alt={alt}
          loading="lazy"
          onLoad={(event: SyntheticEvent<HTMLImageElement>) => measure(event.currentTarget)}
        />
        {boxes.map((finding, index) => (
          <span
            key={index}
            aria-hidden="true"
            style={{
              position: 'absolute',
              left: String((finding.boxX ?? 0) * 100) + '%',
              top: String((finding.boxY ?? 0) * 100) + '%',
              width: String((finding.boxWidth ?? 0) * 100) + '%',
              height: String((finding.boxHeight ?? 0) * 100) + '%',
              boxSizing: 'border-box',
              border: '3px solid #d9480f',
              borderRadius: '4px',
            }}
          />
        ))}
      </div>
      <figcaption>{alt}</figcaption>
    </figure>
  );
}

/**
 * Informe de inspeccion para el comprador (F2 design D8): nivel, vigencia, danos, odometro, consistencia, revision
 * mecanica y PDF descargable. Nunca muestra VIN, placa ni datos del propietario.
 */
export function InspectionReportPage() {
  const { id } = useParams();
  const { t, i18n } = useTranslation();
  const format = useFormat(appConfig.currency);
  const report = useInspectionReport(id);
  const auth = useAuth();
  // «Cotizar este arreglo» (add-servicios-carro): solo si el informe es del usuario; el backend responde 404 si no.
  const damages = useInspectionDamages(report.data && report.data.findings.length > 0 ? report.data.inspectionId : null, auth.isAuthenticated);
  const download = useDownloadReportPdf();
  const obdPdf = useDownloadObdReportPdf();

  if (report.isLoading) return <Loading />;
  if (!report.data) {
    return (
      <>
        <ErrorAlert error={report.error} />
        <Link to="/search">{t('listing.backToSearch')}</Link>
      </>
    );
  }
  const data = report.data;
  const money = (value: number | null) => format.price(value, data.currency);
  const vehicle = [data.vehicle.brand, data.vehicle.model, data.vehicle.year].filter(Boolean).join(' ');

  const openPdf = (kind: 'report' | 'obd' = 'report') => {
    (kind === 'obd' ? obdPdf : download).mutate(
      { inspectionId: data.inspectionId, language: i18n.language },
      {
        onSuccess: (blob) => {
          const url = URL.createObjectURL(blob);
          window.open(url, '_blank', 'noopener');
          window.setTimeout(() => URL.revokeObjectURL(url), 60000);
        },
      },
    );
  };

  return (
    <article>
      <PageTitle subtitle={vehicle}>{t('report.title')}</PageTitle>
      <ErrorAlert error={download.error ?? obdPdf.error} />
      <Card title={t('report.level')}>
        <p>
          {data.level ? (
            <Badge tone={data.certificationValid ? 'success' : 'neutral'}>{t('inspectionLevel.' + data.level)}</Badge>
          ) : null}
        </p>
        {data.certificationValid && data.validUntil ? (
          <p>{t('report.validUntil', { date: format.date(data.validUntil) })}</p>
        ) : (
          <Alert tone="warning" title={t('report.notValid')} />
        )}
        {data.certificationId ? <p>{t('report.certificateId', { id: data.certificationId })}</p> : null}
        <p>
          {t('report.mode')}: {t('inspectionMode.' + data.mode)}
        </p>
        {data.partner ? (
          <p>
            {t('report.partner')}: {data.partner.name} ({t('partnerKind.' + data.partner.kind)})
            {data.partnerSeal ? <> · <Badge tone="success">{t('report.partnerSeal')}</Badge></> : null}
          </p>
        ) : null}
        {data.analyzedAt ? <p>{t('report.analyzedAt', { date: format.date(data.analyzedAt) })}</p> : null}
        {data.decidedAt ? <p>{t('report.decidedAt', { date: format.date(data.decidedAt) })}</p> : null}
        {data.reviewedByAnalyst ? <p>{t('report.reviewedByAnalyst')}</p> : null}
        <p>
          {t('report.model', {
            value: [data.model.provider, data.model.model, data.model.promptVersion].filter(Boolean).join(' / ') || '-',
          })}
        </p>
        <Button variant="secondary" loading={download.isPending} onClick={() => openPdf()}>
          {t('report.downloadPdf')}
        </Button>
      </Card>

      <Card title={t('reviewModules.title')}>
        <ReviewModules modules={inspectionReportModules(data)} title={null} />
      </Card>

      <Card title={t('report.findings')}>
        {data.findings.length === 0 ? <p>{t('report.noFindings')}</p> : null}
        <ul>
          {data.findings.map((finding, index) => (
            <li key={index}>
              {t('panel.' + finding.panel)}: {t('damageType.' + finding.damageType)} ·{' '}
              {t('damageSeverity.' + finding.severity)}
              {finding.costMin !== null && finding.costMax !== null
                ? ' · ' + t('report.cost', { min: money(finding.costMin), max: money(finding.costMax) })
                : ''}
            </li>
          ))}
        </ul>
        {data.findings.length > 0 && data.totalCostMax !== null ? (
          <p>
            <strong>{t('report.totalCost', { min: money(data.totalCostMin), max: money(data.totalCostMax) })}</strong>
          </p>
        ) : null}
        {damages.data && damages.data.length > 0 ? (
          <p className="m-report-quote">
            <Link className="m-btn m-btn--primary" to={'/servicios/cotizar?inspeccion=' + encodeURIComponent(data.inspectionId)}>
              {t('carServices.report.quote')}
            </Link>{' '}
            <small>{t('carServices.report.quoteHint')}</small>
          </p>
        ) : null}
      </Card>

      <div className="m-grid">
        <Card title={t('report.odometer')}>
          {data.odometerKm !== null ? <p>{t('report.odometerValue', { value: format.number(data.odometerKm) })}</p> : null}
          <p>{t('odometerStatus.' + data.odometerStatus)}</p>
        </Card>
        <Card title={t('report.consistency')}>
          <dl className="m-dl">
            <div className="m-dl__row">
              <dt>{t('report.vin')}</dt>
              <dd>{data.vinMatch ? t('matchResult.' + data.vinMatch) : '-'}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('report.plate')}</dt>
              <dd>{data.plateMatch ? t('matchResult.' + data.plateMatch) : '-'}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('report.color')}</dt>
              <dd>{data.colorMatch ? t('matchResult.' + data.colorMatch) : '-'}</dd>
            </div>
          </dl>
        </Card>
      </div>

      {data.checklist.length > 0 ? (
        <Card title={t('report.checklist')}>
          <ul>
            {data.checklist.map((line) => (
              <li key={line.code}>
                {line.labelKey && i18n.exists(line.labelKey) ? t(line.labelKey) : line.code}:{' '}
                {t('checklistOutcome.' + line.result)}
                {line.notes ? ' · ' + line.notes : ''}
              </li>
            ))}
          </ul>
          <h3>{t('report.obd')}</h3>
          {data.obdCodes.length === 0 ? <p>{t('report.noObd')}</p> : <ObdCodesTable codes={data.obdCodes} />}
          <div className="m-actions">
            <Button variant="secondary" loading={obdPdf.isPending} onClick={() => openPdf('obd')}>
              {t('obd.print')}
            </Button>
          </div>
        </Card>
      ) : null}

      {data.photos.length > 0 ? (
        <section aria-label={t('report.photos')}>
          <h2>{t('report.photos')}</h2>
          <div className="m-grid">
            {data.photos.map((photo) => (
              <MarkedPhoto
                key={photo.slot}
                photo={photo}
                findings={data.findings}
                alt={t('photoProtocol.slots.' + photo.slot + '.label')}
              />
            ))}
          </div>
        </section>
      ) : null}
      {data.certificationValid ? (
        <InsuranceContactCard origin="CERTIFICATION_REPORT" target={{ inspectionId: data.inspectionId }} />
      ) : null}
      <p className="m-field__hint">{t('report.disclaimer')}</p>
    </article>
  );
}
