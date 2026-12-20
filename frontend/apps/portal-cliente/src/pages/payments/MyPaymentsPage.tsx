import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useMyCharges, type Charge } from '@motoria/api';
import { Badge, Card, EmptyState, ErrorAlert, Loading, PageTitle, Pagination, useFormat } from '@motoria/ui';
import { DocumentLinks } from './DocumentLinks';

const TONES: Record<Charge['status'], 'success' | 'warning' | 'error' | 'info' | 'neutral'> = {
  PENDING: 'warning',
  PAID: 'success',
  FAILED: 'error',
  EXPIRED: 'neutral',
  REFUND_PENDING: 'info',
  REFUNDED: 'neutral',
};

/**
 * «Mis pagos» (add-integracion-omniabrain 2.1): cada cobro de la persona con su estado y, cuando existe, el enlace al
 * comprobante electronico y a la nota de credito del reembolso.
 */
export function MyPaymentsPage() {
  const { t } = useTranslation();
  const [page, setPage] = useState(0);
  const charges = useMyCharges(page);
  const items = charges.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('myPayments.subtitle')}>{t('myPayments.title')}</PageTitle>
      {charges.isLoading ? <Loading /> : null}
      <ErrorAlert error={charges.error} />
      {charges.data && items.length === 0 ? <EmptyState>{t('myPayments.empty')}</EmptyState> : null}
      <div className="m-grid">
        {items.map((charge) => (
          <ChargeCard key={charge.id} charge={charge} />
        ))}
      </div>
      {charges.data && charges.data.total > charges.data.size ? (
        <Pagination
          page={charges.data.page}
          size={charges.data.size}
          total={charges.data.total}
          onChange={setPage}
        />
      ) : null}
    </>
  );
}

function ChargeCard({ charge }: { charge: Charge }) {
  const { t } = useTranslation();
  const format = useFormat(charge.currency === 'USD' ? 'USD' : 'CRC');
  return (
    <Card title={t('chargePurpose.' + charge.purpose) + ' · ' + charge.description}>
      <p>
        <Badge tone={TONES[charge.status]}>{t('chargeStatus.' + charge.status)}</Badge>{' '}
        <strong>{format.price(charge.amount, charge.currency)}</strong>
      </p>
      <p className="m-text-muted">
        {t('myPayments.date')}: {format.dateTime(charge.paidAt ?? charge.createdAt)}
      </p>
      <DocumentLinks charge={charge} />
      <p>
        <Link to={'/payments/' + encodeURIComponent(charge.id)}>{t('myPayments.detail')}</Link>
      </p>
    </Card>
  );
}
