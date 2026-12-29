import { useEffect } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  CHARGE_WAITING_STATUSES,
  parseHostedPaymentResult,
  safeCheckoutUrl,
  useCharge,
  useSandboxComplete,
  type Charge,
  type HostedPaymentResult,
} from '@motoria/api';
import { Alert, Button, Card, ErrorAlert, Loading, PageTitle, useFormat } from '@motoria/ui';
import { DocumentLinks } from './DocumentLinks';
import { HostedCheckout, HostedPaymentNotice } from './HostedCheckout';
import { recallPaymentReturn, rememberPaymentReturn, safeReturnPath } from './paymentReturn';

/**
 * Pagina de un cobro de Motoria (add-cobros-motoria): destino de regreso del proveedor y, con el proveedor de
 * desarrollo, la pantalla de pago simulado. Se actualiza sola mientras el proveedor no confirma.
 */
export function PaymentPage() {
  const { chargeId } = useParams();
  const [searchParams] = useSearchParams();
  const { t } = useTranslation();
  const charge = useCharge(chargeId);
  const complete = useSandboxComplete();
  // Regreso al flujo que origino el cobro (por ejemplo el borrador del anuncio): ?returnTo= o lo guardado al pagar.
  const returnParam = safeReturnPath(searchParams.get('returnTo'));
  useEffect(() => {
    if (chargeId && returnParam) rememberPaymentReturn(chargeId, returnParam);
  }, [chargeId, returnParam]);
  const returnTo = returnParam ?? (chargeId ? recallPaymentReturn(chargeId) : null);
  // Lo que respondio la pagina de pago del procesador (add-pagos-cybersource); solo elige el mensaje.
  const hostedResult = parseHostedPaymentResult(searchParams.get('resultado'));

  if (charge.isLoading) return <Loading />;
  if (!charge.data) return <ErrorAlert error={charge.error} />;
  const data = charge.data;

  return (
    <>
      <PageTitle subtitle={t('payment.secure')}>{t('payment.title')}</PageTitle>
      <ChargeSummary charge={data} />
      {data.status === 'PENDING' && hostedResult ? <HostedPaymentNotice result={hostedResult} /> : null}
      <ChargeOutcome charge={data} returnTo={returnTo} hostedResult={hostedResult} />
      <DocumentLinks charge={data} />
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
        ) : data.checkoutForm ? (
          hostedResult === 'approved' || hostedResult === 'review' ? null : (
            <HostedCheckout charge={data} retry={hostedResult !== null} />
          )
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
  // Cobro manual (OmniaBrain sin enlace de pago en linea): el equipo envia las instrucciones y confirma el pago.
  const samePage = url !== null && url.split('#')[0].split('?')[0] === window.location.pathname;
  if (samePage) {
    return (
      <Card>
        <p aria-live="polite">{t('payment.manualNotice')}</p>
      </Card>
    );
  }
  return (
    <Card>
      <p aria-live="polite">{t(url ? 'payment.waitingOrPay' : 'payment.waiting')}</p>
      {url ? (
        <a className="m-btn m-btn--primary" href={url} rel="noopener noreferrer">
          {t('payment.payNow')}
        </a>
      ) : null}
    </Card>
  );
}

function ChargeOutcome({
  charge,
  returnTo,
  hostedResult,
}: {
  charge: Charge;
  returnTo: string | null;
  hostedResult: HostedPaymentResult | null;
}) {
  const { t } = useTranslation();
  const fallback =
    charge.purpose === 'VERIFICATION_ORDER'
      ? '/mis-verificaciones'
      : charge.purpose === 'CAR_SERVICE'
        ? '/mis-servicios'
        : charge.purpose === 'INSPECTION' ||
          charge.purpose === 'PROMOTION' ||
          charge.purpose === 'LISTING_PUBLICATION' ||
          charge.purpose === 'INCLUDED_WARRANTY'
        ? '/my-listings'
        : '/sell';
  const backLink = (
    <p>
      <Link to={returnTo ?? fallback}>
        {returnTo && charge.purpose === 'REGISTRY_REQUEST'
          ? t('payment.backToDraft')
          : t('payment.back' + charge.purpose)}
      </Link>
    </p>
  );
  switch (charge.status) {
    case 'PAID':
      return (
        <Alert
          tone="success"
          title={hostedResult === 'approved' ? t('hostedPayment.approvedTitle') : t('payment.paidTitle')}
        >
          <p>{t('payment.paid' + charge.purpose)}</p>
          {backLink}
        </Alert>
      );
    case 'FAILED':
      return (
        <Alert
          tone="error"
          title={hostedResult === 'declined' ? t('hostedPayment.declinedTitle') : t('payment.failedTitle')}
        >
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
