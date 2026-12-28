import type { ReactNode } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  useBackofficeVehicleReport,
  useListing,
  type ReportDatum,
  type ReportMeta,
  type VehicleReport,
} from '@motoria/api';
import { Alert, Badge, Card, ErrorAlert, Loading, PageTitle, useFormat } from '@motoria/ui';
import { appConfig } from '../config';

type Format = ReturnType<typeof useFormat>;

function tone(status: ReportMeta['status']): 'success' | 'warning' | 'neutral' {
  if (status === 'DISPONIBLE') return 'success';
  return status === 'SIN_DATOS' ? 'warning' : 'neutral';
}

/** Estado, fuente y fecha de consulta de una sección: el informe nunca muestra un dato sin decir de dónde sale. */
function MetaLine({ meta, format }: { meta: ReportMeta; format: Format }) {
  const { t } = useTranslation();
  return (
    <p className="m-text-muted">
      <Badge tone={tone(meta.status)}>{t('vehicleReport.status.' + meta.status)}</Badge>{' '}
      {meta.source ? t('vehicleReport.meta.source', { source: t('vehicleReport.source.' + meta.source, { defaultValue: meta.source }) }) : null}
      {meta.source ? ' · ' : null}
      {meta.checkedAt ? t('vehicleReport.meta.checkedAt', { date: format.date(meta.checkedAt) }) : t('vehicleReport.meta.notChecked')}
      {meta.status !== 'DISPONIBLE' && meta.reason ? (
        <> · {t('vehicleReport.reason.' + meta.reason, { defaultValue: t('vehicleReport.noData') })}</>
      ) : null}
    </p>
  );
}

function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="m-dl__row">
      <dt>{label}</dt>
      <dd>{children}</dd>
    </div>
  );
}

function DatumRow({ label, datum, format, date }: { label: string; datum: ReportDatum; format: Format; date?: boolean }) {
  const { t } = useTranslation();
  let text: string;
  if (datum.status === 'NO_CONSULTADO') text = t('vehicleReport.registry.extraNotChecked');
  else if (datum.status === 'SIN_DATOS' || datum.value === null) text = t('vehicleReport.noData');
  else text = date ? format.date(datum.value) : datum.value;
  return <Row label={label}>{text}</Row>;
}

