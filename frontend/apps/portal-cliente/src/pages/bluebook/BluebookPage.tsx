import { useEffect, useMemo, useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  BLUEBOOK_PATH,
  ApiError,
  bluebookModelPart,
  bluebookPath,
  parseBluebookPath,
  useBluebookGuide,
  useBluebookModels,
  useCatalogMakes,
  useCatalogModels,
  type BluebookFigures,
  type BluebookGuide,
  type BluebookTrend,
} from '@motoria/api';
import { Alert, Badge, Button, Card, Loading, PageTitle, SelectField, useBreadcrumbs, useFormat, type Crumb } from '@motoria/ui';
import { appConfig } from '../../config';
import { metaDescription, usePageMeta } from '../../seo';
import { searchHref } from '../home/searchLinks';
import { MarketScatter } from '../report/PriceComparison';
import { TrendChart } from './TrendChart';
import '../report/report.css';
import './bluebook.css';

/** Posición (0 a 100) de un precio dentro del rango p10–p90, con un margen a cada lado de la barra. */
export function rangePosition(value: number, low: number, high: number): number {
  if (high <= low) return 50;
  return Math.max(0, Math.min(100, 10 + ((value - low) / (high - low)) * 80));
}

/**
 * Barra del rango habitual (percentil 10 a 90) con la mediana y el promedio marcados. Es un resumen visual de tres
 * cifras que ya están escritas arriba, así que para lectores de pantalla es una sola imagen con su descripción.
 */
function RangeBar({ figures }: { figures: BluebookFigures }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const price = (value: number) => format.price(value, 'CRC');
  const median = rangePosition(figures.median, figures.low, figures.high);
  const average = rangePosition(figures.average, figures.low, figures.high);
  return (
    <div className="m-bb-range">
      <div
        className="m-bb-range__plot"
        role="img"
        aria-label={t('bluebook.rangeBar.alt', {
          low: price(figures.low),
          high: price(figures.high),
          median: price(figures.median),
          average: price(figures.average),
        })}
      >
        <div className="m-bb-range__track">
          <span className="m-bb-range__band" />
          <span className="m-bb-range__average" style={{ left: average + '%' }} data-testid="range-average" />
          <span className="m-bb-range__median" style={{ left: median + '%' }} data-testid="range-median" data-position={median} />
        </div>
        <div className="m-bb-range__ends" aria-hidden="true">
          <span>
            <small>{t('bluebook.rangeBar.low')}</small>
            {price(figures.low)}
          </span>
          <span>
            <small>{t('bluebook.rangeBar.high')}</small>
            {price(figures.high)}
          </span>
        </div>
      </div>
      <ul className="m-bb-range__legend" aria-hidden="true">
        <li>
          <span className="m-bb-range__key m-bb-range__key--median" />
          {t('bluebook.rangeBar.median')}
        </li>
        <li>
          <span className="m-bb-range__key m-bb-range__key--average" />
          {t('bluebook.rangeBar.average')}
        </li>
      </ul>
    </div>
  );
}

function ChangeChip({ label, value }: { label: string; value: number | null }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  let text = t('bluebook.trend.noChange');
  let tone = 'none';
  if (value !== null) {
    const magnitude = format.number(Math.abs(value));
    if (value > 0) {
      text = t('bluebook.trend.up', { value: magnitude });
      tone = 'up';
    } else if (value < 0) {
      text = t('bluebook.trend.down', { value: magnitude });
      tone = 'down';
    } else {
      text = t('bluebook.trend.flat');
      tone = 'flat';
    }
  }
  return (
    <div className={'m-bb-change m-bb-change--' + tone}>
      <dt>{label}</dt>
      <dd>
        {tone === 'up' || tone === 'down' ? (
          <svg width="14" height="14" viewBox="0 0 14 14" aria-hidden="true" focusable="false">
            <path d={tone === 'up' ? 'M7 2 12 9H2z' : 'M7 12 2 5h10z'} fill="currentColor" />
          </svg>
        ) : null}
        {text}
      </dd>
    </div>
  );
}

