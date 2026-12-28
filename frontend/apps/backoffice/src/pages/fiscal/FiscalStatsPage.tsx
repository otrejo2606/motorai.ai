import { Fragment, useMemo, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import {
  BODY_TYPES,
  FISCAL_GROUP_BYS,
  FISCAL_MARKET_SOURCES,
  fiscalGroupLabel,
  fiscalStatsCsv,
  saveBlob,
  useFiscalStats,
  type FiscalBucket,
  type FiscalGroup,
  type FiscalGroupBy,
  type FiscalMarketSource,
  type FiscalStatsFilter,
} from '@motoria/api';
import {
  Badge,
  Button,
  Card,
  ComboboxField,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  SelectField,
  TextField,
  useEnumOptions,
} from '@motoria/ui';
import './fiscal-stats.css';

/**
 * Valor fiscal frente al valor de mercado (add-valor-fiscal-estadisticas). BACKOFFICE y ADMIN. Solo agregados: el
 * backend no devuelve vehículos, placas ni valores fiscales individuales, y un grupo con menos del mínimo de muestras
 * llega sin cifras.
 */

type SortKey = 'group' | 'samples' | 'excluded' | 'medianRatio' | 'meanRatio' | 'medianDeviationPct' | 'p25Ratio' | 'p75Ratio' | 'stdDevRatio';

const NUMERIC_COLUMNS: { key: Exclude<SortKey, 'group'>; label: string }[] = [
  { key: 'samples', label: 'samples' },
  { key: 'excluded', label: 'excluded' },
  { key: 'medianRatio', label: 'medianRatio' },
  { key: 'medianDeviationPct', label: 'medianDeviation' },
  { key: 'p25Ratio', label: 'p25' },
  { key: 'p75Ratio', label: 'p75' },
  { key: 'meanRatio', label: 'meanRatio' },
  { key: 'stdDevRatio', label: 'stdDev' },
];

function parseYear(text: string): number | undefined | null {
  const trimmed = text.trim();
  if (trimmed === '') return undefined;
  const year = Number(trimmed);
  return Number.isInteger(year) && year >= 1900 && year <= 2100 ? year : null;
}

export function FiscalStatsPage() {
  const { t, i18n } = useTranslation();
  const locale = i18n.language === 'en' ? 'en-US' : 'es-CR';
  const [source, setSource] = useState<FiscalMarketSource>('LISTING');
  const [groupBy, setGroupBy] = useState<FiscalGroupBy>('BRAND_MODEL');
  const [bodyType, setBodyType] = useState('');
  const [brand, setBrand] = useState('');
  const [model, setModel] = useState('');
  const [yearFrom, setYearFrom] = useState('');
  const [yearTo, setYearTo] = useState('');
  const [applied, setApplied] = useState<{ brand: string; model: string; yearFrom?: number; yearTo?: number }>({ brand: '', model: '' });
  const [sort, setSort] = useState<{ key: SortKey; desc: boolean }>({ key: 'samples', desc: true });

  const from = parseYear(yearFrom);
  const to = parseYear(yearTo);
  const yearOrderError = from != null && to != null && from > to;

  const filter: FiscalStatsFilter = { source, groupBy, bodyType: bodyType || undefined, ...applied };
  const query = useFiscalStats(filter);
  const report = query.data;

  const sourceOptions = useEnumOptions(FISCAL_MARKET_SOURCES, 'fiscalStats.source');
  const groupOptions = useEnumOptions(FISCAL_GROUP_BYS, 'fiscalStats.groupBy');
  const bodyOptions = useEnumOptions(BODY_TYPES, 'specs.bodyType');

  const number = useMemo(() => new Intl.NumberFormat(locale, { minimumFractionDigits: 2, maximumFractionDigits: 2 }), [locale]);
  const integer = useMemo(() => new Intl.NumberFormat(locale), [locale]);
  const ratio = (value: number | null) => (value == null ? '—' : number.format(value));
  const pct = (value: number | null) => (value == null ? '—' : (value > 0 ? '+' : '') + integer.format(Math.round(value * 10) / 10) + ' %');
  const bodyLabel = (code: string) => (i18n.exists('specs.bodyType.' + code) ? t('specs.bodyType.' + code) : code);
  const label = (group: FiscalGroup) => fiscalGroupLabel(group, bodyLabel);

  const groups = useMemo(() => {
    const list = [...(report?.groups ?? [])];
    const value = (group: FiscalGroup): number | string | null =>
      sort.key === 'group' ? fiscalGroupLabel(group) : (group.stats[sort.key] as number | null);
    list.sort((a, b) => {
      const left = value(a);
      const right = value(b);
      if (left == null && right == null) return 0;
      if (left == null) return 1; // sin cifras (pocas muestras) siempre al final
      if (right == null) return -1;
      const order = typeof left === 'string' ? left.localeCompare(String(right), locale) : left - (right as number);
      return sort.desc ? -order : order;
    });
    return list;
  }, [report, sort, locale]);

  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (from === null || to === null || yearOrderError) return;
    setApplied({ brand: brand.trim(), model: model.trim(), yearFrom: from, yearTo: to });
  };

  const exportCsv = () => {
    if (!report) return;
    const headers = [
      t('fiscalStats.table.group'),
      t('fiscalStats.table.samples'),
      t('fiscalStats.table.excluded'),
      t('fiscalStats.table.enough'),
      t('fiscalStats.table.medianRatio'),
      t('fiscalStats.table.meanRatio'),
      t('fiscalStats.table.medianDeviation'),
      t('fiscalStats.table.p25'),
      t('fiscalStats.table.p75'),
      t('fiscalStats.table.stdDev'),
    ];
    const csv = fiscalStatsCsv({ ...report, groups }, headers, label, [t('fiscalStats.table.yes'), t('fiscalStats.table.no')]);
    saveBlob(new Blob([csv], { type: 'text/csv;charset=utf-8' }), 'valor-fiscal-' + source.toLowerCase() + '-' + groupBy.toLowerCase() + '.csv');
  };

  const sortHeader = (key: SortKey, text: string) => {
    const active = sort.key === key;
    return (
      <th scope="col" aria-sort={active ? (sort.desc ? 'descending' : 'ascending') : 'none'} className={key === 'group' ? undefined : 'm-fiscal__num'}>
        <button
          type="button"
          className="m-fiscal__sort"
          aria-label={t('fiscalStats.table.sortBy', { column: text })}
          onClick={() => setSort({ key, desc: active ? !sort.desc : key !== 'group' })}
        >
          {text}
          <span aria-hidden="true">{active ? (sort.desc ? ' ▾' : ' ▴') : ''}</span>
        </button>
      </th>
    );
  };

  const min = report?.minSamples ?? 5;

  return (
    <>
      <PageTitle subtitle={t('fiscalStats.subtitle', { min })}>{t('fiscalStats.title')}</PageTitle>
      <p className="m-fiscal__privacy">{t('fiscalStats.privacy')}</p>

      <Card title={t('fiscalStats.filters.title')}>
        <form className="m-fiscal__filters" onSubmit={submit} noValidate>
          <SelectField
            label={t('fiscalStats.filters.source')}
            options={sourceOptions}
            value={source}
            hint={t('fiscalStats.sourceHint.' + source)}
            onChange={(event) => setSource(event.target.value as FiscalMarketSource)}
          />
          <SelectField
            label={t('fiscalStats.filters.groupBy')}
            options={groupOptions}
            value={groupBy}
            onChange={(event) => setGroupBy(event.target.value as FiscalGroupBy)}
          />
          <ComboboxField
            label={t('fiscalStats.filters.bodyType')}
            options={bodyOptions}
            placeholder={t('fiscalStats.filters.anyBodyType')}
            value={bodyType}
            onChange={(event) => setBodyType(event.target.value)}
          />
          <TextField label={t('fiscalStats.filters.brand')} hint={t('fiscalStats.filters.brandHint')} maxLength={80} value={brand} onChange={(event) => setBrand(event.target.value)} />
          <TextField label={t('fiscalStats.filters.model')} maxLength={80} value={model} onChange={(event) => setModel(event.target.value)} />
          <TextField
            label={t('fiscalStats.filters.yearFrom')}
            inputMode="numeric"
            maxLength={4}
            value={yearFrom}
            error={from === null ? t('fiscalStats.filters.yearInvalid') : undefined}
            onChange={(event) => setYearFrom(event.target.value)}
          />
          <TextField
            label={t('fiscalStats.filters.yearTo')}
            inputMode="numeric"
            maxLength={4}
            value={yearTo}
            error={to === null ? t('fiscalStats.filters.yearInvalid') : yearOrderError ? t('fiscalStats.filters.yearOrder') : undefined}
            onChange={(event) => setYearTo(event.target.value)}
          />
          <div className="m-fiscal__apply">
            <Button type="submit">{t('fiscalStats.filters.apply')}</Button>
          </div>
        </form>
      </Card>

      {query.isLoading ? <Loading /> : null}
      <ErrorAlert error={query.error} />

      {report ? (
        <>
          <section className="m-fiscal__tiles" aria-label={t('fiscalStats.summary.title')}>
            <div className="m-fiscal__tile">
              <span className="m-fiscal__tile-label">{t('fiscalStats.summary.withFiscal')}</span>
              <strong className="m-fiscal__tile-value">{integer.format(report.vehiclesWithFiscalValue)}</strong>
            </div>
            <div className="m-fiscal__tile">
              <span className="m-fiscal__tile-label">{t('fiscalStats.summary.pairs')}</span>
              <strong className="m-fiscal__tile-value">{integer.format(report.pairs)}</strong>
            </div>
            <div className="m-fiscal__tile">
              <span className="m-fiscal__tile-label">{t('fiscalStats.summary.excluded')}</span>
              <strong className="m-fiscal__tile-value">{integer.format(report.excluded)}</strong>
              <span className="m-fiscal__tile-hint">
                {t('fiscalStats.summary.excludedHint', { min: number.format(report.minRatio), max: number.format(report.maxRatio) })}
              </span>
            </div>
            <div className="m-fiscal__tile">
              <span className="m-fiscal__tile-label">{t('fiscalStats.summary.median')}</span>
              <strong className="m-fiscal__tile-value">{report.overall.enoughSamples ? pct(report.overall.medianDeviationPct) : '—'}</strong>
              <span className="m-fiscal__tile-hint">
                {report.overall.enoughSamples ? t('fiscalStats.summary.medianHint') : t('fiscalStats.summary.notEnough', { min })}
              </span>
            </div>
          </section>
          <p className="m-fiscal__rate">{t('fiscalStats.summary.rate', { rate: number.format(report.colonesPerDollar) })}</p>

          <Card title={t('fiscalStats.chart.title')}>
            <DeviationChart buckets={report.histogram} min={min} />
          </Card>

          <Card
            title={t('fiscalStats.table.title')}
            actions={
              <Button variant="secondary" onClick={exportCsv} disabled={groups.length === 0}>
                {t('fiscalStats.table.exportCsv')}
              </Button>
            }
          >
            {groups.length === 0 ? (
              <EmptyState>{t('fiscalStats.table.empty')}</EmptyState>
            ) : (
              <div className="m-table-wrap">
                <table className="m-table m-fiscal__table">
                  <caption className="m-visually-hidden">{t('fiscalStats.table.caption')}</caption>
                  <thead>
                    <tr>
                      {sortHeader('group', t('fiscalStats.table.group'))}
                      {NUMERIC_COLUMNS.map((column) => (
                        <Fragment key={column.key}>{sortHeader(column.key, t('fiscalStats.table.' + column.label))}</Fragment>
                      ))}
                    </tr>
                  </thead>
                  <tbody>
                    {groups.map((group) => {
                      const s = group.stats;
                      return (
                        <tr key={label(group)}>
                          <th scope="row">
                            {label(group)}
                            {s.enoughSamples ? null : (
                              <>
                                {' '}
                                <Badge tone="warning">{t('fiscalStats.table.fewSamples')}</Badge>
                              </>
                            )}
                          </th>
                          <td className="m-fiscal__num">{integer.format(s.samples)}</td>
                          <td className="m-fiscal__num">{integer.format(s.excluded)}</td>
                          <td className="m-fiscal__num">{ratio(s.medianRatio)}</td>
                          <td className="m-fiscal__num">{pct(s.medianDeviationPct)}</td>
                          <td className="m-fiscal__num">{ratio(s.p25Ratio)}</td>
                          <td className="m-fiscal__num">{ratio(s.p75Ratio)}</td>
                          <td className="m-fiscal__num">{ratio(s.meanRatio)}</td>
                          <td className="m-fiscal__num">{ratio(s.stdDevRatio)}</td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </Card>
        </>
      ) : null}
    </>
  );
}

const CHART_HEIGHT = 180;

/**
 * Histograma de la desviación ((mercado − fiscal) / fiscal). Una sola serie, sin leyenda; el conteo va sobre cada barra,
 * la línea punteada marca el valor fiscal (0 %) y debajo hay una tabla equivalente.
 */
export function DeviationChart({ buckets, min }: { buckets: FiscalBucket[]; min: number }) {
  const { t } = useTranslation();
  if (buckets.length === 0) {
    return <EmptyState>{t('fiscalStats.chart.empty', { min })}</EmptyState>;
  }
  const max = Math.max(1, ...buckets.map((bucket) => bucket.count));
  const zeroIndex = buckets.findIndex((bucket) => bucket.fromPct === 0);
  return (
    <figure className="m-fiscal__chart">
      <figcaption className="m-fiscal__chart-desc">{t('fiscalStats.chart.description')}</figcaption>
      <div className="m-fiscal__bars" role="list" style={{ height: CHART_HEIGHT + 'px' }}>
        {buckets.map((bucket, index) => {
          const name = t('fiscalStats.chart.bucket.' + bucket.code);
          const height = bucket.count === 0 ? 0 : Math.max(4, Math.round((bucket.count / max) * (CHART_HEIGHT - 28)));
          return (
            <div
              key={bucket.code}
              role="listitem"
              className={'m-fiscal__bar' + (index === zeroIndex ? ' m-fiscal__bar--zero' : '')}
              title={t('fiscalStats.chart.bar', { label: name, count: bucket.count })}
              aria-label={t('fiscalStats.chart.bar', { label: name, count: bucket.count })}
            >
              <span className="m-fiscal__bar-count" aria-hidden="true">
                {bucket.count}
              </span>
              <span className="m-fiscal__bar-fill" style={{ height: height + 'px' }} aria-hidden="true" />
            </div>
          );
        })}
      </div>
      <div className="m-fiscal__labels" aria-hidden="true">
        {buckets.map((bucket) => (
          <span key={bucket.code} className="m-fiscal__bar-label">
            {t('fiscalStats.chart.bucket.' + bucket.code)}
          </span>
        ))}
      </div>
      <details className="m-fiscal__chart-table">
        <summary>{t('fiscalStats.chart.tableToggle')}</summary>
        <table className="m-table">
          <thead>
            <tr>
              <th scope="col">{t('fiscalStats.chart.range')}</th>
              <th scope="col" className="m-fiscal__num">
                {t('fiscalStats.chart.count')}
              </th>
            </tr>
          </thead>
          <tbody>
            {buckets.map((bucket) => (
              <tr key={bucket.code}>
                <th scope="row">{t('fiscalStats.chart.bucket.' + bucket.code)}</th>
                <td className="m-fiscal__num">{bucket.count}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </details>
    </figure>
  );
}
