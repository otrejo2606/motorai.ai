import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useMarketPoints, type MarketPoint, type MarketPoints } from '@motoria/api';
import { Loading, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { fairPricePosition } from '../search/fairPriceMeter';
import { median, niceRangeTicks, scale, useElementWidth } from './chartMath';
import './report.css';

export interface PriceBarData {
  price: number | null;
  low: number | null;
  high: number | null;
  currency: string | null;
  position: 'BELOW' | 'WITHIN' | 'ABOVE' | null;
  confidenceLevel?: 'HIGH' | 'MEDIUM' | 'LOW' | null;
  /** Anuncios y precios de referencia con los que se calculó el rango. */
  comparables: number;
}

/**
 * Barra de posición del precio: tres tramos (por debajo del mercado, dentro del rango, por encima) con el precio del
 * anuncio marcado y los límites del rango rotulados. Sale del modelo de precio justo que ya existe (misma posición que
 * la barra del buscador, fairPricePosition): no calcula nada propio.
 */
export function PricePositionBar({ data }: { data: PriceBarData }) {
  const { t } = useTranslation();
  const format = useFormat(data.currency ?? appConfig.currency);
  if (data.price === null || data.low === null || data.high === null) return null;
  const position = fairPricePosition(data.price, data.low, data.high);
  const price = format.price(data.price, data.currency);
  const low = format.price(data.low, data.currency);
  const high = format.price(data.high, data.currency);
  const zone = data.position ?? (data.price < data.low ? 'BELOW' : data.price > data.high ? 'ABOVE' : 'WITHIN');
  return (
    <div className="m-price-bar">
      <div
        className="m-price-bar__plot"
        role="img"
        aria-label={t('vehicleReport.price.bar.alt', {
          price,
          position: t('vehicleReport.price.bar.position.' + zone),
          low,
          high,
        })}
      >
        <div className="m-price-bar__marker" style={{ left: position + '%' }} data-testid="price-marker" data-position={position}>
          <span className={'m-price-bar__flag' + (position > 70 ? ' m-price-bar__flag--end' : position < 30 ? ' m-price-bar__flag--start' : '')}>
            {t('vehicleReport.price.bar.thisListing')} · <strong>{price}</strong>
          </span>
          <span className="m-price-bar__pin" />
        </div>
        <div className="m-price-bar__track">
          <span className={'m-price-bar__seg m-price-bar__seg--below' + (zone === 'BELOW' ? ' is-active' : '')} />
          <span className={'m-price-bar__seg m-price-bar__seg--within' + (zone === 'WITHIN' ? ' is-active' : '')} />
          <span className={'m-price-bar__seg m-price-bar__seg--above' + (zone === 'ABOVE' ? ' is-active' : '')} />
        </div>
        <div className="m-price-bar__limits" aria-hidden="true">
          <span style={{ left: '33.33%' }}>{low}</span>
          <span style={{ left: '66.67%' }}>{high}</span>
        </div>
      </div>
      <ul className="m-price-bar__labels">
        <li className={zone === 'BELOW' ? 'is-active' : undefined}>{t('vehicleReport.price.bar.below')}</li>
        <li className={zone === 'WITHIN' ? 'is-active' : undefined}>{t('vehicleReport.price.bar.within')}</li>
        <li className={zone === 'ABOVE' ? 'is-active' : undefined}>{t('vehicleReport.price.bar.above')}</li>
      </ul>
      <details className="m-price-bar__explain">
        <summary>{t('vehicleReport.price.explainTitle')}</summary>
        <p>{t('vehicleReport.price.explain', { count: data.comparables })}</p>
        <p>{t('vehicleReport.price.explainReference')}</p>
        {data.confidenceLevel ? (
          <p>
            {t('vehicleReport.price.explainConfidence', {
              level: t('pricing.confidenceLevel.' + data.confidenceLevel).toLowerCase(),
            })}
          </p>
        ) : null}
      </details>
    </div>
  );
}

type ScatterMode = 'year' | 'mileage';

const SCATTER_BASE = 'vehicleReport.price.scatter';

/**
 * Clave de un texto de la dispersión: primero la del módulo que la reutiliza (add-bluebook pasa `bluebook.scatter`
 * para los textos que no hablan de «este vehículo») y, si no la define, la del informe.
 */
function scatterKey(base: string | undefined, name: string): string[] {
  return base ? [base + '.' + name, SCATTER_BASE + '.' + name] : [SCATTER_BASE + '.' + name];
}

function ScatterPlot({ data, mode, i18nBase }: { data: MarketPoints; mode: ScatterMode; i18nBase?: string }) {
  const { t: translate } = useTranslation();
  const t = (key: string, options?: Record<string, unknown>) =>
    translate(key.startsWith(SCATTER_BASE + '.') ? scatterKey(i18nBase, key.slice(SCATTER_BASE.length + 1)) : key, options ?? {});
  const format = useFormat('CRC');
  const titleId = useId();
  const descId = useId();
  const { ref, width } = useElementWidth<HTMLDivElement>(640);
  const xOf = (point: MarketPoint) => (mode === 'year' ? point.modelYear : point.mileage);
  const points = data.points.filter((point) => xOf(point) !== null);
  const subject = data.subject && xOf(data.subject) !== null ? data.subject : null;
  const everyone = subject ? [...points, subject] : points;
  if (everyone.length === 0) return null;

  const compact = width < 480;
  const height = compact ? 270 : 330;
  const margin = { top: 18, right: compact ? 16 : 26, bottom: 44, left: compact ? 50 : 62 };
  const xs = everyone.map((point) => xOf(point) as number);
  const prices = everyone.map((point) => point.price);
  const yTicks = niceRangeTicks(Math.min(...prices) * 0.97, Math.max(...prices) * 1.03, compact ? 4 : 5);
  const xTicks =
    mode === 'year'
      ? Array.from({ length: Math.max(...xs) - Math.min(...xs) + 1 }, (_, index) => Math.min(...xs) + index)
      : niceRangeTicks(Math.min(...xs) * 0.95, Math.max(...xs) * 1.05, compact ? 3 : 5);
  const xPad = mode === 'year' ? 0.5 : 0;
  const x = scale(xTicks[0] - xPad, xTicks[xTicks.length - 1] + xPad, margin.left, width - margin.right);
  const y = scale(yTicks[0], yTicks[yTicks.length - 1], height - margin.bottom, margin.top);
  const everyOther = mode === 'year' && compact && xTicks.length > 6;

  const comparablePrices = points.map((point) => point.price);
  const alt = t(mode === 'year' ? 'vehicleReport.price.scatter.altYear' : 'vehicleReport.price.scatter.altMileage', {
    count: points.length,
    min: format.price(Math.min(...comparablePrices), 'CRC'),
    max: format.price(Math.max(...comparablePrices), 'CRC'),
    median: format.price(median(comparablePrices), 'CRC'),
    year: subject?.modelYear ?? '',
    km: format.number(subject?.mileage),
    price: subject ? format.price(subject.price, 'CRC') : '',
  });
  const pointTitle = (point: MarketPoint) =>
    t('vehicleReport.price.scatter.pointTitle', {
      price: format.price(point.price, 'CRC'),
      year: point.modelYear ?? '',
      km: format.number(point.mileage),
    });
  const labelLeft = subject ? x(xOf(subject) as number) > width * 0.62 : false;

  return (
    <figure className="m-scatter">
      <div ref={ref} className="m-scatter__plot" style={{ height }}>
        <svg width={width} height={height} viewBox={'0 0 ' + width + ' ' + height} role="img" aria-labelledby={titleId + ' ' + descId}>
          <title id={titleId}>
            {t('vehicleReport.price.scatter.title', { brand: data.brand ?? '', model: data.model ?? '' })}
          </title>
          <desc id={descId}>{alt}</desc>
          {yTicks.map((tick) => (
            <g key={'y' + tick}>
              <line className="m-chart__grid" x1={margin.left} x2={width - margin.right} y1={y(tick)} y2={y(tick)} />
              <text className="m-chart__tick" x={margin.left - 8} y={y(tick)} textAnchor="end" dominantBaseline="middle">
                {t('vehicleReport.price.scatter.millions', { value: format.number(Math.round(tick / 100000) / 10) })}
              </text>
            </g>
          ))}
          {xTicks.map((tick, index) =>
            everyOther && index % 2 === 1 ? null : (
              <text key={'x' + tick} className="m-chart__tick" x={x(tick)} y={height - margin.bottom + 16} textAnchor="middle">
                {mode === 'year' ? tick : format.number(tick / 1000)}
              </text>
            ),
          )}
          <line className="m-chart__axis" x1={margin.left} x2={width - margin.right} y1={height - margin.bottom} y2={height - margin.bottom} />
          <text className="m-chart__axis-label" x={(margin.left + width - margin.right) / 2} y={height - 6} textAnchor="middle">
            {t(mode === 'year' ? 'vehicleReport.price.scatter.axisYear' : 'vehicleReport.price.scatter.axisMileage')}
          </text>
          {points.map((point, index) => (
            <circle key={index} className="m-scatter__point" data-testid="scatter-point" cx={x(xOf(point) as number)} cy={y(point.price)} r={5}>
              <title>{pointTitle(point)}</title>
            </circle>
          ))}
          {subject ? (
            <g data-testid="scatter-subject">
              <circle className="m-scatter__subject" cx={x(xOf(subject) as number)} cy={y(subject.price)} r={8}>
                <title>{t('vehicleReport.price.scatter.subject') + ': ' + pointTitle(subject)}</title>
              </circle>
              <text
                className="m-chart__label"
                x={x(xOf(subject) as number) + (labelLeft ? -13 : 13)}
                y={y(subject.price)}
                textAnchor={labelLeft ? 'end' : 'start'}
                dominantBaseline="middle"
              >
                {t('vehicleReport.price.scatter.subject')}
              </text>
            </g>
          ) : null}
        </svg>
      </div>
      <figcaption className="m-chart__legend">
        <span className="m-chart__key">
          <span className="m-chart__swatch m-chart__swatch--others" aria-hidden="true" />
          {t('vehicleReport.price.scatter.others')}
        </span>
        {subject ? (
          <span className="m-chart__key">
            <span className="m-chart__swatch m-chart__swatch--subject" aria-hidden="true" />
            {t('vehicleReport.price.scatter.subject')}
          </span>
        ) : null}
      </figcaption>
      <p className="m-scatter__summary">{alt}</p>
      <details className="m-chart__data">
        <summary>{t('vehicleReport.price.scatter.tableTitle')}</summary>
        <div className="m-table-wrap">
          <table className="m-table">
            <thead>
              <tr>
                <th scope="col">{t('vehicleReport.price.scatter.tablePrice')}</th>
                <th scope="col">{t('vehicleReport.price.scatter.tableYear')}</th>
                <th scope="col">{t('vehicleReport.price.scatter.tableMileage')}</th>
              </tr>
            </thead>
            <tbody>
              {data.points.map((point, index) => (
                <tr key={index}>
                  <td>{format.price(point.price, 'CRC')}</td>
                  <td>{point.modelYear ?? ''}</td>
                  <td>{point.mileage !== null ? format.number(point.mileage) + ' km' : ''}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </figure>
  );
}

/** Gráfica de dispersión con dos pestañas («Por año» y «Por kilometraje») y sus notas. Sin muestra, dice por qué. */
export function MarketScatter({ data, i18nBase }: { data: MarketPoints; i18nBase?: string }) {
  const { t: translate } = useTranslation();
  const t = (key: string, options?: Record<string, unknown>) =>
    translate(key.startsWith(SCATTER_BASE + '.') ? scatterKey(i18nBase, key.slice(SCATTER_BASE.length + 1)) : key, options ?? {});
  const format = useFormat('CRC');
  const [mode, setMode] = useState<ScatterMode>('year');
  const panelId = useId();
  const names = { brand: data.brand ?? '', model: data.model ?? '' };
  if (data.status !== 'OK') {
    return (
      <p className="m-scatter__empty" data-testid="scatter-insufficient">
        {t('vehicleReport.price.scatter.insufficient', { count: data.count, min: data.minSample })}
      </p>
    );
  }
  const tabs: { mode: ScatterMode; label: string }[] = [
    { mode: 'year', label: t('vehicleReport.price.scatter.byYear') },
    { mode: 'mileage', label: t('vehicleReport.price.scatter.byMileage') },
  ];
  return (
    <div className="m-scatter-box">
      <h3 className="m-scatter-box__title">{t('vehicleReport.price.scatter.title', names)}</h3>
      <div className="m-tabs" role="tablist" aria-label={t('vehicleReport.price.scatter.tabs')}>
        {tabs.map((tab) => (
          <button
            key={tab.mode}
            type="button"
            role="tab"
            id={panelId + '-' + tab.mode}
            aria-selected={mode === tab.mode}
            aria-controls={panelId}
            tabIndex={mode === tab.mode ? 0 : -1}
            className={'m-tabs__tab' + (mode === tab.mode ? ' is-active' : '')}
            onClick={() => setMode(tab.mode)}
            onKeyDown={(event) => {
              if (event.key === 'ArrowRight' || event.key === 'ArrowLeft') {
                event.preventDefault();
                const next = mode === 'year' ? 'mileage' : 'year';
                setMode(next);
                document.getElementById(panelId + '-' + next)?.focus();
              }
            }}
          >
            {tab.label}
          </button>
        ))}
      </div>
      <div id={panelId} role="tabpanel" aria-labelledby={panelId + '-' + mode}>
        <ScatterPlot data={data} mode={mode} i18nBase={i18nBase} />
      </div>
      <p className="m-scatter__note">
        {t('vehicleReport.price.scatter.count', { count: data.count, ...names, from: data.yearFrom ?? '', to: data.yearTo ?? '' })}{' '}
        {data.converted > 0
          ? t('vehicleReport.price.scatter.converted', { count: data.converted, rate: format.number(data.exchangeRate) }) + ' '
          : null}
        {data.subject?.converted ? t('vehicleReport.price.scatter.subjectConverted') + ' ' : null}
        {t('vehicleReport.price.scatter.anonymous')}
      </p>
    </div>
  );
}

/** Carga los puntos del anuncio y dibuja la dispersión. Si la consulta falla, lo dice sin romper la página. */
export function MarketScatterPanel({ listingId }: { listingId: string }) {
  const { t } = useTranslation();
  const points = useMarketPoints(listingId);
  return (
    <div aria-live="polite" aria-busy={points.isLoading}>
      {points.isLoading ? <Loading /> : null}
      {points.error ? <p className="m-scatter__empty">{t('vehicleReport.price.scatter.unavailable')}</p> : null}
      {points.data ? <MarketScatter data={points.data} /> : null}
    </div>
  );
}
