import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import type { ReportDatum, ReportMeta, SectionStatus, VehicleReport } from '@motoria/api';
import { Alert, Badge, useFormat, type Tone } from '@motoria/ui';
import { appConfig } from '../../config';
import { HealthyMileageSummary } from './HealthyMileage';
import { MarketScatterPanel, PricePositionBar } from './PriceComparison';
import './report.css';

const STATUS_TONE: Record<SectionStatus, Tone | 'neutral'> = {
  DISPONIBLE: 'success',
  SIN_DATOS: 'neutral',
  NO_CONSULTADO: 'neutral',
};

const DECODED_FIELDS = [
  'make',
  'model',
  'modelYear',
  'manufacturer',
  'vehicleType',
  'bodyClass',
  'trim',
  'series',
  'plantCountry',
  'plantCity',
  'fuelType',
  'displacementLiters',
  'engineCylinders',
  'engineModel',
  'transmission',
  'driveType',
  'doors',
] as const;

function useSourceLabel() {
  const { t } = useTranslation();
  return (source: string | null) => (source ? t('vehicleReport.source.' + source, { defaultValue: source }) : null);
}

/** Estado, fuente y fecha de consulta: lo que toda sección dice de sí misma. */
function MetaLine({ meta }: { meta: ReportMeta }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const sourceLabel = useSourceLabel();
  const source = sourceLabel(meta.source);
  return (
    <p className="m-report-meta">
      <Badge tone={STATUS_TONE[meta.status]}>{t('vehicleReport.status.' + meta.status)}</Badge>
      {source ? <span>{t('vehicleReport.meta.source', { source })}</span> : null}
      <span>
        {meta.checkedAt ? t('vehicleReport.meta.checkedAt', { date: format.date(meta.checkedAt) }) : t('vehicleReport.meta.notChecked')}
      </span>
    </p>
  );
}

/** Texto honesto cuando no hay datos: «Sin datos disponibles de esta fuente» y el motivo. */
function EmptyState({ meta }: { meta: ReportMeta }) {
  const { t } = useTranslation();
  if (meta.status === 'DISPONIBLE') return null;
  return (
    <div className="m-report-empty">
      {meta.status === 'SIN_DATOS' ? <p className="m-report-empty__title">{t('vehicleReport.noData')}</p> : null}
      {meta.reason ? <p>{t('vehicleReport.reason.' + meta.reason, { defaultValue: '' })}</p> : null}
    </div>
  );
}

function Section({ id, title, meta, children }: { id: string; title: string; meta: ReportMeta; children: ReactNode }) {
  return (
    <section className="m-report-section" id={id} aria-labelledby={id + '-title'}>
      <header className="m-report-section__head">
        <h2 id={id + '-title'}>{title}</h2>
        <MetaLine meta={meta} />
      </header>
      <div className="m-report-section__body">{children}</div>
    </section>
  );
}

function DatumRow({ label, datum, date }: { label: string; datum: ReportDatum; date?: boolean }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const sourceLabel = useSourceLabel();
  let value: ReactNode;
  if (datum.status === 'DISPONIBLE') {
    value = datum.restricted ? (
      <span className="m-report-muted">{t('vehicleReport.registry.restricted')}</span>
    ) : (
      <>
        <strong>{date && datum.value && /^\d{4}-\d{2}-\d{2}/.test(datum.value) ? format.date(datum.value.slice(0, 10)) : datum.value}</strong>
        {datum.collisionMention ? (
          <>
            {' '}
            <Badge tone="warning">{t('vehicleReport.registry.collisionMention')}</Badge>
          </>
        ) : null}
        {datum.source ? <span className="m-report-muted"> · {sourceLabel(datum.source)}</span> : null}
      </>
    );
  } else {
    value = (
      <span className="m-report-muted">
        {datum.status === 'SIN_DATOS' ? t('vehicleReport.registry.extraNoData') : t('vehicleReport.registry.extraNotChecked')}
      </span>
    );
  }
  return (
    <div className="m-dl__row">
      <dt>{label}</dt>
      <dd>{value}</dd>
    </div>
  );
}

