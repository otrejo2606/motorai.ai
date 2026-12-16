import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { CHARGE_WAITING_STATUSES, safeCheckoutUrl, useCharge, useSandboxComplete, type Charge } from '@motoria/api';
import { Alert, Button, Card, ErrorAlert, Loading, PageTitle, useFormat } from '@motoria/ui';

/**
 * Pagina de un cobro de Motoria (add-cobros-motoria): destino de regreso del proveedor y, con el proveedor de
 * desarrollo, la pantalla de pago simulado. Se actualiza sola mientras el proveedor no confirma.
 */
export function PaymentPage() {
  const { chargeId } = useParams();
  const { t } = useTranslation();
  const charge = useCharge(chargeId);
  const complete = useSandboxComplete();

  if (charge.isLoading) return <Loading />;
  if (!charge.data) return <ErrorAlert error={charge.error} />;
  const data = charge.data;

  return (
    <>
      <PageTitle subtitle={t('payment.secure')}>{t('payment.title')}</PageTitle>
      <ChargeSummary charge={data} />
      <ChargeOutcome charge={data} />
      {data.status === 'PENDING' ? (
        data.sandbox ? (
          <Card title={t('payment.sandboxNotice')}>
            <div className="m-actions">
              <Button
                disabled={complete.isPending}
                onClick={() => complete.mutate({ chargeId: data.id, succeed: true })}
              >
                {t('payment.sandboxPay')}
              </Button>
              <Button
                variant="secondary"
                disabled={complete.isPending}
                onClick={() => complete.mutate({ chargeId: data.id, succeed: false })}
              >
                {t('payment.sandboxDecline')}
              </Button>
            </div>
            <ErrorAlert error={complete.error} />
          </Card>
        ) : (
          <ExternalCheckout charge={data} />
        )
      ) : null}
    </>
  );
}

function ChargeSummary({ charge }: { charge: Charge }) {
  const { t } = useTranslation();
  const format = useFormat(charge.currency === 'USD' ? 'USD' : 'CRC');
  return (
    <Card>
      <dl className="m-dl">
        <div className="m-dl__row">
          <dt>{t('payment.concept')}</dt>
          <dd>
            {t('chargePurpose.' + charge.purpose)} · {charge.description}
          </dd>
        </div>
        <div className="m-dl__row">
          <dt>{t('payment.amount')}</dt>
          <dd>
            <strong>{format.price(charge.amount, charge.currency)}</strong>
          </dd>
        </div>
        <div className="m-dl__row">
          <dt>{t('payment.status')}</dt>
          <dd>{t('chargeStatus.' + charge.status)}</dd>
        </div>
      </dl>
      {charge.status === 'PENDING' ? (
        <p className="m-text-muted">{t('payment.expiresAt', { date: format.dateTime(charge.expiresAt) })}</p>
      ) : null}
    </Card>
  );
}

function ExternalCheckout({ charge }: { charge: Charge }) {
  const { t } = useTranslation();
  const url = safeCheckoutUrl(charge.checkoutUrl, window.location.origin);
  return (
    <Card>
      <p aria-live="polite">{t('payment.waiting')}</p>
      {url ? (
        <a className="m-btn m-btn--primary" href={url} rel="noopener noreferrer">
          {t('payment.payNow')}
        </a>
      ) : null}
    </Card>
  );
}

function ChargeOutcome({ charge }: { charge: Charge }) {
  const { t } = useTranslation();
  const back =
    charge.purpose === 'INSPECTION' || charge.purpose === 'PROMOTION' || charge.purpose === 'LISTING_PUBLICATION'
      ? '/my-listings'
      : '/sell';
  const backLink = (
    <p>
      <Link to={back}>{t('payment.back' + charge.purpose)}</Link>
    </p>
  );
  switch (charge.status) {
    case 'PAID':
      return (
        <Alert tone="success" title={t('payment.paidTitle')}>
          <p>{t('payment.paid' + charge.purpose)}</p>
          {backLink}
        </Alert>
      );
    case 'FAILED':
      return (
        <Alert tone="error" title={t('payment.failedTitle')}>
          <p>{t('payment.failedBody')}</p>
          {backLink}
        </Alert>
      );
    case 'EXPIRED':
      return (
        <Alert tone="warning" title={t('payment.expiredTitle')}>
          <p>{t('payment.expiredBody')}</p>
          {backLink}
        </Alert>
      );
    case 'REFUND_PENDING':
    case 'REFUNDED':
      return (
        <Alert tone="info" title={t('payment.refundTitle')}>
          <p>{t(charge.status === 'REFUNDED' ? 'payment.refundedBody' : 'payment.refundPendingBody')}</p>
          {backLink}
        </Alert>
      );
    default:
      return CHARGE_WAITING_STATUSES.includes(charge.status) ? null : backLink;
  }
}
