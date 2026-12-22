import { useId } from 'react';
import { useTranslation } from 'react-i18next';
import type { HealthyMileage, ReportMileageInconsistency, ReportMileagePoint } from '@motoria/api';
import { useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { niceTicks, scale, useElementWidth } from './chartMath';

const MS_PER_YEAR = 365.25 * 24 * 3600 * 1000;

export interface TrajectoryPoint {
  age: number;
  km: number;
  at: string;
  source: ReportMileagePoint['source'];
  /** Este punto tiene menos kilómetros que uno anterior. */
  drop: boolean;
}

/**
 * Historial de kilometrajes como trayectoria (edad, km). La edad de cada lectura se cuenta hacia atrás desde la edad
 * de hoy que calcula el servidor. `now` se pasa en las pruebas.
 */
export function trajectory(
  healthy: Pick<HealthyMileage, 'ageYears'>,
  history: ReportMileagePoint[],
  inconsistencies: ReportMileageInconsistency[],
  now: number = Date.now(),
): TrajectoryPoint[] {
  if (healthy.ageYears === null) return [];
  const drops = new Set(inconsistencies.map((item) => item.later.at + '|' + item.later.km));
  return [...history]
    .sort((a, b) => a.at.localeCompare(b.at))
    .map((point) => ({
      age: Math.max(0, healthy.ageYears! - (now - new Date(point.at).getTime()) / MS_PER_YEAR),
      km: point.km,
      at: point.at,
      source: point.source,
      drop: drops.has(point.at + '|' + point.km),
    }));
}

/**
 * Gráfica propia (SVG) del kilometraje esperado según la edad: banda del rango esperado, línea del kilometraje típico,
 * el vehículo y, si hay historial, su trayectoria con las bajas resaltadas. Un solo eje, sin librerías.
 */
export function HealthyMileageChart({
  healthy,
  history = [],
  inconsistencies = [],
}: {
  healthy: HealthyMileage;
  history?: ReportMileagePoint[];
  inconsistencies?: ReportMileageInconsistency[];
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const titleId = useId();
  const descId = useId();
  const { ref, width } = useElementWidth<HTMLDivElement>(640);
  if (healthy.band.length < 2) return null;

  const compact = width < 480;
  const height = compact ? 260 : 320;
  const margin = { top: 16, right: compact ? 14 : 24, bottom: 44, left: compact ? 58 : 58 };
  const path = trajectory(healthy, history, inconsistencies);
  const hasVehicle = healthy.km !== null && healthy.ageYears !== null;
  // El punto del vehículo es la última lectura: la trayectoria anterior no lo repite.
  const earlier = hasVehicle ? path.slice(0, -1) : path;
  const hasDrop = path.some((point) => point.drop);

  const maxAge = healthy.band[healthy.band.length - 1].ageYears;
  const maxKm = Math.max(
    healthy.band[healthy.band.length - 1].high,
    healthy.km ?? 0,
    ...path.map((point) => point.km),
  );
  const yTicks = niceTicks(maxKm * 1.04, compact ? 4 : 5);
  const yMax = yTicks[yTicks.length - 1];
  const x = scale(0, maxAge, margin.left, width - margin.right);
  const y = scale(0, yMax, height - margin.bottom, margin.top);
  const xStep = maxAge / (compact ? 5 : 8) > 2 ? 5 : maxAge / (compact ? 5 : 8) > 1 ? 2 : 1;
  const xTicks: number[] = [];
  for (let age = 0; age <= maxAge; age += xStep) xTicks.push(age);

  const upper = healthy.band.map((point) => x(point.ageYears) + ',' + y(point.high));
  const lower = [...healthy.band].reverse().map((point) => x(point.ageYears) + ',' + y(point.low));
  const medianLine = healthy.band.map((point) => x(point.ageYears) + ',' + y(point.median)).join(' ');

  const conclusion = hasVehicle
    ? t('vehicleReport.mileage.chart.altVehicle', {
        km: format.number(healthy.km),
        age: format.number(Math.round(healthy.ageYears!)),
        class: healthy.classification ? t('vehicleReport.mileage.class.' + healthy.classification).toLowerCase() : '',
        low: format.number(healthy.low),
        high: format.number(healthy.high),
        median: format.number(healthy.median),
      })
    : t('vehicleReport.mileage.chart.altNoVehicle');
  const alt =
    t('vehicleReport.mileage.chart.alt', { conclusion }) + (hasDrop ? ' ' + t('vehicleReport.mileage.chart.altDrop') : '');
  const thousands = (value: number) =>
    value === 0 ? '0' : t('vehicleReport.mileage.chart.thousands', { value: format.number(value / 1000) });
  const labelLeft = hasVehicle && x(healthy.ageYears!) > width * 0.62;

  const all = hasVehicle ? [...earlier, path[path.length - 1] ?? null].filter(Boolean) as TrajectoryPoint[] : earlier;

  return (
    <figure className="m-hm-chart">
      <div ref={ref} className="m-hm-chart__plot" style={{ height }}>
        <svg width={width} height={height} viewBox={'0 0 ' + width + ' ' + height} role="img" aria-labelledby={titleId + ' ' + descId}>
          <title id={titleId}>{t('vehicleReport.mileage.chart.title')}</title>
          <desc id={descId}>{alt}</desc>
          {yTicks.map((tick) => (
            <g key={'y' + tick}>
              <line className="m-chart__grid" x1={margin.left} x2={width - margin.right} y1={y(tick)} y2={y(tick)} />
              <text className="m-chart__tick" x={margin.left - 8} y={y(tick)} textAnchor="end" dominantBaseline="middle">
                {thousands(tick)}
              </text>
            </g>
          ))}
          {xTicks.map((tick) => (
            <text key={'x' + tick} className="m-chart__tick" x={x(tick)} y={height - margin.bottom + 16} textAnchor="middle">
              {tick}
            </text>
          ))}
          <line className="m-chart__axis" x1={margin.left} x2={width - margin.right} y1={y(0)} y2={y(0)} />
          <text className="m-chart__axis-label" x={(margin.left + width - margin.right) / 2} y={height - 6} textAnchor="middle">
            {t('vehicleReport.mileage.chart.axisAge')}
          </text>

          <polygon className="m-hm-chart__band" points={[...upper, ...lower].join(' ')} data-testid="hm-band" />
          <polyline className="m-hm-chart__median" points={medianLine} data-testid="hm-median" />

          {all.length > 1
            ? all.slice(1).map((point, index) => {
                const from = all[index];
                return (
                  <line
                    key={'seg' + index}
                    className={'m-hm-chart__path' + (point.drop ? ' m-hm-chart__path--drop' : '')}
                    data-testid={point.drop ? 'hm-drop' : 'hm-segment'}
                    x1={x(from.age)}
                    y1={y(from.km)}
                    x2={x(point.age)}
                    y2={y(point.km)}
                  />
                );
              })
            : null}
          {earlier.map((point, index) => {
            const title = (
              <title>
                {t('vehicleReport.mileage.chart.pointTitle', {
                  label: t('vehicleReport.history.mileageSource.' + point.source),
                  km: format.number(point.km),
                  date: format.date(point.at),
                })}
              </title>
            );
            // La lectura de la tarjeta de revisión técnica se distingue por la forma (rombo), no solo por el color.
            return point.source === 'TECHNICAL_REVIEW' ? (
              <rect
                key={'h' + index}
                className="m-hm-chart__review"
                data-testid="hm-review"
                x={x(point.age) - 5.5}
                y={y(point.km) - 5.5}
                width={11}
                height={11}
                transform={'rotate(45 ' + x(point.age) + ' ' + y(point.km) + ')'}
              >
                {title}
              </rect>
            ) : (
              <circle key={'h' + index} className="m-hm-chart__history" data-testid="hm-history" cx={x(point.age)} cy={y(point.km)} r={5}>
                {title}
              </circle>
            );
          })}
          {hasVehicle ? (
            <g data-testid="hm-vehicle">
              <circle
                className="m-hm-chart__vehicle"
                cx={x(healthy.ageYears!)}
                cy={y(healthy.km!)}
                r={7}
              >
                <title>
                  {t('vehicleReport.mileage.chart.vehicle') + ': ' + t('vehicleReport.mileage.km', { km: format.number(healthy.km) })}
                </title>
              </circle>
              <text
                className="m-chart__label"
                x={x(healthy.ageYears!) + (labelLeft ? -12 : 12)}
                y={y(healthy.km!)}
                textAnchor={labelLeft ? 'end' : 'start'}
                dominantBaseline="middle"
              >
                {t('vehicleReport.mileage.chart.vehicle')}
              </text>
            </g>
          ) : null}
        </svg>
      </div>
      <figcaption className="m-chart__legend">
        <span className="m-chart__key">
          <span className="m-chart__swatch m-chart__swatch--band" aria-hidden="true" />
          {t('vehicleReport.mileage.chart.band')}
        </span>
        <span className="m-chart__key">
          <span className="m-chart__swatch m-chart__swatch--median" aria-hidden="true" />
          {t('vehicleReport.mileage.chart.median')}
        </span>
        {hasVehicle ? (
          <span className="m-chart__key">
            <span className="m-chart__swatch m-chart__swatch--vehicle" aria-hidden="true" />
            {t('vehicleReport.mileage.chart.vehicle')}
          </span>
        ) : null}
        {earlier.some((point) => point.source !== 'TECHNICAL_REVIEW') ? (
          <span className="m-chart__key">
            <span className="m-chart__swatch m-chart__swatch--history" aria-hidden="true" />
            {t('vehicleReport.mileage.chart.history')}
          </span>
        ) : null}
        {earlier.some((point) => point.source === 'TECHNICAL_REVIEW') ? (
          <span className="m-chart__key">
            <span className="m-chart__swatch m-chart__swatch--review" aria-hidden="true" />
            {t('vehicleReport.mileage.chart.review')}
          </span>
        ) : null}
        {hasDrop ? (
          <span className="m-chart__key">
            <span className="m-chart__swatch m-chart__swatch--drop" aria-hidden="true" />
            {t('vehicleReport.mileage.chart.drop')}
          </span>
        ) : null}
      </figcaption>
      <details className="m-chart__data">
        <summary>{t('vehicleReport.mileage.chart.tableTitle')}</summary>
        <div className="m-table-wrap">
          <table className="m-table">
            <thead>
              <tr>
                <th scope="col">{t('vehicleReport.mileage.chart.tableAge')}</th>
                <th scope="col">{t('vehicleReport.mileage.chart.tableLow')}</th>
                <th scope="col">{t('vehicleReport.mileage.chart.tableMedian')}</th>
                <th scope="col">{t('vehicleReport.mileage.chart.tableHigh')}</th>
              </tr>
            </thead>
            <tbody>
              {healthy.band
                .filter((point) => point.ageYears > 0)
                .map((point) => (
                  <tr key={point.ageYears}>
                    <th scope="row">{point.ageYears}</th>
                    <td>{format.number(point.low)} km</td>
                    <td>{format.number(point.median)} km</td>
                    <td>{format.number(point.high)} km</td>
                  </tr>
                ))}
            </tbody>
          </table>
        </div>
      </details>
    </figure>
  );
}
