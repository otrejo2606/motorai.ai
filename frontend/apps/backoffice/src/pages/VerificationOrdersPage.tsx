import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { VERIFICATION_STATUSES, useBackofficeVerificationOrders, type VerificationStatus } from '@motoria/api';
import { Badge, EmptyState, ErrorAlert, Loading, PageTitle, Pagination, SelectField, useEnumOptions, useFormat } from '@motoria/ui';
import { pageFrom } from './params';

// Bandeja de ordenes «Verificar otro carro» (add-orden-verificacion). Sin filtro: las pagadas sin entregar, de la mas
// antigua a la mas nueva.

export function VerificationOrdersPage() {
  const { t } = useTranslation();
  const format = useFormat('USD');
  const [searchParams, setSearchParams] = useSearchParams();
  const requested = searchParams.get('status') ?? '';
  const status = (VERIFICATION_STATUSES as readonly string[]).includes(requested) ? (requested as VerificationStatus) : '';
  const page = pageFrom(searchParams);
  const orders = useBackofficeVerificationOrders(status, page);
  const statusOptions = useEnumOptions(VERIFICATION_STATUSES, 'verificationStatus');
  const items = orders.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('verificationTray.intro')}>{t('verificationTray.title')}</PageTitle>
      <SelectField
        label={t('backoffice.payments.status')}
        placeholder={t('verificationTray.filterOpen')}
        options={statusOptions}
        value={status}
        onChange={(event) => setSearchParams(event.target.value ? { status: event.target.value } : {})}
      />
      <ErrorAlert error={orders.error} />
      {orders.isLoading ? <Loading /> : null}
      {!orders.isLoading && items.length === 0 ? <EmptyState>{t('verificationTray.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <table className="m-table">
          <thead>
            <tr>
              <th>{t('verificationTray.title')}</th>
              <th>{t('verifyOrder.plateLabel')}</th>
              <th>{t('backoffice.payments.status')}</th>
              <th>{t('verificationTray.contact')}</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {items.map((order) => (
              <tr key={order.id}>
                <td>
                  <strong>{order.code}</strong>
                  <br />
                  {t('verificationLevel.' + order.level)} · {format.price(order.amount, order.currency)}
                </td>
                <td>{order.plate}</td>
                <td>
                  <Badge tone={order.status === 'DELIVERED' ? 'success' : 'info'}>{t('verificationStatus.' + order.status)}</Badge>
                  {order.paidAt ? (
                    <>
                      <br />
                      <span className="m-field__hint">{format.date(order.paidAt)}</span>
                    </>
                  ) : null}
                </td>
                <td>{order.contactName}</td>
                <td>
                  <Link className="m-btn m-btn--secondary" to={'/verifications/' + encodeURIComponent(order.id)}>
                    {t('verificationTray.open')}
                  </Link>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : null}
      {orders.data && orders.data.total > orders.data.size ? (
        <Pagination
          page={page}
          size={orders.data.size}
          total={orders.data.total}
          onChange={(next) => setSearchParams({ ...(status ? { status } : {}), page: String(next) })}
        />
      ) : null}
    </>
  );
}
