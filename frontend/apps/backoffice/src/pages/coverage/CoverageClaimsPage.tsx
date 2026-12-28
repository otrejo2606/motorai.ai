import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { CLAIM_STATUSES, claimTone, isClaimDelayed, useClaimsTray, type ClaimStatus } from '@motoria/api';
import {
  Badge,
  CheckboxField,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { pageFrom } from '../params';
import './coverage.css';

/** Bandeja de casos de averia, ordenada por vencimiento del plazo; los atrasados se resaltan (design D4). */
export function CoverageClaimsPage() {
  const { t } = useTranslation();
  const format = useFormat('USD');
  const [params, setParams] = useSearchParams();
  const statusParam = params.get('status') ?? '';
  const status = (CLAIM_STATUSES as readonly string[]).includes(statusParam) ? (statusParam as ClaimStatus) : '';
  const overdue = params.get('overdue') === 'true';
  const page = pageFrom(params);
  const tray = useClaimsTray(status, overdue, page);
  const statusOptions = useEnumOptions(CLAIM_STATUSES, 'coverage.claimStatus');
  const items = tray.data?.items ?? [];
  const update = (next: Record<string, string>) => {
    const merged: Record<string, string> = { status, overdue: overdue ? 'true' : '', ...next };
    setParams(Object.fromEntries(Object.entries(merged).filter(([, value]) => value)));
  };

  return (
    <>
      <PageTitle subtitle={t('coverage.bo.claimsIntro')}>{t('coverage.bo.claimsTitle')}</PageTitle>
      <SelectField
        label={t('coverage.bo.status')}
        placeholder={t('coverage.bo.all')}
        options={statusOptions}
        value={status}
        onChange={(event) => update({ status: event.target.value })}
      />
      <CheckboxField
        label={t('coverage.bo.onlyOverdue')}
        checked={overdue}
        onChange={(event) => update({ overdue: event.target.checked ? 'true' : '' })}
      />
      <ErrorAlert error={tray.error} />
      {tray.isLoading ? <Loading /> : null}
      {!tray.isLoading && items.length === 0 ? <EmptyState>{t('coverage.bo.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <table className="m-table">
          <thead>
            <tr>
              <th>{t('coverage.bo.code')}</th>
              <th>{t('coverage.claimForm.component')}</th>
              <th>{t('coverage.bo.status')}</th>
              <th>{t('coverage.bo.dueAt')}</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {items.map((claim) => {
              const late = isClaimDelayed(claim);
              return (
                <tr key={claim.id} className={late ? 'm-coverage-row--late' : undefined}>
                  <td>
                    <strong>{claim.code}</strong>
                    <br />
                    {claim.contractNumber}
                  </td>
                  <td>
                    {t('coverage.component.' + claim.component)}
                    {claim.preexisting ? (
                      <>
                        <br />
                        <Badge tone="warning">{t('coverage.mine.preexisting')}</Badge>
                      </>
                    ) : null}
                  </td>
                  <td>
                    <Badge tone={claimTone(claim.status)}>{t('coverage.claimStatus.' + claim.status)}</Badge>
                  </td>
                  <td>
                    {claim.statusDueAt ? format.dateTime(claim.statusDueAt) : '—'}
                    {late ? (
                      <>
                        <br />
                        <Badge tone="error">{t('coverage.bo.overdue')}</Badge>
                      </>
                    ) : null}
                  </td>
                  <td>
                    <Link className="m-btn m-btn--secondary" to={'/coverage/claims/' + encodeURIComponent(claim.id)}>
                      {t('coverage.bo.open')}
                    </Link>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      ) : null}
      {tray.data && tray.data.total > tray.data.size ? (
        <Pagination page={page} size={tray.data.size} total={tray.data.total} onChange={(next) => update({ page: String(next) })} />
      ) : null}
    </>
  );
}