function TrendCard({ trend, vehicle }: { trend: BluebookTrend; vehicle: string }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  return (
    <Card title={t('bluebook.trend.title')}>
      <p className="m-bb-muted">{t('bluebook.trend.lead')}</p>
      <dl className="m-bb-changes">
        <ChangeChip label={t('bluebook.trend.change30')} value={trend.change30} />
        <ChangeChip label={t('bluebook.trend.change90')} value={trend.change90} />
      </dl>
      {trend.series.length >= 2 ? (
        <TrendChart trend={trend} vehicle={vehicle} />
      ) : (
        <p className="m-scatter__empty" data-testid="trend-building">
          {t('bluebook.trend.building', { count: trend.series.length })}
        </p>
      )}
      <p className="m-bb-muted">{t('bluebook.trend.since', { date: format.date(trend.since) })}</p>
      {trend.demo ? <p className="m-bb-demo">{t('bluebook.demoNote')}</p> : null}
    </Card>
  );
}

function References({ guide }: { guide: BluebookGuide }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  if (guide.references.length === 0) return null;
  const price = (value: number) => format.price(value, 'CRC');
  return (
    <Card title={t('bluebook.references.title')}>
      <p className="m-bb-muted">{t(guide.status === 'OK' ? 'bluebook.references.lead' : 'bluebook.references.leadOnly')}</p>
      <div className="m-table-wrap">
        <table className="m-table">
          <thead>
            <tr>
              <th scope="col">{t('bluebook.references.source')}</th>
              <th scope="col">{t('bluebook.references.date')}</th>
              <th scope="col">{t('bluebook.references.price')}</th>
            </tr>
          </thead>
          <tbody>
            {guide.references.map((reference) => (
              <tr key={reference.sourceName}>
                <td>{reference.sourceName}</td>
                <td>{reference.sourceDate ? format.date(reference.sourceDate) : t('bluebook.references.noDate')}</td>
                <td>
                  {reference.low === reference.high
                    ? price(reference.average)
                    : t('bluebook.references.priceRange', { low: price(reference.low), high: price(reference.high) })}{' '}
                  <span className="m-bb-muted">({t('bluebook.references.count', { count: reference.prices })})</span>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </Card>
  );
}

/** Enlaces a los demás años del modelo; los que tienen muestra suficiente van marcados. */
function YearLinks({ guide }: { guide: BluebookGuide }) {
  const { t } = useTranslation();
  const others = guide.years.filter((entry) => entry.year !== guide.year);
  if (others.length === 0 && guide.year === null) return null;
  return (
    <ul className="m-bb-years">
      {guide.year !== null ? (
        <li>
          <Link className="m-bb-year" to={bluebookPath(guide.make, guide.model) ?? BLUEBOOK_PATH}>
            {t('bluebook.years.all')}
          </Link>
        </li>
      ) : null}
      {others.map((entry) => (
        <li key={entry.year}>
          <Link className={'m-bb-year' + (entry.enough ? ' m-bb-year--enough' : '')} to={bluebookPath(guide.make, guide.model, entry.year) ?? BLUEBOOK_PATH}>
            {t('bluebook.years.item', { year: entry.year, count: entry.listings })}
            <span className="m-bb-year__note">{t(entry.enough ? 'bluebook.years.enough' : 'bluebook.years.few')}</span>
          </Link>
        </li>
      ))}
    </ul>
  );
}

function Actions({ guide, vehicle }: { guide: BluebookGuide; vehicle: string }) {
  const { t } = useTranslation();
  const listingsHref = searchHref({ catalogModels: [guide.model], yearFrom: guide.year, yearTo: guide.year }, appConfig.currency);
  return (
    <div className="m-bb-actions">
      {guide.listings > 0 ? (
        <Link className="m-btn m-btn--primary" to={listingsHref} aria-label={t('bluebook.actions.viewListingsOf', { vehicle })}>
          {t('bluebook.actions.viewListings')}
        </Link>
      ) : null}
      <div className="m-bb-sell">
        <div>
          <strong>{t('bluebook.actions.sellTitle')}</strong>
          <span>{t('bluebook.actions.sellText')}</span>
        </div>
        <Link className="m-btn m-btn--accent" to="/sell">
          {t('bluebook.actions.sell')}
        </Link>
      </div>
    </div>
  );
}

function Result({ guide, vehicle }: { guide: BluebookGuide; vehicle: string }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const price = (value: number | null | undefined) => format.price(value, 'CRC');
  const figures = guide.figures;
  const names = { brand: guide.brand ?? '', model: guide.modelName ?? '' };

  if (!figures) {
    const others = guide.years.filter((entry) => entry.year !== guide.year);
    return (
      <div className="m-bb-result" data-testid="bluebook-insufficient">
        <Alert tone="warning" title={t('bluebook.insufficient.title')}>
          <p>
            {guide.listings === 0
              ? t('bluebook.insufficient.none', { vehicle })
              : t('bluebook.insufficient.few', { count: guide.listings, vehicle, min: guide.minSample })}
          </p>
          <p>{t('bluebook.insufficient.growing')}</p>
        </Alert>
        <References guide={guide} />
        {others.length > 0 || guide.year !== null ? (
          <Card title={t('bluebook.insufficient.known')}>
            {others.length > 0 ? <p>{t('bluebook.insufficient.otherYears')}</p> : null}
            <YearLinks guide={guide} />
          </Card>
        ) : null}
        <p className="m-bb-disclaimer">{t('bluebook.disclaimer')}</p>
        <Actions guide={guide} vehicle={vehicle} />
      </div>
    );
  }

  return (
    <div className="m-bb-result" data-testid="bluebook-result">
      <Card title={t('bluebook.result.heading')}>
        <div className="m-bb-headline">
          <div className="m-bb-figure m-bb-figure--main">
            <span className="m-bb-figure__label">{t('bluebook.result.median')}</span>
            <strong className="m-bb-figure__value" data-testid="bluebook-median">
              {price(figures.median)}
            </strong>
            <span className="m-bb-figure__hint">{t('bluebook.result.medianHint')}</span>
          </div>
          <div className="m-bb-figure">
            <span className="m-bb-figure__label">{t('bluebook.result.average')}</span>
            <strong className="m-bb-figure__value">{price(figures.average)}</strong>
          </div>
          <div className="m-bb-figure">
            <span className="m-bb-figure__label">{t('bluebook.result.range')}</span>
            <strong className="m-bb-figure__value">
              {price(figures.low)} – {price(figures.high)}
            </strong>
            <span className="m-bb-figure__hint">{t('bluebook.result.rangeHint')}</span>
          </div>
        </div>
        <RangeBar figures={figures} />
        <p className="m-bb-sample">
          {guide.sampleLevel ? (
            <Badge tone={guide.sampleLevel === 'HIGH' ? 'success' : guide.sampleLevel === 'MEDIUM' ? 'info' : 'warning'}>
              {t('bluebook.result.sample.' + guide.sampleLevel)}
            </Badge>
          ) : null}
          <span>
            {t('bluebook.result.listings', { count: figures.listings })} · {t('bluebook.result.asOf', { date: format.date(guide.asOf) })}
          </span>
        </p>
        {guide.sampleLevel ? <p className="m-bb-muted">{t('bluebook.result.sampleHint.' + guide.sampleLevel)}</p> : null}
        <p className="m-bb-disclaimer">{t('bluebook.disclaimer')}</p>
        <Actions guide={guide} vehicle={vehicle} />
      </Card>

      <div className="m-bb-grid">
        {guide.mileage && guide.mileage.median !== null ? (
          <Card title={t('bluebook.mileage.title')}>
            <p className="m-bb-big">{t('bluebook.mileage.median', { km: format.number(guide.mileage.median) })}</p>
            {guide.mileage.low !== null && guide.mileage.high !== null && guide.mileage.low < guide.mileage.high ? (
              <p>{t('bluebook.mileage.range', { low: format.number(guide.mileage.low), high: format.number(guide.mileage.high) })}</p>
            ) : null}
            <p className="m-bb-muted">{t('bluebook.mileage.hint')}</p>
          </Card>
        ) : null}
        {guide.sales ? (
          <Card title={t('bluebook.sales.title')}>
            <p>{t('bluebook.sales.sold', { count: guide.sales.sold, days: guide.sales.periodDays })}</p>
            <dl className="m-bb-pairs">
              {guide.sales.closingPriceMedian !== null ? (
                <div>
                  <dt>{t('bluebook.sales.closing')}</dt>
                  <dd>{price(guide.sales.closingPriceMedian)}</dd>
                </div>
              ) : null}
              {guide.sales.daysListedMedian !== null ? (
                <div>
                  <dt>{t('bluebook.sales.days')}</dt>
                  <dd>{t('bluebook.sales.daysValue', { count: guide.sales.daysListedMedian })}</dd>
                </div>
              ) : null}
            </dl>
            <p className="m-bb-muted">{t('bluebook.sales.closingHint')}</p>
          </Card>
        ) : null}
      </div>

      {guide.trend ? <TrendCard trend={guide.trend} vehicle={vehicle} /> : null}

      <Card>
        <MarketScatter data={guide.points} i18nBase="bluebook.scatter" />
        <p className="m-scatter__note">
          {guide.year !== null && guide.points.yearFrom !== null
            ? t('bluebook.scatter.window', { from: guide.points.yearFrom, to: guide.points.yearTo }) + ' '
            : null}
          {t('bluebook.scatter.rounded')}
        </p>
      </Card>

      <References guide={guide} />

      {guide.years.some((entry) => entry.year !== guide.year) || guide.year !== null ? (
        <Card title={t('bluebook.years.title', { vehicle: (names.brand + ' ' + names.model).trim() })}>
          <YearLinks guide={guide} />
        </Card>
      ) : null}

      <Card title={t('bluebook.origin.title')}>
        <ul className="m-bb-origin">
          <li>{t('bluebook.origin.listings', { count: guide.listings })}</li>
          {figures.converted > 0 ? (
            <li>{t('bluebook.origin.converted', { count: figures.converted, rate: format.number(figures.exchangeRate) })}</li>
          ) : null}
          {figures.excluded > 0 ? <li>{t('bluebook.origin.excluded', { count: figures.excluded })}</li> : null}
          <li>{t('bluebook.origin.own')}</li>
          <li>{t('bluebook.origin.anonymous')}</li>
          <li>{t('bluebook.origin.notAppraisal')}</li>
        </ul>
      </Card>
    </div>
  );
}

/**
 * «¿Cuánto vale su carro?» (add-bluebook): /guia-de-precios y sus páginas por modelo y por año. Los selectores salen
 * del catálogo (marca → modelo) y de los años con anuncios; el resultado, de GET /bluebook. Por debajo del mínimo de
 * muestra no hay cifra: se dice «datos insuficientes» y lo que sí se sabe, y la página no se indexa.
 */
export function BluebookPage() {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const navigate = useNavigate();
  const params = useParams();
  const hasSelection = params.marca !== undefined;
  const selection = useMemo(() => parseBluebookPath(params.marca, params.modelo, params.anio), [params.marca, params.modelo, params.anio]);

  const [makeCode, setMakeCode] = useState(selection?.makeCode ?? '');
  const [modelCode, setModelCode] = useState(selection?.modelCode ?? '');
  const [year, setYear] = useState(selection?.year ? String(selection.year) : '');
  useEffect(() => {
    setMakeCode(selection?.makeCode ?? '');
    setModelCode(selection?.modelCode ?? '');
    setYear(selection?.year ? String(selection.year) : '');
  }, [selection]);

  const makes = useCatalogMakes();
  const models = useCatalogModels(makeCode || null);
  // Años del modelo elegido en el formulario (aunque aún no se haya consultado): la consulta sin año los trae.
  const yearsOfChoice = useBluebookGuide(makeCode || null, modelCode || null, null);
  const guide = useBluebookGuide(selection?.makeCode, selection?.modelCode, selection?.year ?? null);
  const popular = useBluebookModels(24);

  const makeOptions = useMemo(() => {
    const options = (makes.data ?? []).filter((make) => make.active).map((make) => ({ value: make.code, label: make.name }));
    if (makeCode && !options.some((option) => option.value === makeCode)) {
      options.push({ value: makeCode, label: guide.data?.brand ?? makeCode });
    }
    return options.sort((a, b) => a.label.localeCompare(b.label));
  }, [makes.data, makeCode, guide.data?.brand]);
  const modelOptions = useMemo(() => {
    const options = (models.data ?? []).filter((model) => model.active).map((model) => ({ value: model.code, label: model.name }));
    if (modelCode && !options.some((option) => option.value === modelCode)) {
      options.push({ value: modelCode, label: guide.data?.modelName ?? bluebookModelPart(modelCode) });
    }
    return options.sort((a, b) => a.label.localeCompare(b.label));
  }, [models.data, modelCode, guide.data?.modelName]);
  const yearOptions = useMemo(() => {
    const options = (yearsOfChoice.data?.years ?? []).map((entry) => ({
      value: String(entry.year),
      label: t('bluebook.form.yearOption', { year: entry.year, count: entry.listings }),
    }));
    if (year && !options.some((option) => option.value === year)) options.push({ value: year, label: year });
    return options;
  }, [yearsOfChoice.data, year, t]);

  const brandName = guide.data?.brand ?? makeOptions.find((option) => option.value === selection?.makeCode)?.label ?? selection?.makeCode ?? '';
  const modelName =
    guide.data?.modelName ??
    modelOptions.find((option) => option.value === selection?.modelCode)?.label ??
    (selection ? bluebookModelPart(selection.modelCode) : '');
  const modelLabel = (brandName + ' ' + modelName).trim();
  const vehicle = selection ? (modelLabel + (selection.year ? ' ' + selection.year : '')).trim() : '';
  const canonical = selection ? bluebookPath(selection.makeCode, selection.modelCode, selection.year) ?? BLUEBOOK_PATH : BLUEBOOK_PATH;

  const figures = guide.data?.figures ?? null;
  usePageMeta(
    !selection
      ? { title: t('bluebook.meta.title'), description: t('bluebook.meta.description'), canonicalPath: BLUEBOOK_PATH, noindex: hasSelection }
      : guide.data
        ? figures
          ? {
              title: t('bluebook.meta.titleFor', { vehicle }),
              description: metaDescription(
                t('bluebook.meta.descriptionFor', {
                  vehicle,
                  average: format.price(figures.average, 'CRC'),
                  low: format.price(figures.low, 'CRC'),
                  high: format.price(figures.high, 'CRC'),
                  count: figures.listings,
                }),
              ),
              canonicalPath: canonical,
            }
          : // Sin muestra suficiente la página no se indexa (tampoco está en el sitemap).
            {
              title: t('bluebook.meta.titleFor', { vehicle }),
              description: t('bluebook.meta.descriptionInsufficient', { vehicle }),
              noindex: true,
            }
        : null,
  );

  const crumbs: Crumb[] | null = selection
    ? [
        { label: t('bluebook.crumb'), to: BLUEBOOK_PATH },
        ...(selection.year
          ? [{ label: modelLabel, to: bluebookPath(selection.makeCode, selection.modelCode) ?? BLUEBOOK_PATH }, { label: vehicle }]
          : [{ label: modelLabel }]),
      ]
    : null;
  useBreadcrumbs(crumbs ? { items: crumbs } : null);

  const submit = (event: FormEvent) => {
    event.preventDefault();
    const path = bluebookPath(makeCode, modelCode, year ? Number(year) : null);
    if (path) navigate(path);
  };

  const errorStatus = guide.error instanceof ApiError ? guide.error.status : null;

  return (
    <div className="m-bb">
      <PageTitle subtitle={selection ? t('bluebook.disclaimer') : t('bluebook.lead')}>
        {selection ? t('bluebook.titleFor', { vehicle }) : t('bluebook.title')}
      </PageTitle>
      {!selection ? <p className="m-bb-disclaimer">{t('bluebook.disclaimer')}</p> : null}

      <Card title={t('bluebook.form.title')}>
        <form className="m-bb-form" onSubmit={submit}>
          <SelectField
            label={t('bluebook.form.make')}
            placeholder={makes.isLoading ? t('bluebook.form.loadingCatalog') : t('bluebook.form.makePlaceholder')}
            options={makeOptions}
            value={makeCode}
            required
            autoComplete="off"
            onChange={(event) => {
              setMakeCode(event.target.value);
              setModelCode('');
              setYear('');
            }}
          />
          <SelectField
            label={t('bluebook.form.model')}
            placeholder={makeCode ? t('bluebook.form.modelPlaceholder') : t('bluebook.form.modelDisabled')}
            options={makeCode ? modelOptions : []}
            value={modelCode}
            required
            disabled={!makeCode}
            onChange={(event) => {
              setModelCode(event.target.value);
              setYear('');
            }}
          />
          <SelectField
            label={t('bluebook.form.year')}
            placeholder={t('bluebook.form.allYears')}
            options={modelCode ? yearOptions : []}
            value={year}
            disabled={!modelCode}
            hint={
              modelCode && yearsOfChoice.data
                ? t(yearsOfChoice.data.years.length > 0 ? 'bluebook.form.yearHint' : 'bluebook.form.yearHintEmpty')
                : undefined
            }
            onChange={(event) => setYear(event.target.value)}
          />
          <div className="m-bb-form__submit">
            <Button type="submit" disabled={!makeCode || !modelCode}>
              {t('bluebook.form.submit')}
            </Button>
          </div>
        </form>
        {makes.error ? <Alert tone="error">{t('bluebook.form.catalogError')}</Alert> : null}
      </Card>

      <div aria-live="polite" aria-busy={guide.isLoading}>
        {hasSelection && !selection ? <Alert tone="warning">{t('bluebook.result.invalid')}</Alert> : null}
        {guide.isLoading ? <Loading /> : null}
        {guide.error ? (
          <Alert tone="error">
            {t(errorStatus === 429 ? 'bluebook.result.quota' : errorStatus === 400 ? 'bluebook.result.invalid' : 'bluebook.result.error')}
          </Alert>
        ) : null}
        {guide.data ? <Result guide={guide.data} vehicle={vehicle} /> : null}
      </div>

      <Card title={t('bluebook.popular.title')}>
        {popular.data && popular.data.length > 0 ? (
          <>
            <p className="m-bb-muted">{t('bluebook.popular.lead')}</p>
            <ul className="m-bb-popular">
              {popular.data.map((entry) => {
                const path = bluebookPath(entry.make, entry.model);
                const name = entry.brand + ' ' + entry.modelName;
                return path ? (
                  <li key={entry.model}>
                    <Link to={path} aria-label={t('bluebook.popular.item', { vehicle: name })}>
                      {name}
                    </Link>
                    {entry.years.length > 0 ? (
                      <span className="m-bb-popular__years">
                        {entry.years.slice(0, 6).map((entryYear) => (
                          <Link key={entryYear} to={bluebookPath(entry.make, entry.model, entryYear) ?? path} aria-label={name + ' ' + entryYear}>
                            {entryYear}
                          </Link>
                        ))}
                      </span>
                    ) : null}
                  </li>
                ) : null;
              })}
            </ul>
          </>
        ) : popular.isLoading ? (
          <Loading />
        ) : (
          <p className="m-bb-muted">{t('bluebook.popular.empty')}</p>
        )}
      </Card>
    </div>
  );
}
