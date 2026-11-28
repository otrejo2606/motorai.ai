import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  NOTARY_ALERT_FILTERS,
  NOTARY_REVIEW_STATUSES,
  useAdminNotaries,
  type ExpiryAlert,
  type NotaryAlertFilter,
  type NotaryStatus,
} from '@motoria/api';
import {
  Badge,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  useEnumOptions,
  useFormat,
  type Tone,
} from '@motoria/ui';
import { appConfig } from '../config';
import { pageFrom, statusFrom } from './params';

const ALL = '';
const STATUS_VALUES = [ALL, ...NOTARY_REVIEW_STATUSES] as const;

export const NOTARY_ALERT_TONES: Record<ExpiryAlert, Tone | 'neutral'> = {
  NONE: 'neutral',
  EXPIRING_SOON: 'warning',
  EXPIRED: 'error',
};

export const NOTARY_STATUS_TONES: Record<NotaryStatus, Tone | 'neutral'> = {
  DRAFT: 'neutral',
  PENDING: 'warning',
  CHANGES_REQUESTED: 'info',
  ACTIVE: 'success',
  REJECTED: 'neutral',
  SUSPENDED: 'error',
};

function alertFrom(params: URLSearchParams): NotaryAlertFilter {
  const requested = params.get('alert');
  return requested !== null && (NOTARY_ALERT_FILTERS as readonly string[]).includes(requested)
    ? (requested as NotaryAlertFilter)
    : 'ANY';
}

/** Cola «Notarios» del backoffice (solo ADMIN): filtros por estado y por alerta de vencimiento. */
export function NotariesPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [searchParams, setSearchParams] = useSearchParams();
  const status = statusFrom(searchParams, STATUS_VALUES, 'PENDING');
  const alert = alertFrom(searchParams);
  const page = pageFrom(searchParams);
  const notaries = useAdminNotaries(status as NotaryStatus | '', alert, page);
  const reviewStatusOptions = useEnumOptions(NOTARY_REVIEW_STATUSES, 'notary.status');
  const statusOptions = [{ value: ALL, label: t('notary.backoffice.allStatuses') }, ...reviewStatusOptions];
  const alertOptions = useEnumOptions(NOTARY_ALERT_FILTERS, 'notary.alertFilter');
  const items = notaries.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('notary.backoffice.subtitle')}>{t('notary.backoffice.title')}</PageTitle>
      <div className="m-form-grid">
        <SelectField
          label={t('backoffice.statusFilter')}
          options={statusOptions}
          value={status}
          onChange={(event) => setSearchParams({ status: event.target.value, alert })}
        />
        <SelectField
          label={t('notary.backoffice.alertFilter')}
          options={alertOptions}
          value={alert}
          onChange={(event) => setSearchParams({ status, alert: event.target.value })}
        />
      </div>
      {notaries.isLoading ? <Loading /> : null}
      <ErrorAlert error={notaries.error} />
      {notaries.data && items.length === 0 ? <EmptyState>{t('backoffice.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('notary.backoffice.title')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('notary.backoffice.columns.name')}</th>
                <th scope="col">{t('notary.backoffice.columns.barCard')}</th>
                <th scope="col">{t('notary.backoffice.columns.dnnCode')}</th>
                <th scope="col">{t('notary.backoffice.columns.province')}</th>
                <th scope="col">{t('notary.backoffice.columns.status')}</th>
                <th scope="col">{t('notary.backoffice.columns.expiry')}</th>
                <th scope="col">{t('notary.backoffice.columns.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((item) => (
                <tr
                  key={item.id}
                  className={item.expiryAlert === 'NONE' && item.consentsInForce ? undefined : 'm-row-warning'}
                >
                  <td>
                    {item.fullName ?? t('notary.backoffice.unnamed')}
                    {item.officeName ? <span className="m-field__hint"> {item.officeName}</span> : null}
                  </td>
                  <td>{item.barCardNumber ?? ''}</td>
                  <td>{item.dnnNotaryCode ?? ''}</td>
                  <td>{item.officeProvince ? t('province.' + item.officeProvince) : ''}</td>
                  <td>
                    <Badge tone={NOTARY_STATUS_TONES[item.status]}>{t('notary.status.' + item.status)}</Badge>{' '}
                    {item.status === 'ACTIVE' && !item.assignable ? (
                      <Badge tone="error">{t('notary.backoffice.notAssignable')}</Badge>
                    ) : null}{' '}
                    {!item.consentsInForce ? <Badge tone="error">{t('notary.backoffice.consentMissing')}</Badge> : null}
                  </td>
                  <td>
                    {item.earliestExpiryOn ? format.date(item.earliestExpiryOn) : ''}{' '}
                    {item.expiryAlert !== 'NONE' ? (
                      <Badge tone={NOTARY_ALERT_TONES[item.expiryAlert]}>{t('notary.alert.' + item.expiryAlert)}</Badge>
                    ) : null}
                  </td>
                  <td>
                    <Link className="m-btn m-btn--secondary" to={'/notaries/' + encodeURIComponent(item.id)}>
                      {t('backoffice.open')}
                    </Link>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {notaries.data && notaries.data.total > notaries.data.size ? (
        <Pagination
          page={notaries.data.page}
          size={notaries.data.size}
          total={notaries.data.total}
          onChange={(next) => setSearchParams({ status, alert, page: String(next) })}
        />
      ) : null}
    </>
  );
}