function ReportBody({ report, format }: { report: VehicleReport; format: Format }) {
  const { t } = useTranslation();
  const { registry, vin, recalls, road, history, healthyMileage, cost } = report;
  const km = (value: number | null) => (value === null ? t('vehicleReport.noData') : format.number(value) + ' km');
  const decoded = vin.decoded ? Object.entries(vin.decoded).filter(([key, value]) => key !== 'notes' && value !== null && value !== '') : [];
  const fair = cost.fairPrice;
  // Misma regla que el portal: sin rango no se muestra «precio justo»; con confianza baja es una estimación preliminar.
  const fairHasRange = Boolean(fair && fair.low !== null && fair.high !== null && fair.high > 0);
  return (
    <>
      <Card title={t('vehicleReport.section.registry')}>
        <MetaLine meta={registry.meta} format={format} />
        {registry.transferBlocked !== null ? (
          <Alert
            tone={registry.transferBlocked ? 'warning' : 'info'}
            title={t(registry.transferBlocked ? 'vehicleReport.registry.transferBlocked' : 'vehicleReport.registry.transferFree')}
          />
        ) : null}
        {registry.encumbrances.length > 0 ? (
          <>
            <h3>{t('vehicleReport.registry.encumbrances')}</h3>
            <ul>
              {registry.encumbrances.map((item, index) => (
                <li key={index}>
                  <strong>{item.type}</strong>
                  {item.description ? ': ' + item.description : ''}
                  {item.blocksTransfer ? <> <Badge tone="warning">{t('vehicleReport.registry.blocksTransfer')}</Badge></> : null}
                  {item.collisionMention ? <> <Badge tone="warning">{t('vehicleReport.registry.collisionMention')}</Badge></> : null}
                </li>
              ))}
            </ul>
          </>
        ) : registry.meta.status === 'DISPONIBLE' ? (
          <p>{t('vehicleReport.registry.encumbrancesNone')}</p>
        ) : null}
        <dl className="m-dl">
          {registry.attributes.map((attribute) => (
            <Row key={attribute.key} label={t('attributes.' + attribute.key, { defaultValue: attribute.key })}>
              {attribute.value}
            </Row>
          ))}
          <DatumRow label={t('vehicleReport.registry.transferCount')} datum={registry.transferCount} format={format} />
          <DatumRow label={t('vehicleReport.registry.registrationDate')} datum={registry.registrationDate} format={format} date />
          <DatumRow label={t('vehicleReport.registry.collisionAnnotation')} datum={registry.collisionAnnotation} format={format} />
          <DatumRow label={t('vehicleReport.registry.annotations')} datum={registry.annotations} format={format} />
        </dl>
        <p className="m-text-muted">{t('vehicleReport.registry.notCovered')}</p>
      </Card>

      <Card title={t('vehicleReport.section.vin')}>
        <MetaLine meta={vin.meta} format={format} />
        {report.vehicle.vin ? <p>VIN: {report.vehicle.vin}</p> : null}
        {vin.validity ? <p>{t('backoffice.vehicleReport.vinValidity.' + vin.validity)}</p> : null}
        {decoded.length > 0 ? (
          <dl className="m-dl">
            {decoded.map(([key, value]) => (
              <Row key={key} label={t('vehicleReport.vin.field.' + key, { defaultValue: key })}>
                {String(value)}
              </Row>
            ))}
          </dl>
        ) : null}
        {vin.decoded?.notes ? <p className="m-text-muted">{t('vehicleReport.vin.notes', { notes: vin.decoded.notes })}</p> : null}
      </Card>

      <Card title={t('vehicleReport.section.recalls')}>
        <MetaLine meta={recalls.meta} format={format} />
        {recalls.items.length > 0 ? (
          <>
            <p>{t('vehicleReport.recalls.count', { count: recalls.items.length })}</p>
            <ul>
              {recalls.items.map((item) => (
                <li key={item.campaignNumber}>
                  <strong>{t('vehicleReport.recalls.campaign', { number: item.campaignNumber })}</strong>
                  {item.component ? ' · ' + item.component : ''}
                  {item.reportDate ? ' · ' + t('vehicleReport.recalls.reported', { date: format.date(item.reportDate) }) : ''}
                  {item.parkIt ? <> <Badge tone="warning">{t('vehicleReport.recalls.parkIt')}</Badge></> : null}
                  {item.summary ? <p className="m-text-muted">{item.summary}</p> : null}
                </li>
              ))}
            </ul>
            <p className="m-text-muted">{t('vehicleReport.recalls.usOnly')}</p>
          </>
        ) : null}
      </Card>

      <Card title={t('vehicleReport.section.road')}>
        <h3>{t('vehicleReport.road.finesTitle')}</h3>
        <MetaLine meta={road.fines} format={format} />
        <h3>{t('vehicleReport.road.declaredTitle')}</h3>
        <MetaLine meta={road.declarations} format={format} />
        <dl className="m-dl">
          <Row label={t('vehicleReport.road.marchamo')}>
            {road.marchamoPaid === null ? t('vehicleReport.road.notDeclared') : t(road.marchamoPaid ? 'vehicleReport.road.paid' : 'vehicleReport.road.notPaid')}
          </Row>
          <Row label={t('vehicleReport.road.rtv')}>
            {road.rtvCurrent === null ? t('vehicleReport.road.notDeclared') : t(road.rtvCurrent ? 'vehicleReport.road.current' : 'vehicleReport.road.notCurrent')}
          </Row>
        </dl>
        <h3>{t('vehicleReport.road.tiveTitle')}</h3>
        {road.technicalReview ? (
          <dl className="m-dl">
            <Row label={t('vehicleReport.road.tiveDate')}>{format.date(road.technicalReview.inspectionDate)}</Row>
            <Row label={t('vehicleReport.road.tiveValidUntil')}>
              {format.date(road.technicalReview.validUntil)}{' '}
              <Badge tone={road.technicalReview.current ? 'success' : 'warning'}>
                {t(road.technicalReview.current ? 'vehicleReport.road.tiveCurrent' : 'vehicleReport.road.tiveExpired')}
              </Badge>
            </Row>
            {road.technicalReview.outcome ? <Row label={t('vehicleReport.road.tiveOutcome')}>{road.technicalReview.outcome}</Row> : null}
            <Row label={t('vehicleReport.road.tiveOdometer')}>{km(road.technicalReview.odometerKm)}</Row>
          </dl>
        ) : (
          <p>{t('vehicleReport.road.tiveNone')}</p>
        )}
      </Card>

      <Card title={t('vehicleReport.section.history')}>
        <MetaLine meta={history.meta} format={format} />
        {history.mileageInconsistencies.length > 0 ? (
          <Alert tone="warning" title={t('vehicleReport.history.inconsistencyTitle')}>
            {history.mileageInconsistencies.map((item, index) => (
              <p key={index}>
                {t('vehicleReport.history.inconsistency', {
                  laterDate: format.date(item.later.at),
                  laterKm: format.number(item.later.km),
                  laterSource: t('vehicleReport.history.mileageSource.' + item.later.source),
                  drop: format.number(item.dropKm),
                  earlierKm: format.number(item.earlier.km),
                  earlierDate: format.date(item.earlier.at),
                  earlierSource: t('vehicleReport.history.mileageSource.' + item.earlier.source),
                })}
              </p>
            ))}
          </Alert>
        ) : null}
        {history.listings.length > 0 ? (
          <>
            <h3>{t('vehicleReport.history.listingsTitle')}</h3>
            <div className="m-table-wrap">
              <table className="m-table">
                <thead>
                  <tr>
                    <th>{t('vehicleReport.history.col.listing')}</th>
                    <th>{t('vehicleReport.history.col.status')}</th>
                    <th>{t('vehicleReport.history.col.published')}</th>
                    <th>{t('vehicleReport.history.col.price')}</th>
                    <th>{t('vehicleReport.history.col.mileage')}</th>
                  </tr>
                </thead>
                <tbody>
                  {history.listings.map((item, index) => (
                    <tr key={index}>
                      <td>
                        {item.code ?? ''} {item.current ? <Badge tone="info">{t('vehicleReport.history.current')}</Badge> : null}
                      </td>
                      <td>{t('listingStatus.' + item.status, { defaultValue: item.status })}</td>
                      <td>{format.date(item.publishedAt)}</td>
                      <td>{format.price(item.price, item.currency)}</td>
                      <td>{item.mileage === null ? '' : format.number(item.mileage) + ' km'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </>
        ) : null}
        <h3>{t('vehicleReport.history.inspectionsTitle')}</h3>
        {history.inspections.length === 0 ? (
          <p>{t('vehicleReport.history.inspectionsNone')}</p>
        ) : (
          <ul>
            {history.inspections.map((item, index) => (
              <li key={index}>
                {format.date(item.date)} ·{' '}
                {t('vehicleReport.history.findings', { fails: item.fails, attentions: item.attentions, damages: item.damages })}
                {item.categories.length > 0 ? ' · ' + t('vehicleReport.history.categories', { list: item.categories.join(', ') }) : ''}
              </li>
            ))}
          </ul>
        )}
        {history.mileage.length > 0 ? (
          <>
            <h3>{t('vehicleReport.history.mileageTitle')}</h3>
            <ul>
              {history.mileage.map((point, index) => (
                <li key={index}>
                  {format.date(point.at)}: {format.number(point.km)} km · {t('vehicleReport.history.mileageSource.' + point.source)}
                </li>
              ))}
            </ul>
          </>
        ) : null}
        {history.seal ? (
          <p>
            {t('vehicleReport.history.sealTitle')}: {t('trustSeal.status.' + history.seal.status, { defaultValue: history.seal.status })}
          </p>
        ) : null}
      </Card>

      <Card title={t('vehicleReport.section.mileage')}>
        <MetaLine meta={healthyMileage.meta} format={format} />
        <dl className="m-dl">
          <Row label={t('backoffice.vehicleReport.mileageUsed')}>
            {km(healthyMileage.km)}
            {healthyMileage.kmSource ? ' · ' + t('vehicleReport.history.mileageSource.' + healthyMileage.kmSource) : ''}
          </Row>
          {healthyMileage.classification ? (
            <Row label={t('backoffice.vehicleReport.mileageClass')}>{t('vehicleReport.mileage.class.' + healthyMileage.classification)}</Row>
          ) : null}
          {healthyMileage.low !== null && healthyMileage.high !== null ? (
            <Row label={t('backoffice.vehicleReport.mileageBand')}>
              {format.number(healthyMileage.low)} – {format.number(healthyMileage.high)} km
            </Row>
          ) : null}
        </dl>
        {healthyMileage.verify ? (
          <Alert tone="warning" title={t('vehicleReport.mileage.verify.title')}>
            {t('vehicleReport.mileage.verify.reason.' + healthyMileage.verify)}
          </Alert>
        ) : null}
      </Card>

      <Card title={t('vehicleReport.section.cost')}>
        <MetaLine meta={cost.meta} format={format} />
        {fair && fairHasRange ? (
          <p>
            {fair.confidenceLevel === 'LOW' ? <Badge tone="neutral">{t('ronda2.fair.preliminaryTitle')}</Badge> : null}{' '}
            {t('vehicleReport.cost.fairRange', { low: format.price(fair.low, fair.currency), high: format.price(fair.high, fair.currency) })}
          </p>
        ) : (
          <p>{t('vehicleReport.cost.fairStatus.' + (fair?.status ?? 'NO_DATA'), { defaultValue: t('vehicleReport.reason.NO_PRICING_DATA') })}</p>
        )}
        {cost.runningCost ? (
          <dl className="m-dl">
            {cost.runningCost.kmPerLiter !== null ? (
              <Row label={t('vehicleReport.cost.kmPerLiter')}>
                {t('vehicleReport.cost.kmPerLiterValue', { value: format.number(cost.runningCost.kmPerLiter) })}
                {cost.runningCost.consumptionSource === 'EPA'
                  ? ' · ' + t(cost.runningCost.approximate ? 'runningCosts.shortEpaApprox' : 'runningCosts.shortEpa')
                  : null}
              </Row>
            ) : null}
            {cost.runningCost.maintenancePerYear !== null ? (
              <Row label={t('vehicleReport.cost.maintenance')}>
                {format.price(cost.runningCost.maintenancePerYear, cost.runningCost.currency)}
              </Row>
            ) : null}
          </dl>
        ) : (
          <p className="m-text-muted">{t('vehicleReport.cost.runningNone')}</p>
        )}
      </Card>
    </>
  );
}

/**
 * Informe Motoria de un anuncio para el analista (audiencia STAFF): las mismas secciones que ve el público, cada una
 * con su fuente, la fecha de la consulta y su estado, más lo que solo ve el equipo (VIN completo y texto de los
 * gravámenes). No afirma nada que las fuentes no digan: «sin datos» no significa «no ocurrió».
 */
export function ListingVehicleReportPage() {
  const { listingId } = useParams();
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const listing = useListing(listingId);
  const vehicleId = listing.data?.vehicleId ?? undefined;
  const report = useBackofficeVehicleReport(vehicleId);
  const back = (
    <p>
      <Link to={'/listings/' + (listingId ?? '')}>{t('backoffice.vehicleReport.back')}</Link>
    </p>
  );
  if (listing.isLoading || (vehicleId && report.isLoading)) return <Loading />;
  if (listing.error) return <ErrorAlert error={listing.error} />;
  if (!vehicleId) {
    return (
      <>
        {back}
        <Alert tone="info" title={t('backoffice.vehicleReport.noVehicle')} />
      </>
    );
  }
  if (report.error || !report.data) {
    return (
      <>
        {back}
        {report.error ? <ErrorAlert error={report.error} /> : <Alert tone="info" title={t('vehicleReport.notFound')} />}
      </>
    );
  }
  const data = report.data;
  const name = [data.vehicle.brand, data.vehicle.model, data.vehicle.modelYear].filter(Boolean).join(' ') || t('vehicleReport.vehicleFallback');
  return (
    <>
      {back}
      <PageTitle
        subtitle={[
          data.vehicle.plate ? t('vehicleReport.header.plate', { plate: data.vehicle.plate }) : null,
          data.listingCode ? t('vehicleReport.header.code', { code: data.listingCode }) : null,
          t('vehicleReport.generatedAt', { date: format.dateTime(data.generatedAt) }),
        ]
          .filter(Boolean)
          .join(' · ')}
      >
        {t('vehicleReport.pageTitle', { vehicle: name })}
      </PageTitle>
      <Alert tone="info" title={t('backoffice.vehicleReport.staffNote')}>
        {t('vehicleReport.summary.disclaimer')}
      </Alert>
      <ReportBody report={data} format={format} />
    </>
  );
}
