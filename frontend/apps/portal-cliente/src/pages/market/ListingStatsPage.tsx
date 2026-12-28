import { useId, useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  isWhatsappNumber,
  priceNudge,
  useListing,
  useListingStats,
  useUpdateContactWhatsapp,
  type ListingStatsDay,
} from '@motoria/api';
import { Alert, Badge, Button, Card, ErrorAlert, Loading, PageTitle, TextField, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import './market.css';

const CHART_WIDTH = 600;
const CHART_HEIGHT = 160;
const CHART_PAD_TOP = 8;
const CHART_PAD_BOTTOM = 20;

/** Escala con un tope «redondo» para las lineas guia (1, 2, 5, 10, 20, 50...). */
export function niceMax(value: number): number {
  if (value <= 0) return 1;
  const power = 10 ** Math.floor(Math.log10(value));
  for (const step of [1, 2, 5, 10]) {
    if (step * power >= value) return step * power;
  }
  return 10 * power;
}

/**
 * Barras de las vistas diarias en SVG, sin libreria. Una serie: un solo color, sin leyenda; cada barra tiene su
 * etiqueta emergente (title) y la tabla de datos queda disponible para lectores de pantalla y en «Ver datos».
 */
function DailyViewsChart({ daily }: { daily: ListingStatsDay[] }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const titleId = useId();
  const max = niceMax(Math.max(0, ...daily.map((day) => day.views)));
  const plotHeight = CHART_HEIGHT - CHART_PAD_TOP - CHART_PAD_BOTTOM;
  const slot = daily.length > 0 ? CHART_WIDTH / daily.length : CHART_WIDTH;
  const barWidth = Math.max(2, slot - 4);
  const label = (day: string) => format.date(day + 'T12:00:00Z');
  const total = daily.reduce((sum, day) => sum + day.views, 0);

  return (
    <figure className="m-stats-chart">
      <svg
        viewBox={'0 0 ' + CHART_WIDTH + ' ' + CHART_HEIGHT}
        role="img"
        aria-labelledby={titleId}
        className="m-stats-chart__svg"
        preserveAspectRatio="none"
      >
        <title id={titleId}>{t('market.stats.chartLabel', { total: format.number(total), days: daily.length })}</title>
        {[0, 0.5, 1].map((fraction) => {
          const y = CHART_PAD_TOP + plotHeight * (1 - fraction);
          return <line key={fraction} className="m-stats-chart__grid" x1={0} x2={CHART_WIDTH} y1={y} y2={y} />;
        })}
        {daily.map((day, index) => {
          const height = (day.views / max) * plotHeight;
          const x = index * slot + (slot - barWidth) / 2;
          const y = CHART_PAD_TOP + plotHeight - height;
          return (
            <g key={day.day} className="m-stats-chart__bar">
              {/* Zona de toque mas grande que la barra para la etiqueta emergente. */}
              <rect x={index * slot} y={CHART_PAD_TOP} width={slot} height={plotHeight} fill="transparent" />
              {day.views > 0 ? <rect x={x} y={y} width={barWidth} height={height} rx={Math.min(4, barWidth / 2)} className="m-stats-chart__mark" /> : null}
              <title>{t('market.stats.dayViews', { date: label(day.day), count: day.views })}</title>
            </g>
          );
        })}
      </svg>
      <div className="m-stats-chart__axis" aria-hidden="true">
        <span>{daily.length > 0 ? label(daily[0].day) : ''}</span>
        <span>{t('market.stats.axisMax', { value: format.number(max) })}</span>
        <span>{daily.length > 0 ? label(daily[daily.length - 1].day) : ''}</span>
      </div>
      <details className="m-stats-chart__data">
        <summary>{t('market.stats.showData')}</summary>
        <table className="m-table">
          <caption className="m-visually-hidden">{t('market.stats.dailyTitle')}</caption>
          <thead>
            <tr>
              <th scope="col">{t('market.stats.day')}</th>
              <th scope="col">{t('market.stats.views')}</th>
            </tr>
          </thead>
          <tbody>
            {daily.map((day) => (
              <tr key={day.day}>
                <td>{label(day.day)}</td>
                <td>{format.number(day.views)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </details>
    </figure>
  );
}

/**
 * WhatsApp para compradores de este anuncio (add-plan-maestro-comercial D2): opcional; el numero no se publica, el
 * boton «Escribir al vendedor» pasa por Motoria con el codigo y el nombre del carro.
 */
export function ContactWhatsappCard({ listingId, current }: { listingId: string; current: string | null }) {
  const { t } = useTranslation();
  const update = useUpdateContactWhatsapp();
  const [value, setValue] = useState(current ?? '');
  const [touched, setTouched] = useState(false);
  const valid = isWhatsappNumber(value);
  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (valid) update.mutate({ listingId, whatsapp: value.trim() || null });
  };
  return (
    <Card title={t('commercial.whatsapp.title')}>
      <p>{t('commercial.whatsapp.body')}</p>
      <form className="m-form" noValidate onSubmit={submit}>
        <TextField
          label={t('commercial.whatsapp.label')}
          hint={t('commercial.whatsapp.hint')}
          error={touched && !valid ? t('commercial.whatsapp.invalid') : undefined}
          type="tel"
          autoComplete="tel"
          maxLength={24}
          value={value}
          onChange={(event) => setValue(event.target.value)}
        />
        <div className="m-actions">
          <Button type="submit" loading={update.isPending}>
            {value.trim() ? t('commercial.whatsapp.save') : t('commercial.whatsapp.remove')}
          </Button>
          {update.isSuccess ? <Badge tone="success">{t('commercial.whatsapp.saved')}</Badge> : null}
        </div>
        <ErrorAlert error={update.error} />
      </form>
    </Card>
  );
}

/** Estadisticas del vendedor (add-captacion-mercado, design D5). */
export function ListingStatsPage() {
  const { listingId } = useParams();
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const stats = useListingStats(listingId);
  const listing = useListing(listingId);

  if (stats.isLoading) return <Loading />;
  if (!stats.data) {
    return (
      <>
        <ErrorAlert error={stats.error} />
        <Link to="/my-listings">{t('promote.back')}</Link>
      </>
    );
  }
  const data = stats.data;
  const detail = listing.data;
  const name = detail
    ? detail.title || [detail.brand, detail.model, detail.modelYear].filter(Boolean).join(' ') || t('listing.untitled')
    : '';
  const nudge = priceNudge(data);
  // Un «rango» con los dos extremos iguales (o en cero) no es un rango: se trata como sin datos, igual que un promedio
  // de vistas de 0, que no sirve para decir «va igual o mejor que el promedio».
  const hasRange = data.priceMin !== null && data.priceMax !== null && data.priceMax > data.priceMin && data.priceMin > 0;
  const hasSimilar = data.similarAvgViews30d !== null && data.similarCount > 0 && Math.round(data.similarAvgViews30d) > 0;
  const promotePath = '/my-listings/' + encodeURIComponent(data.listingId) + '/promote';
  const tiles = [
    { key: 'views7d', value: data.views7d },
    { key: 'views30d', value: data.views30d },
    { key: 'viewsTotal', value: data.viewsTotal },
    { key: 'favorites', value: data.favorites },
  ];
  // add-plan-maestro-comercial D3: clics de salida de los dos botones de la ficha.
  const clickTiles = [
    { key: 'sellerClicks', value: data.sellerWhatsappClicks30d ?? 0 },
    { key: 'verifyClicks', value: data.verifyClicks30d ?? 0 },
  ];

  return (
    <>
      <p>
        <Link to="/my-listings">{t('promote.back')}</Link>
      </p>
      <PageTitle subtitle={t('market.stats.subtitle')}>
        {name ? t('market.stats.titleFor', { name }) : t('market.stats.title')}
      </PageTitle>

      <ul className="m-kpis" aria-label={t('market.stats.kpis')}>
        {tiles.map((tile) => (
          <li key={tile.key} className="m-kpi">
            <span className="m-kpi__value">{format.number(tile.value)}</span>
            <span className="m-kpi__label">{t('market.stats.kpi.' + tile.key)}</span>
          </li>
        ))}
      </ul>

      <ul className="m-kpis" aria-label={t('commercial.stats.label')}>
        {clickTiles.map((tile) => (
          <li key={tile.key} className="m-kpi">
            <span className="m-kpi__value">{format.number(tile.value)}</span>
            <span className="m-kpi__label">{t('commercial.stats.' + tile.key)}</span>
          </li>
        ))}
      </ul>
      <p className="m-text-muted">
        {data.publicCode ? t('commercial.stats.code', { code: data.publicCode }) + ' ' : ''}
        {data.sellerWhatsapp ? t('commercial.stats.note') : t('commercial.stats.noWhatsapp')}
      </p>

      <Card title={t('market.stats.dailyTitle')}>
        {data.daily.length > 0 ? <DailyViewsChart daily={data.daily} /> : <p>{t('market.stats.noViews')}</p>}
      </Card>

      <div className="m-grid">
        <Card title={t('market.stats.similarTitle')}>
          {hasSimilar && data.similarAvgViews30d !== null ? (
            <>
              <p>
                {t('market.stats.similarBody', {
                  mine: format.number(data.views30d),
                  avg: format.number(Math.round(data.similarAvgViews30d)),
                  count: data.similarCount,
                })}
              </p>
              <p className="m-text-muted">
                {data.views30d >= data.similarAvgViews30d ? t('market.stats.similarAbove') : t('market.stats.similarBelow')}
              </p>
            </>
          ) : (
            <p>{t('market.stats.similarNone')}</p>
          )}
        </Card>

        <Card title={t('market.stats.priceTitle')}>
          <p>{t('market.stats.priceNow', { price: format.price(data.price, data.currency) })}</p>
          {hasRange ? (
            <p>
              {t('market.stats.priceRange', {
                min: format.price(data.priceMin ?? 0, data.currency),
                max: format.price(data.priceMax ?? 0, data.currency),
              })}
            </p>
          ) : (
            <p>{t('market.stats.priceNoRange')}</p>
          )}
          {hasRange && data.pricePosition !== null ? (
            <p>
              {data.pricePosition > 0
                ? t('market.stats.positionAbove', { percent: format.number(Math.round(data.pricePosition)) })
                : data.pricePosition < 0
                  ? t('market.stats.positionBelow', { percent: format.number(Math.abs(Math.round(data.pricePosition))) })
                  : t('market.stats.positionCentre')}
            </p>
          ) : null}
          {hasRange && nudge ? (
            <Alert tone="warning" title={t('market.stats.nudgeTitle')}>
              <p>
                {nudge.favorites > 0
                  ? t('market.stats.nudge', { percent: format.number(nudge.percent), count: nudge.favorites })
                  : t('market.stats.nudgeNoFavorites', { percent: format.number(nudge.percent) })}
              </p>
              <p>
                <Link to="/my-listings">{t('market.stats.nudgeAction')}</Link>
              </p>
            </Alert>
          ) : null}
        </Card>
      </div>

      {detail ? <ContactWhatsappCard key={detail.contactWhatsapp ?? ''} listingId={data.listingId} current={detail.contactWhatsapp ?? null} /> : null}

      <Card title={t('market.stats.promoteTitle')}>
        {data.featuredUntil ? (
          <p>{t('promote.featuredNow', { date: format.date(data.featuredUntil) })}</p>
        ) : (
          <p>{t('market.stats.promoteBody')}</p>
        )}
        <p>
          <Link className="m-btn m-btn--accent" to={promotePath}>
            {t('myListings.promote')}
          </Link>
        </p>
        {data.availabilityConfirmedAt ? (
          <p className="m-text-muted">{t('market.availability.lastConfirmed', { date: format.date(data.availabilityConfirmedAt) })}</p>
        ) : null}
      </Card>
    </>
  );
}
