import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  INSURANCE_QUOTE_STATUSES,
  insuranceQuoteTone,
  useInsuranceQuoteCounts,
  useInsuranceQuotesTray,
  type InsuranceQuoteCounts,
  type InsuranceQuoteStatus,
} from '@motoria/api';
import { Badge, Card, EmptyState, ErrorAlert, Loading, PageTitle, Pagination, SelectField, useEnumOptions, useFormat } from '@motoria/ui';
import { pageFrom } from '../params';
import './coverage.css';

/**
 * Bandeja de cotizaciones de seguro en línea (add-respaldo-aliados D14): QUOTING, QUOTED, CHOSEN, EXPIRED y FAILED, con
 * el embudo (cotizaciones, con opciones, elegidas y pólizas vigentes). Con el adaptador manual se cargan aquí las opciones.
 */
export function InsuranceQuotesPage() {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const [params, setParams] = useSearchParams();
  const statusParam = params.get('status') ?? '';
  const status = (INSURANCE_QUOTE_STATUSES as readonly string[]).includes(statusParam) ? (statusParam as InsuranceQuoteStatus) : '';
  const page = pageFrom(params);
  const tray = useInsuranceQuotesTray(status, page);
  const counts = useInsuranceQuoteCounts();
  const statusOptions = useEnumOptions(INSURANCE_QUOTE_STATUSES, 'coverage.quoteStatus');
  const items = tray.data?.items ?? [];
  const update = (next: Record<string, string>) => {
    const merged: Record<string, string> = { status, ...next };
    setParams(Object.fromEntries(Object.entries(merged).filter(([, value]) => value)));
  };
  return (
    <>
      <PageTitle subtitle={t('coverage.quoteBo.intro')}>{t('coverage.quoteBo.title')}</PageTitle>
      <SelectField
        label={t('coverage.bo.status')}
        placeholder={t('coverage.bo.all')}
        options={statusOptions}
        value={status}
        onChange={(event) => update({ status: event.target.value, page: '' })}
      />
      {counts.data ? <QuoteCounts counts={counts.data} onPick={(next) => update({ status: next, page: '' })} /> : null}
      <ErrorAlert error={tray.error ?? counts.error} />
      {tray.isLoading ? <Loading /> : null}
      {!tray.isLoading && items.length === 0 ? <EmptyState>{t('coverage.bo.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <table className="m-table">
          <thead>
            <tr>
              <th>{t('coverage.bo.code')}</th>
              <th>{t('coverage.quoteBo.vehicle')}</th>
              <th>{t('coverage.quoteBo.holder')}</th>
              <th>{t('coverage.bo.status')}</th>
              <th>{t('coverage.quoteBo.requested')}</th>
              <th>{t('coverage.quoteBo.validUntil')}</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {items.map((quote) => (
              <tr key={quote.id}>
                <td>
                  <strong>{quote.code}</strong>
                  <br />
                  {quote.origin ? t('coverage.origin.' + quote.origin) : ''}
                </td>
                <td>
                  {[quote.vehicle.brand, quote.vehicle.model, quote.vehicle.year].filter(Boolean).join(' ')}
                  <br />
                  {quote.vehicle.plate}
                </td>
                <td>
                  {quote.holder.name}
                  <br />
                  <span className="m-field__hint">{quote.holder.idMasked}</span>
                </td>
                <td>
                  <Badge tone={insuranceQuoteTone(quote.status)}>{t('coverage.quoteStatus.' + quote.status)}</Badge>
                </td>
                <td>{format.date(quote.requestedAt)}</td>
                <td>{format.date(quote.validUntil)}</td>
                <td>
                  <Link className="m-btn m-btn--secondary" to={'/coverage/quotes/' + encodeURIComponent(quote.id)}>
                    {t('coverage.bo.open')}
                  </Link>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : null}
      {tray.data && tray.data.total > tray.data.size ? (
        <Pagination page={page} size={tray.data.size} total={tray.data.total} onChange={(next) => update({ page: String(next) })} />
      ) : null}
    </>
  );
}

/** Conteos por estado (clic para filtrar) y el embudo de la cotización en línea. */
export function QuoteCounts({ counts, onPick }: { counts: InsuranceQuoteCounts; onPick?: (status: InsuranceQuoteStatus) => void }) {
  const { t } = useTranslation();
  const entries = INSURANCE_QUOTE_STATUSES.filter((value) => (counts.byStatus[value] ?? 0) > 0);
  return (
    <Card title={t('coverage.bo.countsTitle')}>
      {entries.length > 0 ? (
        <p className="m-coverage-counts">
          {entries.map((value) => (
            <button key={value} type="button" className="m-chip" onClick={() => onPick?.(value)}>
              {t('coverage.quoteStatus.' + value)}: <strong>{counts.byStatus[value]}</strong>
            </button>
          ))}
        </p>
      ) : (
        <p className="m-field__hint">{t('coverage.bo.empty')}</p>
      )}
      <QuoteFunnel funnel={counts.funnel} />
    </Card>
  );
}

export function QuoteFunnel({ funnel, showTitle = true }: { funnel: InsuranceQuoteCounts['funnel']; showTitle?: boolean }) {
  const { t } = useTranslation();
  return (
    <>
      {showTitle ? <h3>{t('coverage.quoteBo.funnelTitle')}</h3> : null}
      <dl className="m-coverage-funnel">
        <div>
          <dt>{t('coverage.quoteBo.funnelQuotes')}</dt>
          <dd>{funnel.quotes}</dd>
        </div>
        <div>
          <dt>{t('coverage.quoteBo.funnelQuoted')}</dt>
          <dd>{funnel.quoted}</dd>
        </div>
        <div>
          <dt>{t('coverage.quoteBo.funnelChosen')}</dt>
          <dd>{funnel.chosen}</dd>
        </div>
        <div>
          <dt>{t('coverage.quoteBo.funnelPolicies')}</dt>
          <dd>{funnel.policies}</dd>
        </div>
      </dl>
    </>
  );
}
