import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  COVERAGE_PRODUCTS,
  COVERAGE_REQUEST_STATUSES,
  coverageStatusTone,
  useCoverageRequestCounts,
  useCoverageRequestsTray,
  type CoverageProduct,
  type CoverageRequestCounts,
  type CoverageRequestStatus,
} from '@motoria/api';
import { Badge, Card, EmptyState, ErrorAlert, Loading, PageTitle, Pagination, SelectField, useEnumOptions, useFormat } from '@motoria/ui';
import { pageFrom } from '../params';
import './coverage.css';

/**
 * Bandeja de solicitudes a aliados (add-respaldo-aliados), con los conteos por estado y, para seguros, solicitudes,
 * cotizaciones, polizas vigentes y renovaciones medidas por separado (design D13).
 */
export function CoverageRequestsPage() {
  const { t } = useTranslation();
  const format = useFormat('USD');
  const [params, setParams] = useSearchParams();
  const productParam = params.get('product') ?? '';
  const statusParam = params.get('status') ?? '';
  const product = (COVERAGE_PRODUCTS as readonly string[]).includes(productParam) ? (productParam as CoverageProduct) : '';
  const status = (COVERAGE_REQUEST_STATUSES as readonly string[]).includes(statusParam)
    ? (statusParam as CoverageRequestStatus)
    : '';
  const page = pageFrom(params);
  const tray = useCoverageRequestsTray(product, status, page);
  const counts = useCoverageRequestCounts(product);
  const productOptions = useEnumOptions(COVERAGE_PRODUCTS, 'coverage.product');
  const statusOptions = useEnumOptions(COVERAGE_REQUEST_STATUSES, 'coverage.status');
  const items = tray.data?.items ?? [];
  const update = (next: Record<string, string>) => {
    const merged: Record<string, string> = { product, status, ...next };
    setParams(Object.fromEntries(Object.entries(merged).filter(([, value]) => value)));
  };

  return (
    <>
      <PageTitle subtitle={t('coverage.bo.requestsIntro')}>{t('coverage.bo.requestsTitle')}</PageTitle>
      <div className="m-grid">
        <SelectField
          label={t('coverage.bo.product')}
          placeholder={t('coverage.bo.all')}
          options={productOptions}
          value={product}
          onChange={(event) => update({ product: event.target.value })}
        />
        <SelectField
          label={t('coverage.bo.status')}
          placeholder={t('coverage.bo.all')}
          options={statusOptions}
          value={status}
          onChange={(event) => update({ status: event.target.value })}
        />
      </div>
      {counts.data ? <RequestCounts counts={counts.data} onPick={(next) => update({ status: next, page: '' })} /> : null}
      <ErrorAlert error={tray.error} />
      {tray.isLoading ? <Loading /> : null}
      {!tray.isLoading && items.length === 0 ? <EmptyState>{t('coverage.bo.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <table className="m-table">
          <thead>
            <tr>
              <th>{t('coverage.bo.code')}</th>
              <th>{t('coverage.mine.partner')}</th>
              <th>{t('coverage.mine.vehicle')}</th>
              <th>{t('coverage.bo.status')}</th>
              <th>{t('coverage.bo.created')}</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {items.map((request) => (
              <tr key={request.id}>
                <td>
                  <strong>{request.code}</strong>
                  <br />
                  {t('coverage.product.' + request.product)}
                </td>
                <td>{request.partnerName}</td>
                <td>{request.vehicle.label}</td>
                <td>
                  <Badge tone={coverageStatusTone(request)}>{t('coverage.status.' + request.status)}</Badge>
                  {request.awaitingPartnerDecision ? (
                    <>
                      <br />
                      <span className="m-field__hint">{t('coverage.bo.decisionRequired')}</span>
                    </>
                  ) : null}
                </td>
                <td>{format.date(request.createdAt)}</td>
                <td>
                  <Link className="m-btn m-btn--secondary" to={'/coverage/requests/' + encodeURIComponent(request.id)}>
                    {t('coverage.bo.open')}
                  </Link>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : null}
      {tray.data && tray.data.total > tray.data.size ? (
        <Pagination
          page={page}
          size={tray.data.size}
          total={tray.data.total}
          onChange={(next) => update({ page: String(next) })}
        />
      ) : null}
    </>
  );
}

/** Conteos por estado (clic para filtrar) y embudo de seguros con la corredora. */
export function RequestCounts({
  counts,
  onPick,
}: {
  counts: CoverageRequestCounts;
  onPick?: (status: CoverageRequestStatus) => void;
}) {
  const { t } = useTranslation();
  const entries = COVERAGE_REQUEST_STATUSES.filter((value) => (counts.byStatus[value] ?? 0) > 0);
  return (
    <Card title={t('coverage.bo.countsTitle')}>
      {entries.length > 0 ? (
        <p className="m-coverage-counts">
          {entries.map((value) => (
            <button key={value} type="button" className="m-chip" onClick={() => onPick?.(value)}>
              {t('coverage.status.' + value)}: <strong>{counts.byStatus[value]}</strong>
            </button>
          ))}
        </p>
      ) : (
        <p className="m-field__hint">{t('coverage.bo.empty')}</p>
      )}
      {counts.insurance ? <InsuranceFunnel funnel={counts.insurance} /> : null}
    </Card>
  );
}

export function InsuranceFunnel({
  funnel,
  showTitle = true,
}: {
  funnel: NonNullable<CoverageRequestCounts['insurance']>;
  showTitle?: boolean;
}) {
  const { t } = useTranslation();
  return (
    <>
      {showTitle ? <h3>{t('coverage.bo.funnelTitle')}</h3> : null}
      <dl className="m-coverage-funnel">
        <div>
          <dt>{t('coverage.bo.funnelRequests')}</dt>
          <dd>{funnel.requests}</dd>
        </div>
        <div>
          <dt>{t('coverage.bo.funnelQuotes')}</dt>
          <dd>{funnel.quotes}</dd>
        </div>
        <div>
          <dt>{t('coverage.bo.funnelPolicies')}</dt>
          <dd>{funnel.policies}</dd>
        </div>
        <div>
          <dt>{t('coverage.bo.funnelRenewals')}</dt>
          <dd>{funnel.renewals}</dd>
        </div>
      </dl>
      {!funnel.remunerationEnabled ? <p className="m-field__hint">{t('coverage.bo.noIncome')}</p> : null}
    </>
  );
}
