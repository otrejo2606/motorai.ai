import { useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  CREDIT_APPLICATION_STATUSES,
  useAdminCreditApplications,
  type CreditApplicationStatus,
} from '@motoria/api';
import {
  CapacityBadge,
  CreditStatusBadge,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { pageFrom } from './params';

/**
 * Supervision de las solicitudes de credito (add-estudio-crediticio): banco, vehiculo, monto, capacidad y estado. Sin
 * ingresos ni datos de contacto de los compradores.
 */
export function CreditApplicationsPage() {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const [searchParams, setSearchParams] = useSearchParams();
  const requested = searchParams.get('status') ?? '';
  const status = (CREDIT_APPLICATION_STATUSES as readonly string[]).includes(requested)
    ? (requested as CreditApplicationStatus)
    : '';
  const page = pageFrom(searchParams);
  const applications = useAdminCreditApplications(status, page);
  const statusOptions = useEnumOptions(CREDIT_APPLICATION_STATUSES, 'credit.status');
  const items = applications.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('backoffice.creditOversight.subtitle')}>{t('backoffice.creditOversight.title')}</PageTitle>
      <SelectField
        label={t('backoffice.creditOversight.status')}
        placeholder={t('backoffice.creditOversight.all')}
        options={statusOptions}
        value={status}
        onChange={(event) => setSearchParams(event.target.value ? { status: event.target.value } : {})}
      />
      {applications.isLoading ? <Loading /> : null}
      <ErrorAlert error={applications.error} />
      {applications.data && items.length === 0 ? (
        <EmptyState>{t('backoffice.creditOversight.empty')}</EmptyState>
      ) : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <thead>
              <tr>
                <th scope="col">{t('backoffice.creditOversight.columns.bank')}</th>
                <th scope="col">{t('backoffice.creditOversight.columns.vehicle')}</th>
                <th scope="col">{t('backoffice.creditOversight.columns.amount')}</th>
                <th scope="col">{t('backoffice.creditOversight.columns.term')}</th>
                <th scope="col">{t('backoffice.creditOversight.columns.capacity')}</th>
                <th scope="col">{t('backoffice.creditOversight.columns.status')}</th>
                <th scope="col">{t('backoffice.creditOversight.columns.sentAt')}</th>
                <th scope="col">{t('backoffice.creditOversight.columns.decidedAt')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((item) => (
                <tr key={item.id}>
                  <td>{item.bankName}</td>
                  <td>{item.vehicleTitle}</td>
                  <td>{format.price(item.loanAmount, item.currency)}</td>
                  <td>{t('credit.months', { count: item.termMonths })}</td>
                  <td>
                    <CapacityBadge result={item.capacity} />
                  </td>
                  <td>
                    <CreditStatusBadge status={item.status} />
                  </td>
                  <td>{format.dateTime(item.sentAt)}</td>
                  <td>{format.dateTime(item.decidedAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {applications.data && applications.data.total > applications.data.size ? (
        <Pagination
          page={applications.data.page}
          size={applications.data.size}
          total={applications.data.total}
          onChange={(next) => setSearchParams({ ...(status ? { status } : {}), page: String(next) })}
        />
      ) : null}
    </>
  );
}
