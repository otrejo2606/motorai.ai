import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { CHARGE_STATUSES, useAdminCharges, useRefundCharge, type Charge, type ChargeStatus } from '@motoria/api';
import {
  Badge,
  Button,
  Card,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  TextField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { pageFrom } from './params';

const TONES: Record<ChargeStatus, 'success' | 'warning' | 'error' | 'info' | 'neutral'> = {
  PENDING: 'warning',
  PAID: 'success',
  FAILED: 'error',
  EXPIRED: 'neutral',
  REFUND_PENDING: 'info',
  REFUNDED: 'neutral',
};

/** Reembolso de un cobro pagado: solo el ADMIN, con motivo obligatorio que queda en el cobro. */
function RefundForm({ charge }: { charge: Charge }) {
  const { t } = useTranslation();
  const refund = useRefundCharge();
  const [reason, setReason] = useState('');
  return (
    <form
      className="m-form"
      onSubmit={(event) => {
        event.preventDefault();
        if (reason.trim() !== '') refund.mutate({ chargeId: charge.id, reason: reason.trim() });
      }}
    >
      <TextField
        label={t('backoffice.payments.refundReason')}
        maxLength={300}
        required
        value={reason}
        onChange={(event) => setReason(event.target.value)}
      />
      <Button type="submit" variant="danger" loading={refund.isPending} disabled={reason.trim() === ''}>
        {t('backoffice.payments.refundConfirm')}
      </Button>
      {refund.isSuccess ? <Badge tone="success">{t('backoffice.payments.refunded')}</Badge> : null}
      <ErrorAlert error={refund.error} />
    </form>
  );
}

export function PaymentsPage({ canRefund }: { canRefund: boolean }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const [searchParams, setSearchParams] = useSearchParams();
  const requested = searchParams.get('status') ?? '';
  const status = (CHARGE_STATUSES as readonly string[]).includes(requested) ? (requested as ChargeStatus) : '';
  const page = pageFrom(searchParams);
  const charges = useAdminCharges(status, page);
  const statusOptions = useEnumOptions(CHARGE_STATUSES, 'chargeStatus');
  const [open, setOpen] = useState<string | null>(null);
  const items = charges.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('backoffice.payments.subtitle')}>{t('backoffice.payments.title')}</PageTitle>
      <SelectField
        label={t('backoffice.payments.status')}
        placeholder={t('backoffice.payments.all')}
        options={statusOptions}
        value={status}
        onChange={(event) => setSearchParams(event.target.value ? { status: event.target.value } : {})}
      />
      {charges.isLoading ? <Loading /> : null}
      <ErrorAlert error={charges.error} />
      {charges.data && items.length === 0 ? <EmptyState>{t('backoffice.payments.empty')}</EmptyState> : null}
      <div className="m-grid">
        {items.map((charge) => (
          <Card key={charge.id} title={t('chargePurpose.' + charge.purpose) + ' · ' + charge.description}>
            <p>
              <Badge tone={TONES[charge.status]}>{t('chargeStatus.' + charge.status)}</Badge>{' '}
              <strong>{format.price(charge.amount, charge.currency)}</strong>
            </p>
            <p className="m-text-muted">
              {t('backoffice.payments.date')}: {format.dateTime(charge.createdAt)}
            </p>
            {canRefund && charge.status === 'PAID' ? (
              open === charge.id ? (
                <RefundForm charge={charge} />
              ) : (
                <Button variant="secondary" onClick={() => setOpen(charge.id)}>
                  {t('backoffice.payments.refund')}
                </Button>
              )
            ) : null}
          </Card>
        ))}
      </div>
      {charges.data && charges.data.total > charges.data.size ? (
        <Pagination
          page={charges.data.page}
          size={charges.data.size}
          total={charges.data.total}
          onChange={(next) => setSearchParams({ ...(status ? { status } : {}), page: String(next) })}
        />
      ) : null}
    </>
  );
}
