import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  useListingRunningCosts,
  type MaintenancePlanLine,
  type RunningCosts,
  type RunningCostsConsumption,
  type RunningCostsFuelCost,
  type RunningCostsMaintenance,
} from '@motoria/api';
import { Badge, Card, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import './running-costs.css';

// «Costo de uso estimado» de la ficha (add-costo-de-uso): consumo de referencia en ciudad, carretera y combinado,
// gasto mensual de combustible con sus supuestos a la vista y mantenimiento por servicio según los talleres aliados.
// Cada parte se muestra solo si Motoria tiene una fuente; si no, lo dice. Nunca «dato del fabricante».

type Glyph = 'city' | 'highway' | 'combined' | 'plug' | 'wallet' | 'wrench';

const GLYPHS: Record<Glyph, ReactNode> = {
  city: <path d="M3 21h18M5 21V8l5-3v16M10 21V11h6v10M16 21v-7h3v7M7 10v0M7 13v0M7 16v0M13 14v0M13 17v0" />,
  highway: <path d="M7 21 10 3M17 21 14 3M12 5v2M12 10v3M12 16v3" />,
  combined: <path d="M4 17a8 8 0 1 1 16 0M12 17l4-6M4 20h16M7.5 11.5l1 1M12 8v1.5" />,
  plug: <path d="M9 3v5M15 3v5M6 8h12v3a6 6 0 0 1-12 0zM12 17v4" />,
  wallet: (
    <>
      <path d="M3 7a2 2 0 0 1 2-2h12v4M3 7v10a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V11a2 2 0 0 0-2-2H5a2 2 0 0 1-2-2z" />
      <path d="M16.5 14h.5" />
    </>
  ),
  wrench: <path d="M14.5 6.5a4 4 0 0 0-5.3 5.3L3 18l3 3 6.2-6.2a4 4 0 0 0 5.3-5.3L15 12l-3-3z" />,
};

function Icon({ name }: { name: Glyph }) {
  return (
    <svg
      className="m-usecost__icon"
      viewBox="0 0 24 24"
      width="24"
      height="24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      focusable="false"
    >
      {GLYPHS[name]}
    </svg>
  );
}

/** Tarjeta de la ficha: pide el costo de uso del anuncio publicado y no ocupa lugar mientras carga o si falla. */
export function RunningCostsCard({ listingId, modelYear }: { listingId: string; modelYear?: number | null }) {
  const costs = useListingRunningCosts(listingId);
  if (!costs.data) return null;
  return <RunningCostsView costs={costs.data} modelYear={modelYear ?? null} />;
}

export function RunningCostsView({ costs, modelYear }: { costs: RunningCosts; modelYear: number | null }) {
  const { t } = useTranslation();
  return (
    <Card title={t('runningCosts.title')}>
      <div className="m-usecost" data-testid="running-costs">
        <p className="m-usecost__lead">{t('runningCosts.subtitle')}</p>
        <ConsumptionBlock consumption={costs.consumption} modelYear={modelYear} />
        {costs.consumption ? <FuelCostBlock cost={costs.fuelCost} fuel={costs.fuel} /> : null}
        <MaintenanceBlock maintenance={costs.maintenance} listingId={costs.listingId} />
      </div>
    </Card>
  );
}

function ConsumptionBlock({
  consumption,
  modelYear,
}: {
  consumption: RunningCostsConsumption | null;
  modelYear: number | null;
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  if (!consumption) {
    return (
      <section className="m-usecost__section" aria-labelledby="usecost-consumption">
        <h3 id="usecost-consumption">{t('runningCosts.consumption.title')}</h3>
        <p className="m-usecost__empty">{t('runningCosts.consumption.none')}</p>
      </section>
    );
  }
  const electricOnly = consumption.combinedKml === null && consumption.kwhPer100Km !== null;
  const figures: { key: string; icon: Glyph; label: string; kml: number | null; l100: number | null }[] = [
    { key: 'city', icon: 'city', label: t('runningCosts.consumption.city'), kml: consumption.cityKml, l100: consumption.cityL100 },
    {
      key: 'highway',
      icon: 'highway',
      label: t('runningCosts.consumption.highway'),
      kml: consumption.highwayKml,
      l100: consumption.highwayL100,
    },
    {
      key: 'combined',
      icon: 'combined',
      label: t('runningCosts.consumption.combined'),
      kml: consumption.combinedKml,
      l100: consumption.combinedL100,
    },
  ].filter((figure) => figure.kml !== null) as never;
  const epa = consumption.source === 'EPA';
  // La nota de la coincidencia: por el año más cercano, por el nivel o por haberse encontrado con un nombre más corto.
  const levelNote = !epa
    ? null
    : consumption.matchLevel === 'NEAREST_YEAR'
      ? t('runningCosts.consumption.level.NEAREST_YEAR', { year: consumption.referenceYear ?? modelYear ?? '' })
      : consumption.matchLevel && consumption.matchLevel !== 'EXACT'
        ? t('runningCosts.consumption.level.' + consumption.matchLevel)
        : consumption.approximate
          ? t('runningCosts.consumption.approximateModel')
          : t('runningCosts.consumption.level.EXACT');
  return (
    <section className="m-usecost__section" aria-labelledby="usecost-consumption">
      <div className="m-usecost__heading">
        <h3 id="usecost-consumption">
          {t(electricOnly ? 'runningCosts.consumption.electricTitle' : 'runningCosts.consumption.title')}
        </h3>
        {epa ? (
          <Badge tone={consumption.approximate ? 'warning' : 'info'}>
            {t(consumption.approximate ? 'runningCosts.consumption.approximate' : 'runningCosts.consumption.equivalent')}
          </Badge>
        ) : null}
      </div>
      <ul className="m-usecost__figures">
        {figures.map((figure) => (
          <li key={figure.key} className={'m-usecost__figure m-usecost__figure--' + figure.key}>
            <Icon name={figure.icon} />
            <span className="m-usecost__label">{figure.label}</span>
            <strong className="m-usecost__value">
              {t('runningCosts.consumption.kml', { value: format.number(figure.kml) })}
            </strong>
            {figure.l100 !== null ? (
              <span className="m-usecost__alt">{t('runningCosts.consumption.l100', { value: format.number(figure.l100) })}</span>
            ) : null}
          </li>
        ))}
        {consumption.kwhPer100Km !== null ? (
          <li className="m-usecost__figure m-usecost__figure--plug">
            <Icon name="plug" />
            <span className="m-usecost__label">{t('runningCosts.consumption.electricTitle')}</span>
            <strong className="m-usecost__value">
              {t('runningCosts.consumption.kwh', { value: format.number(consumption.kwhPer100Km) })}
            </strong>
          </li>
        ) : null}
      </ul>
      {levelNote ? <p className="m-usecost__note">{levelNote}</p> : null}
      <p className="m-usecost__source" data-testid="running-costs-source">
        {epa
          ? t('runningCosts.consumption.sourceEpa')
          : t('runningCosts.consumption.sourceAdmin', {
              source: consumption.sourceName ?? '',
              date: format.date(consumption.sourceDate),
            })}
      </p>
    </section>
  );
}

/**
 * Un gasto estimado no se muestra con precisión falsa («₡77 434 al mes»): se redondea a la unidad que el supuesto
 * permite sostener (miles en colones, unidades en dólares y demás monedas) y el texto dice «Cerca de».
 */
export function roundEstimate(amount: number, currency: string): number {
  const step = currency === 'CRC' ? 1000 : 1;
  return Math.round(amount / step) * step;
}

function FuelCostBlock({ cost, fuel }: { cost: RunningCostsFuelCost | null; fuel: string | null }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  if (!cost) {
    return (
      <section className="m-usecost__section" aria-labelledby="usecost-fuel">
        <h3 id="usecost-fuel">{t('runningCosts.fuelCost.title')}</h3>
        <p className="m-usecost__empty">
          {t(fuel === 'PLUG_IN_HYBRID' ? 'runningCosts.fuelCost.plugIn' : 'runningCosts.fuelCost.noPrice')}
        </p>
      </section>
    );
  }
  return (
    <section className="m-usecost__section" aria-labelledby="usecost-fuel">
      <h3 id="usecost-fuel">{t('runningCosts.fuelCost.title')}</h3>
      <div className="m-usecost__money">
        <Icon name="wallet" />
        <div>
          <p className="m-usecost__monthly">
            {t('runningCosts.fuelCost.monthly', { amount: format.price(roundEstimate(cost.monthly, cost.currency), cost.currency) })}
          </p>
          <p className="m-usecost__yearly">
            {t('runningCosts.fuelCost.yearly', { amount: format.price(roundEstimate(cost.yearly, cost.currency), cost.currency) })}
          </p>
        </div>
      </div>
      <div className="m-usecost__assumptions">
        <p className="m-usecost__assumptions-title">{t('runningCosts.fuelCost.assumptions')}</p>
        <ul>
          <li>{t('runningCosts.fuelCost.annualKm', { km: format.number(cost.annualKm) })}</li>
          <li>
            {t('runningCosts.fuelCost.price.' + cost.fuel, { price: format.price(cost.pricePerUnit, cost.currency) })}
            {cost.priceDate ? ' ' + t('runningCosts.fuelCost.priceDate', { date: format.date(cost.priceDate) }) : ''}
            {cost.priceSource ? ' ' + t('runningCosts.fuelCost.priceSource', { source: cost.priceSource }) : ''}
          </li>
          <li>{t('runningCosts.fuelCost.consumption')}</li>
        </ul>
      </div>
    </section>
  );
}

function intervalText(line: MaintenancePlanLine, t: (key: string, options?: Record<string, unknown>) => string, km: string) {
  const byKm = line.intervalKm !== null ? t('runningCosts.maintenance.everyKm', { km }) : null;
  const byMonths =
    line.intervalMonths !== null ? t('runningCosts.maintenance.everyMonths', { count: line.intervalMonths }) : null;
  if (byKm && byMonths) {
    return t('runningCosts.maintenance.everyBoth', { km: byKm, months: byMonths.charAt(0).toLowerCase() + byMonths.slice(1) });
  }
  return byKm ?? byMonths ?? '';
}

function MaintenanceBlock({ maintenance, listingId }: { maintenance: RunningCostsMaintenance; listingId: string }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const hasServices = maintenance.services.length > 0;
  return (
    <section className="m-usecost__section" aria-labelledby="usecost-maintenance">
      <div className="m-usecost__heading">
        <h3 id="usecost-maintenance">
          <Icon name="wrench" /> {t('runningCosts.maintenance.title')}
        </h3>
      </div>
      {hasServices ? (
        <>
          <p className="m-usecost__note">
            {maintenance.vehicleSize
              ? t('runningCosts.maintenance.intro', { size: t('carServices.size.' + maintenance.vehicleSize) })
              : t('runningCosts.maintenance.introNoSize')}
          </p>
          <table className="m-usecost__table">
            <caption className="m-visually-hidden">{t('runningCosts.maintenance.caption')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('runningCosts.maintenance.service')}</th>
                <th scope="col">{t('runningCosts.maintenance.typical')}</th>
                <th scope="col">{t('runningCosts.maintenance.range')}</th>
                <th scope="col">{t('runningCosts.maintenance.workshops')}</th>
              </tr>
            </thead>
            <tbody>
              {maintenance.services.map((service) => (
                <tr key={service.kind}>
                  <th scope="row">{t('carServices.maintenanceKind.' + service.kind)}</th>
                  <td data-label={t('runningCosts.maintenance.typical')}>
                    <strong>{format.price(service.median, service.currency)}</strong>
                  </td>
                  <td data-label={t('runningCosts.maintenance.range')}>
                    {t('runningCosts.maintenance.rangeValue', {
                      min: format.price(service.min, service.currency),
                      max: format.price(service.max, service.currency),
                    })}
                  </td>
                  <td data-label={t('runningCosts.maintenance.workshops')}>
                    {t('runningCosts.maintenance.workshopsValue', { count: service.workshops })}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <p className="m-usecost__note">
            {t('runningCosts.maintenance.typicalHint')} {t('runningCosts.maintenance.disclaimer')}
          </p>
        </>
      ) : (
        <p className="m-usecost__empty" data-testid="running-costs-no-maintenance">
          <strong>{t('runningCosts.maintenance.none')}</strong>{' '}
          {t('runningCosts.maintenance.noneHint', { count: maintenance.minWorkshops })}
        </p>
      )}
      {maintenance.withheld > 0 ? (
        <p className="m-usecost__note">{t('runningCosts.maintenance.withheld', { count: maintenance.withheld })}</p>
      ) : null}
      {maintenance.plan.length > 0 ? (
        <>
          <h4 className="m-usecost__subheading">{t('runningCosts.maintenance.planTitle')}</h4>
          <table className="m-usecost__table">
            <caption className="m-visually-hidden">{t('runningCosts.maintenance.planCaption')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('runningCosts.maintenance.service')}</th>
                <th scope="col">{t('runningCosts.maintenance.interval')}</th>
                <th scope="col">{t('runningCosts.maintenance.cost')}</th>
              </tr>
            </thead>
            <tbody>
              {maintenance.plan.map((line) => (
                <tr key={line.kind}>
                  <th scope="row">
                    {t('carServices.maintenanceKind.' + line.kind)}
                    <span className="m-usecost__alt">
                      {t('runningCosts.maintenance.scope.' + line.scope)} ·{' '}
                      {t('runningCosts.maintenance.planSource', {
                        source: line.sourceName,
                        date: format.date(line.sourceDate),
                      })}
                    </span>
                  </th>
                  <td data-label={t('runningCosts.maintenance.interval')}>
                    {intervalText(line, t, format.number(line.intervalKm))}
                  </td>
                  <td data-label={t('runningCosts.maintenance.cost')}>
                    {line.costMin === line.costMax
                      ? format.price(line.costMin, line.currency)
                      : t('runningCosts.maintenance.rangeValue', {
                          min: format.price(line.costMin, line.currency),
                          max: format.price(line.costMax, line.currency),
                        })}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </>
      ) : null}
      {maintenance.yearly ? (
        <p className="m-usecost__note">
          {t('runningCosts.maintenance.yearly', {
            amount: format.price(maintenance.yearly.amount, maintenance.yearly.currency),
            source: maintenance.yearly.sourceName,
            date: format.date(maintenance.yearly.sourceDate),
          })}
        </p>
      ) : null}
      <p className="m-usecost__cta">
        <Link className="m-btn m-btn--secondary" to={'/servicios/mantenimiento?anuncio=' + encodeURIComponent(listingId)}>
          {t('runningCosts.maintenance.quote')}
        </Link>
      </p>
    </section>
  );
}
