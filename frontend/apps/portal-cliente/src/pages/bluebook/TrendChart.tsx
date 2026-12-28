import { useId } from 'react';
import { useTranslation } from 'react-i18next';
import type { BluebookTrend } from '@motoria/api';
import { useFormat } from '@motoria/ui';
import { niceRangeTicks, scale, useElementWidth } from '../report/chartMath';

const DAY_MS = 24 * 60 * 60 * 1000;

/** Fecha «2026-12-22» como instante UTC a medianoche: solo interesa la distancia en días. */
function dayOf(date: string): number {
  return Date.parse(date + 'T00:00:00Z');
}

/**
 * Tendencia del precio mediano (add-bluebook): línea en SVG propio, sin librerías. Un solo trazo, así que no lleva
 * leyenda; el último punto («Hoy») va rotulado. Debajo, el mismo contenido en texto y en una tabla, para quien no ve
 * la gráfica. Con menos de dos fechas no hay línea que dibujar: lo dice quien la usa.
 */
export function TrendChart({ trend, vehicle }: { trend: BluebookTrend; vehicle: string }) {
  const { t, i18n } = useTranslation();
  const format = useFormat('CRC');
  const titleId = useId();
  const descId = useId();
  const { ref, width } = useElementWidth<HTMLDivElement>(640);
  const series = trend.series;
  if (series.length < 2) return null;

  const compact = width < 480;
  const height = compact ? 220 : 260;
  const margin = { top: 18, right: compact ? 40 : 52, bottom: 34, left: compact ? 50 : 62 };
  const medians = series.map((point) => point.median);
  const min = Math.min(...medians);
  const max = Math.max(...medians);
  const pad = Math.max((max - min) * 0.15, max * 0.01);
  const yTicks = niceRangeTicks(min - pad, max + pad, compact ? 3 : 4);
  const first = dayOf(series[0].date);
  const last = dayOf(series[series.length - 1].date);
  const x = scale(first, last, margin.left, width - margin.right);
  const y = scale(yTicks[0], yTicks[yTicks.length - 1], height - margin.bottom, margin.top);
  const path = series.map((point, index) => (index === 0 ? 'M' : 'L') + x(dayOf(point.date)).toFixed(1) + ' ' + y(point.median).toFixed(1)).join(' ');

  // Marcas del eje X: el primer día de cada mes dentro del rango (cada dos meses si no caben).
  const months: number[] = [];
  const cursor = new Date(first);
  cursor.setUTCDate(1);
  cursor.setUTCMonth(cursor.getUTCMonth() + 1);
  while (cursor.getTime() < last - 10 * DAY_MS) {
    months.push(cursor.getTime());
    cursor.setUTCMonth(cursor.getUTCMonth() + 1);
  }
  const everyOther = months.length > (compact ? 3 : 7);
  const monthLabel = new Intl.DateTimeFormat(i18n.language === 'en' ? 'en-US' : 'es-CR', { month: 'short', timeZone: 'UTC' });
  const end = series[series.length - 1];
  const price = (value: number) => format.price(value, 'CRC');
  const alt = t('bluebook.trend.alt', {
    count: series.length,
    from: format.date(series[0].date),
    to: format.date(end.date),
    first: price(series[0].median),
    last: price(end.median),
    min: price(min),
    max: price(max),
  });

  return (
    <figure className="m-bb-trend">
      <div ref={ref} className="m-bb-trend__plot" style={{ height }}>
        <svg width={width} height={height} viewBox={'0 0 ' + width + ' ' + height} role="img" aria-labelledby={titleId + ' ' + descId}>
          <title id={titleId}>{t('bluebook.trend.chartTitle', { vehicle })}</title>
          <desc id={descId}>{alt}</desc>
          {yTicks.map((tick) => (
            <g key={'y' + tick}>
              <line className="m-chart__grid" x1={margin.left} x2={width - margin.right} y1={y(tick)} y2={y(tick)} />
              <text className="m-chart__tick" x={margin.left - 8} y={y(tick)} textAnchor="end" dominantBaseline="middle">
                {t('bluebook.trend.millions', { value: format.number(Math.round(tick / 10000) / 100) })}
              </text>
            </g>
          ))}
          {months.map((month, index) =>
            everyOther && index % 2 === 1 ? null : (
              <text key={'x' + month} className="m-chart__tick" x={x(month)} y={height - margin.bottom + 18} textAnchor="middle">
                {monthLabel.format(new Date(month))}
              </text>
            ),
          )}
          <line className="m-chart__axis" x1={margin.left} x2={width - margin.right} y1={height - margin.bottom} y2={height - margin.bottom} />
          <path className="m-bb-trend__line" d={path} data-testid="trend-line" />
          {series.map((point, index) => (
            <circle
              key={point.date}
              className={index === series.length - 1 ? 'm-bb-trend__today' : 'm-bb-trend__dot'}
              cx={x(dayOf(point.date))}
              cy={y(point.median)}
              r={index === series.length - 1 ? 5 : 7}
            >
              <title>{t('bluebook.trend.pointTitle', { date: format.date(point.date), price: price(point.median), count: point.listings })}</title>
            </circle>
          ))}
          <text className="m-chart__label" x={x(last) + 9} y={y(end.median)} dominantBaseline="middle">
            {t('bluebook.trend.today')}
          </text>
        </svg>
      </div>
      <p className="m-scatter__summary">{alt}</p>
      <details className="m-chart__data">
        <summary>{t('bluebook.trend.tableTitle')}</summary>
        <div className="m-table-wrap">
          <table className="m-table">
            <thead>
              <tr>
                <th scope="col">{t('bluebook.trend.tableDate')}</th>
                <th scope="col">{t('bluebook.trend.tableMedian')}</th>
                <th scope="col">{t('bluebook.trend.tableListings')}</th>
              </tr>
            </thead>
            <tbody>
              {series.map((point) => (
                <tr key={point.date}>
                  <td>{format.date(point.date)}</td>
                  <td>{price(point.median)}</td>
                  <td>{point.listings}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </figure>
  );
}