export function vehicleName(report: VehicleReport, fallback: string): string {
  const name = [report.vehicle.brand, report.vehicle.model, report.vehicle.modelYear].filter(Boolean).join(' ');
  return name || fallback;
}

/** El «Informe Motoria»: cada sección con su fuente, su fecha y su estado. Imprimible. */
export function VehicleReportView({ report }: { report: VehicleReport }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const name = vehicleName(report, t('vehicleReport.vehicleFallback'));
  const { registry, vin, recalls, usHistory, road, history, healthyMileage, cost } = report;
  const publishedListingId = report.listingId;

  const sections: { id: string; title: string; status: SectionStatus }[] = [
    { id: 'registro', title: t('vehicleReport.section.registry'), status: registry.meta.status },
    { id: 'vin', title: t('vehicleReport.section.vin'), status: vin.meta.status },
    { id: 'retiros', title: t('vehicleReport.section.recalls'), status: recalls.meta.status },
    { id: 'historial-eeuu', title: t('vehicleReport.section.usHistory'), status: usHistory.meta.status },
    { id: 'transito', title: t('vehicleReport.section.road'), status: road.fines.status },
    { id: 'historial', title: t('vehicleReport.section.history'), status: history.meta.status },
    { id: 'kilometraje', title: t('vehicleReport.section.mileage'), status: healthyMileage.meta.status },
    { id: 'precio', title: t('vehicleReport.section.cost'), status: cost.meta.status },
  ];
  const decoded = vin.decoded;
  const fair = cost.fairPrice;
  const hasRange = fair !== null && fair.low !== null && fair.high !== null && fair.price !== null;
  const yesNo = (value: boolean | null, yes: string, no: string) =>
    value === null ? t('vehicleReport.road.notDeclared') : value ? t(yes) : t(no);

  return (
    <article className="m-report">
      <header className="m-report__head">
        <p className="m-report__eyebrow">{t('vehicleReport.eyebrow')}</p>
        <h1 className="m-report__title">
          {t('vehicleReport.title')}
          <span className="m-report__vehicle">{name}</span>
        </h1>
        <ul className="m-report__ids">
          {report.vehicle.plate ? (
            <li>{t('vehicleReport.header.plate', { plate: report.vehicle.plate })}</li>
          ) : report.vehicle.plateLastDigit !== null ? (
            <li>{t('vehicleReport.header.plateLastDigit', { digit: report.vehicle.plateLastDigit })}</li>
          ) : null}
          {report.vehicle.vin ? (
            <li>{t('vehicleReport.header.vinMasked', { vin: report.vehicle.vin })}</li>
          ) : report.vehicle.vinMasked ? (
            <li title={t('vehicleReport.header.vinMaskedHint')}>{t('vehicleReport.header.vinMasked', { vin: report.vehicle.vinMasked })}</li>
          ) : null}
          {report.listingCode ? <li>{t('vehicleReport.header.code', { code: report.listingCode })}</li> : null}
          <li>{t('vehicleReport.generatedAt', { date: format.dateTime(report.generatedAt) })}</li>
        </ul>
        <p className="m-report__lead">{t('vehicleReport.lead')}</p>
        <p className="m-report__actions m-no-print">
          <button type="button" className="m-btn m-btn--secondary" onClick={() => window.print()}>
            {t('vehicleReport.print')}
          </button>
          {publishedListingId && report.context !== 'LISTING' ? (
            <Link className="m-btn m-btn--secondary" to={'/listings/' + encodeURIComponent(publishedListingId)}>
              {t('vehicleReport.openListing', { code: report.listingCode ?? '' })}
            </Link>
          ) : null}
        </p>
      </header>

      <nav className="m-report-summary" aria-label={t('vehicleReport.toc')}>
        <h2 className="m-report-summary__title">{t('vehicleReport.summary.title')}</h2>
        <ul className="m-report-summary__list">
          {sections.map((section) => (
            <li key={section.id}>
              <a href={'#' + section.id} className={'m-report-summary__item m-report-summary__item--' + section.status}>
                <span className="m-report-summary__name">{section.title}</span>
                <span className="m-report-summary__status">{t('vehicleReport.status.' + section.status)}</span>
              </a>
            </li>
          ))}
        </ul>
        <p className="m-report-summary__disclaimer">{t('vehicleReport.summary.disclaimer')}</p>
      </nav>

      {healthyMileage.verify && healthyMileage.verify !== 'HISTORY_INCONSISTENCY' ? (
        <Alert tone="warning" title={t('vehicleReport.mileage.verify.title')}>
          {t('vehicleReport.mileage.verify.reason.' + healthyMileage.verify)}{' '}
          <a href="#kilometraje">{t('vehicleReport.mileage.verify.alertLink')}</a>
        </Alert>
      ) : history.mileageInconsistencies.length > 0 ? (
        <Alert tone="warning" title={t('vehicleReport.history.inconsistencyTitle')}>
          <a href="#historial">{t('vehicleReport.section.history')}</a>
        </Alert>
      ) : null}

      <Section id="registro" title={t('vehicleReport.section.registry')} meta={registry.meta}>
        <EmptyState meta={registry.meta} />
        {registry.meta.status === 'DISPONIBLE' ? (
          <>
            <p>{t('vehicleReport.registry.intro')}</p>
            {registry.transferBlocked !== null ? (
              <p>
                <Badge tone={registry.transferBlocked ? 'warning' : 'info'}>
                  {registry.transferBlocked ? t('vehicleReport.registry.transferBlocked') : t('vehicleReport.registry.transferFree')}
                </Badge>
              </p>
            ) : null}
            {registry.attributes.length > 0 ? (
              <>
                <h3>{t('vehicleReport.registry.data')}</h3>
                <dl className="m-dl">
                  {registry.attributes.map((attribute) => (
                    <div className="m-dl__row" key={attribute.key}>
                      <dt>{t('attributes.' + attribute.key, { defaultValue: attribute.key })}</dt>
                      <dd>{attribute.value}</dd>
                    </div>
                  ))}
                </dl>
              </>
            ) : null}
            <h3>{t('vehicleReport.registry.encumbrances')}</h3>
            {registry.encumbrances.length === 0 ? (
              <p className="m-report-muted">{t('vehicleReport.registry.encumbrancesNone')}</p>
            ) : (
              <ul className="m-report-list">
                {registry.encumbrances.map((item, index) => (
                  <li key={index}>
                    <strong>{t('encumbrance.' + item.type, { defaultValue: item.type })}</strong>
                    {item.blocksTransfer ? (
                      <>
                        {' '}
                        <Badge tone="warning">{t('vehicleReport.registry.blocksTransfer')}</Badge>
                      </>
                    ) : null}
                    {item.collisionMention ? (
                      <>
                        {' '}
                        <Badge tone="warning">{t('vehicleReport.registry.collisionMention')}</Badge>
                      </>
                    ) : null}
                    {item.description ? (
                      <p className="m-report-quote">{item.description}</p>
                    ) : (
                      <p className="m-report-muted">{t('vehicleReport.registry.textRestricted')}</p>
                    )}
                  </li>
                ))}
              </ul>
            )}
          </>
        ) : null}
        <dl className="m-dl">
          <DatumRow label={t('vehicleReport.registry.transferCount')} datum={registry.transferCount} />
          <DatumRow label={t('vehicleReport.registry.registrationDate')} datum={registry.registrationDate} date />
          <DatumRow label={t('vehicleReport.registry.collisionAnnotation')} datum={registry.collisionAnnotation} />
          <DatumRow label={t('vehicleReport.registry.annotations')} datum={registry.annotations} />
        </dl>
        <p className="m-report-note">{t('vehicleReport.registry.notCovered')}</p>
      </Section>

      <Section id="vin" title={t('vehicleReport.section.vin')} meta={vin.meta}>
        <EmptyState meta={vin.meta} />
        {decoded ? (
          <>
            <p>{t('vehicleReport.vin.intro')}</p>
            <dl className="m-dl m-dl--two">
              {DECODED_FIELDS.filter((field) => decoded[field] !== null && decoded[field] !== '').map((field) => (
                <div className="m-dl__row" key={field}>
                  <dt>{t('vehicleReport.vin.field.' + field)}</dt>
                  <dd>{String(decoded[field])}</dd>
                </div>
              ))}
            </dl>
            {decoded.notes ? <p className="m-report-muted">{t('vehicleReport.vin.notes', { notes: decoded.notes })}</p> : null}
            <p className="m-report-note">
              {t('vehicleReport.vin.original')} {t('vehicleReport.vin.compare')}
            </p>
          </>
        ) : null}
      </Section>

      <Section id="retiros" title={t('vehicleReport.section.recalls')} meta={recalls.meta}>
        <Alert tone="info">{t('vehicleReport.recalls.usOnly')}</Alert>
        <EmptyState meta={recalls.meta} />
        {recalls.items.length > 0 ? (
          <>
            <p>
              {t('vehicleReport.recalls.intro', {
                vehicle: [recalls.make, recalls.model, recalls.modelYear].filter(Boolean).join(' '),
              })}{' '}
              <strong>{t('vehicleReport.recalls.count', { count: recalls.items.length })}</strong>.
            </p>
            <ul className="m-report-recalls">
              {recalls.items.map((recall) => (
                <li key={recall.campaignNumber} className="m-report-recall">
                  <p className="m-report-recall__head">
                    <strong>{recall.component ?? t('vehicleReport.recalls.campaign', { number: recall.campaignNumber })}</strong>
                    <span className="m-report-muted">
                      {t('vehicleReport.recalls.campaign', { number: recall.campaignNumber })}
                      {recall.reportDate ? ' · ' + t('vehicleReport.recalls.reported', { date: format.date(recall.reportDate) }) : ''}
                    </span>
                  </p>
                  {recall.parkIt ? <Badge tone="error">{t('vehicleReport.recalls.parkIt')}</Badge> : null}
                  {recall.parkOutside ? <Badge tone="warning">{t('vehicleReport.recalls.parkOutside')}</Badge> : null}
                  {recall.summary ? <p>{recall.summary}</p> : null}
                  {recall.consequence ? (
                    <p>
                      <strong>{t('vehicleReport.recalls.consequence')}:</strong> {recall.consequence}
                    </p>
                  ) : null}
                  {recall.remedy ? (
                    <p>
                      <strong>{t('vehicleReport.recalls.remedy')}:</strong> {recall.remedy}
                    </p>
                  ) : null}
                </li>
              ))}
            </ul>
            <p className="m-report-note">{t('vehicleReport.recalls.original')}</p>
          </>
        ) : null}
      </Section>

      <Section id="historial-eeuu" title={t('vehicleReport.section.usHistory')} meta={usHistory.meta}>
        <p>{t('vehicleReport.usHistory.intro')}</p>
        <EmptyState meta={usHistory.meta} />
        {usHistory.summary ? <p>{usHistory.summary}</p> : null}
        {usHistory.meta.status === 'NO_CONSULTADO' ? <p className="m-report-note">{t('vehicleReport.usHistory.optional')}</p> : null}
      </Section>

      <Section id="transito" title={t('vehicleReport.section.road')} meta={road.fines}>
        <h3>{t('vehicleReport.road.finesTitle')}</h3>
        <EmptyState meta={road.fines} />
        <h3>{t('vehicleReport.road.declaredTitle')}</h3>
        <MetaLine meta={road.declarations} />
        {road.declarations.status === 'DISPONIBLE' ? (
          <>
            <dl className="m-dl">
              <div className="m-dl__row">
                <dt>{t('vehicleReport.road.marchamo')}</dt>
                <dd>{yesNo(road.marchamoPaid, 'vehicleReport.road.paid', 'vehicleReport.road.notPaid')}</dd>
              </div>
              <div className="m-dl__row">
                <dt>{t('vehicleReport.road.rtv')}</dt>
                <dd>{yesNo(road.rtvCurrent, 'vehicleReport.road.current', 'vehicleReport.road.notCurrent')}</dd>
              </div>
            </dl>
            <p className="m-report-note">{t('vehicleReport.road.declaredNote')}</p>
          </>
        ) : (
          <EmptyState meta={road.declarations} />
        )}
        <h3>{t('vehicleReport.road.tiveTitle')}</h3>
        {road.technicalReview ? (
          <>
            <dl className="m-dl">
              <div className="m-dl__row">
                <dt>{t('vehicleReport.road.tiveOutcome')}</dt>
                <dd>
                  {road.technicalReview.outcome ? t('tive.outcome.' + road.technicalReview.outcome, { defaultValue: road.technicalReview.outcome }) : ''}{' '}
                  <Badge tone={road.technicalReview.current ? 'success' : 'warning'}>
                    {road.technicalReview.current ? t('vehicleReport.road.tiveCurrent') : t('vehicleReport.road.tiveExpired')}
                  </Badge>
                </dd>
              </div>
              <div className="m-dl__row">
                <dt>{t('vehicleReport.road.tiveDate')}</dt>
                <dd>{format.date(road.technicalReview.inspectionDate)}</dd>
              </div>
              <div className="m-dl__row">
                <dt>{t('vehicleReport.road.tiveValidUntil')}</dt>
                <dd>{format.date(road.technicalReview.validUntil)}</dd>
              </div>
              {road.technicalReview.odometerKm !== null ? (
                <div className="m-dl__row">
                  <dt>{t('vehicleReport.road.tiveOdometer')}</dt>
                  <dd>{format.number(road.technicalReview.odometerKm)} km</dd>
                </div>
              ) : null}
            </dl>
            <p className="m-report-note">{t('vehicleReport.road.tiveNote')}</p>
          </>
        ) : (
          <p className="m-report-muted">{t('vehicleReport.road.tiveNone')}</p>
        )}
      </Section>

      <Section id="historial" title={t('vehicleReport.section.history')} meta={history.meta}>
        <EmptyState meta={history.meta} />
        {history.meta.status === 'DISPONIBLE' ? <p>{t('vehicleReport.history.intro')}</p> : null}
        {history.mileageInconsistencies.length > 0 ? (
          <Alert tone="warning" title={t('vehicleReport.history.inconsistencyTitle')}>
            {history.mileageInconsistencies.map((item, index) => (
              <p key={index}>
                {t('vehicleReport.history.inconsistency', {
                  laterDate: format.date(item.later.at),
                  laterKm: format.number(item.later.km),
                  laterSource: t('vehicleReport.history.mileageSource.' + item.later.source).toLowerCase(),
                  drop: format.number(item.dropKm),
                  earlierKm: format.number(item.earlier.km),
                  earlierDate: format.date(item.earlier.at),
                  earlierSource: t('vehicleReport.history.mileageSource.' + item.earlier.source).toLowerCase(),
                })}
              </p>
            ))}
            <p>{t('vehicleReport.history.inconsistencyAdvice')}</p>
          </Alert>
        ) : null}
        {history.listings.length > 0 ? (
          <>
            <h3>{t('vehicleReport.history.listingsTitle')}</h3>
            <div className="m-table-wrap">
              <table className="m-table m-report-table">
                <thead>
                  <tr>
                    <th scope="col">{t('vehicleReport.history.col.listing')}</th>
                    <th scope="col">{t('vehicleReport.history.col.published')}</th>
                    <th scope="col">{t('vehicleReport.history.col.status')}</th>
                    <th scope="col">{t('vehicleReport.history.col.price')}</th>
                    <th scope="col">{t('vehicleReport.history.col.mileage')}</th>
                  </tr>
                </thead>
                <tbody>
                  {history.listings.map((listing, index) => (
                    <tr key={index}>
                      <th scope="row">
                        {listing.code ?? ''}
                        {listing.current ? (
                          <>
                            {' '}
                            <Badge tone="info">{t('vehicleReport.history.current')}</Badge>
                          </>
                        ) : null}
                      </th>
                      <td>{format.date(listing.publishedAt)}</td>
                      <td>
                        {listing.status === 'SOLD' && listing.soldAt
                          ? t('vehicleReport.history.sold', { date: format.date(listing.soldAt) })
                          : t('listingStatus.' + listing.status, { defaultValue: listing.status })}
                      </td>
                      <td>
                        {format.price(listing.price, listing.currency)}
                        {listing.previousPrice !== null && listing.price !== null && listing.priceDroppedAt ? (
                          <span className="m-report-table__sub">
                            {t(listing.previousPrice > listing.price ? 'vehicleReport.history.priceDrop' : 'vehicleReport.history.priceRise', {
                              from: format.price(listing.previousPrice, listing.currency),
                              date: format.date(listing.priceDroppedAt),
                            })}
                          </span>
                        ) : null}
                      </td>
                      <td>{listing.mileage !== null ? format.number(listing.mileage) + ' km' : ''}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </>
        ) : null}
        {history.mileage.length > 0 ? (
          <>
            <h3>{t('vehicleReport.history.mileageTitle')}</h3>
            <ul className="m-report-list">
              {history.mileage.map((point, index) => (
                <li key={index}>
                  {format.date(point.at)}: <strong>{format.number(point.km)} km</strong>{' '}
                  <span className="m-report-muted">({t('vehicleReport.history.mileageSource.' + point.source).toLowerCase()})</span>
                </li>
              ))}
            </ul>
            {history.mileageInconsistencies.length === 0 ? (
              <p className="m-report-muted">
                {history.mileage.length > 1 ? t('vehicleReport.history.consistent') : t('vehicleReport.history.onlyOne')}
              </p>
            ) : null}
          </>
        ) : null}
        {history.meta.status === 'DISPONIBLE' ? (
          <>
            <h3>{t('vehicleReport.history.inspectionsTitle')}</h3>
            {history.inspections.length === 0 ? (
              <p className="m-report-muted">{t('vehicleReport.history.inspectionsNone')}</p>
            ) : (
              <ul className="m-report-list">
                {history.inspections.map((inspection, index) => (
                  <li key={index}>
                    <strong>
                      {t('vehicleReport.history.inspection', {
                        date: format.date(inspection.date),
                        level: inspection.level ? t('inspectionLevel.' + inspection.level, { defaultValue: inspection.level }) : '',
                      })}
                    </strong>
                    <p>
                      {inspection.fails + inspection.attentions + inspection.damages > 0
                        ? t('vehicleReport.history.findings', {
                            fails: inspection.fails,
                            attentions: inspection.attentions,
                            damages: inspection.damages,
                          })
                        : t('vehicleReport.history.findingsNone')}
                    </p>
                    {inspection.categories.length > 0 ? (
                      <p>
                        {t('vehicleReport.history.categories', {
                          list: inspection.categories
                            .map((category) => t('checklistCategory.' + category, { defaultValue: category }))
                            .join(', '),
                        })}
                      </p>
                    ) : null}
                  </li>
                ))}
              </ul>
            )}
          </>
        ) : null}
        {history.seal ? (
          <p>
            <strong>{t('vehicleReport.history.sealTitle')}:</strong>{' '}
            {t('trustSeal.status.' + history.seal.status, { defaultValue: history.seal.status })}
          </p>
        ) : null}
      </Section>

      <Section id="kilometraje" title={t('vehicleReport.section.mileage')} meta={healthyMileage.meta}>
        <HealthyMileageSummary
          healthy={healthyMileage}
          history={history.mileage}
          inconsistencies={history.mileageInconsistencies}
          seller={report.context === 'LISTING' && report.audience === 'OWNER'}
        />
      </Section>

      <Section id="precio" title={t('vehicleReport.section.cost')} meta={cost.meta}>
        <h3>{t('vehicleReport.cost.fairTitle')}</h3>
        {fair && hasRange ? (
          <>
            <p className="m-report-range">
              {t('vehicleReport.cost.fairRange', {
                low: format.price(fair.low, fair.currency),
                high: format.price(fair.high, fair.currency),
              })}
            </p>
            <PricePositionBar
              data={{
                price: fair.price,
                low: fair.low,
                high: fair.high,
                currency: fair.currency,
                position: fair.position,
                confidenceLevel: fair.confidenceLevel,
                comparables: fair.comparables,
              }}
            />
          </>
        ) : fair ? (
          <p className="m-report-muted">
            {t('vehicleReport.cost.fairStatus.' + fair.status, { defaultValue: t('vehicleReport.reason.NO_PRICING_DATA') })}
          </p>
        ) : (
          <p className="m-report-muted">
            {publishedListingId ? t('vehicleReport.reason.NO_PRICING_DATA') : t('vehicleReport.cost.fairOnlyPublished')}
          </p>
        )}
        {publishedListingId ? (
          <>
            <h3>{t('vehicleReport.price.title')}</h3>
            <MarketScatterPanel listingId={publishedListingId} />
          </>
        ) : null}
        <h3>{t('vehicleReport.cost.runningTitle')}</h3>
        {cost.runningCost ? (
          <>
            <dl className="m-dl">
              {cost.runningCost.kmPerLiter !== null ? (
                <div className="m-dl__row">
                  <dt>{t('vehicleReport.cost.kmPerLiter')}</dt>
                  <dd>{t('vehicleReport.cost.kmPerLiterValue', { value: format.number(cost.runningCost.kmPerLiter) })}</dd>
                </div>
              ) : null}
              {cost.runningCost.maintenancePerYear !== null ? (
                <div className="m-dl__row">
                  <dt>{t('vehicleReport.cost.maintenance')}</dt>
                  <dd>{format.price(cost.runningCost.maintenancePerYear, cost.runningCost.currency)}</dd>
                </div>
              ) : null}
            </dl>
            {cost.runningCost.kmPerLiter !== null && cost.runningCost.consumptionSource === 'EPA' ? (
              <p className="m-report-note">
                {t(cost.runningCost.approximate ? 'runningCosts.reportEpaApprox' : 'runningCosts.reportEpa')}
              </p>
            ) : null}
            {cost.runningCost.sourceName ? (
              <p className="m-report-note">
                {t('vehicleReport.cost.runningSource', {
                  source: cost.runningCost.sourceName,
                  date: format.date(cost.runningCost.sourceDate),
                })}
              </p>
            ) : null}
          </>
        ) : (
          <p className="m-report-muted">{t('vehicleReport.cost.runningNone')}</p>
        )}
        {cost.withoutSource.length > 0 ? (
          <>
            <h3>{t('vehicleReport.cost.withoutSourceTitle')}</h3>
            <ul className="m-report-list">
              {cost.withoutSource.map((code) => (
                <li key={code}>{t('vehicleReport.cost.withoutSource.' + code, { defaultValue: code })}</li>
              ))}
            </ul>
            <p className="m-report-note">{t('vehicleReport.cost.withoutSourceNote')}</p>
          </>
        ) : null}
      </Section>
    </article>
  );
}
