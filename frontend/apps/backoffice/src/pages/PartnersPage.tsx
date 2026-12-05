import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { PARTNER_STATUSES, useAdminPartners } from '@motoria/api';
import {
  Badge,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  useEnumOptions,
} from '@motoria/ui';
import { pageFrom, statusFrom } from './params';

const DEFAULT_STATUS = 'PENDING';

/** Red de aliados (solo ADMIN): por defecto los que esperan aprobacion. */
export function PartnersPage() {
  const { t } = useTranslation();
  const [searchParams, setSearchParams] = useSearchParams();
  const status = statusFrom(searchParams, PARTNER_STATUSES, DEFAULT_STATUS);
  const page = pageFrom(searchParams);
  const partners = useAdminPartners(status, page);
  const statusOptions = useEnumOptions(PARTNER_STATUSES, 'partnerStatus');
  const items = partners.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('backoffice.partners.subtitle')}>{t('backoffice.partners.title')}</PageTitle>
      <SelectField
        label={t('backoffice.statusFilter')}
        options={statusOptions}
        value={status}
        onChange={(event) => setSearchParams({ status: event.target.value })}
      />
      {partners.isLoading ? <Loading /> : null}
      <ErrorAlert error={partners.error} />
      {partners.data && items.length === 0 ? <EmptyState>{t('backoffice.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('backoffice.partners.title')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('backoffice.partners.name')}</th>
                <th scope="col">{t('backoffice.partners.kind')}</th>
                <th scope="col">{t('backoffice.partners.province')}</th>
                <th scope="col">{t('backoffice.partners.quality')}</th>
                <th scope="col">{t('backoffice.columns.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((partner) => (
                <tr key={partner.id}>
                  <td>{partner.legalName}</td>
                  <td>{t('partnerKind.' + partner.kind)}</td>
                  <td>{t('province.' + partner.province)}</td>
                  <td>
                    {partner.qualityAlert ? <Badge tone="warning">{t('backoffice.partners.qualityAlert')}</Badge> : null}
                  </td>
                  <td>
                    <Link className="m-btn m-btn--secondary" to={'/partners/' + encodeURIComponent(partner.id)}>
                      {t('backoffice.open')}
                    </Link>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {partners.data && partners.data.total > partners.data.size ? (
        <Pagination
          page={partners.data.page}
          size={partners.data.size}
          total={partners.data.total}
          onChange={(next) => setSearchParams({ status, page: String(next) })}
        />
      ) : null}
    </>
  );
}
