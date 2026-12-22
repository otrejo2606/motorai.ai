import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  safeFormAction,
  useHostedCheckoutForm,
  type Charge,
  type HostedCheckoutForm,
  type HostedPaymentResult,
} from '@motoria/api';
import { Alert, Button, Card, ErrorAlert, errorCode } from '@motoria/ui';

/**
 * Pago con formulario firmado (add-pagos-cybersource). Al pulsar «Pagar con tarjeta» el backend firma los campos de un
 * intento nuevo y el navegador los envia por POST a la pagina segura del procesador. No es un fetch: la persona sale de
 * Motoria y escribe la tarjeta solo alla.
 */
export function HostedCheckout({ charge, retry }: { charge: Charge; retry: boolean }) {
  const { t, i18n } = useTranslation();
  const prepare = useHostedCheckoutForm();
  const [form, setForm] = useState<HostedCheckoutForm | null>(null);
  const [invalid, setInvalid] = useState(false);

  const start = () => {
    setInvalid(false);
    prepare.mutate(
      { chargeId: charge.id, language: i18n.language },
      {
        onSuccess: (data) => {
          if (data.method === 'POST' && safeFormAction(data.action)) setForm(data);
          else setInvalid(true);
        },
      },
    );
  };

  return (
    <Card>
      <p className="m-text-muted">{t('hostedPayment.cardNotice')}</p>
      {form ? (
        <AutoSubmitForm form={form} />
      ) : (
        <div className="m-actions">
          <Button disabled={prepare.isPending} onClick={start}>
            {retry ? t('hostedPayment.retry') : t('hostedPayment.payWithCard')}
          </Button>
        </div>
      )}
      {errorCode(prepare.error) === 'PAYMENT_CHARGE_INVALID_STATE' ? (
        <Alert tone="warning">{t('hostedPayment.aboutToExpire')}</Alert>
      ) : (
        <ErrorAlert error={prepare.error} />
      )}
      {invalid ? <Alert tone="error">{t('hostedPayment.formError')}</Alert> : null}
    </Card>
  );
}

/** Formulario oculto con los campos firmados; se envia solo una vez al montarse. */
export function AutoSubmitForm({ form }: { form: HostedCheckoutForm }) {
  const { t } = useTranslation();
  const ref = useRef<HTMLFormElement>(null);
  const action = safeFormAction(form.action);
  useEffect(() => {
    if (action) ref.current?.submit();
  }, [action]);
  if (!action) return null;
  return (
    <form ref={ref} method="post" action={action} acceptCharset="UTF-8" data-testid="hosted-checkout-form">
      {Object.entries(form.fields).map(([name, value]) => (
        <input key={name} type="hidden" name={name} value={value} />
      ))}
      <p aria-live="polite">{t('hostedPayment.redirecting')}</p>
    </form>
  );
}

/**
 * Mensaje de lo que respondio la pagina de pago mientras el cobro sigue pendiente. El estado real del cobro solo
 * cambia con la notificacion firmada del procesador; esta pagina se actualiza sola.
 */
export function HostedPaymentNotice({ result }: { result: HostedPaymentResult }) {
  const { t } = useTranslation();
  switch (result) {
    case 'approved':
      return (
        <Alert tone="success" title={t('hostedPayment.approvedTitle')}>
          <p aria-live="polite">{t('hostedPayment.approvedConfirming')}</p>
        </Alert>
      );
    case 'declined':
      return (
        <Alert tone="error" title={t('hostedPayment.declinedTitle')}>
          <p>{t('hostedPayment.declinedBody')}</p>
        </Alert>
      );
    case 'review':
      return (
        <Alert tone="warning" title={t('hostedPayment.reviewTitle')}>
          <p>{t('hostedPayment.reviewBody')}</p>
        </Alert>
      );
    case 'cancelled':
      return (
        <Alert tone="info" title={t('hostedPayment.cancelledTitle')}>
          <p>{t('hostedPayment.cancelledBody')}</p>
        </Alert>
      );
    default:
      return (
        <Alert tone="error" title={t('hostedPayment.errorTitle')}>
          <p>{t('hostedPayment.errorBody')}</p>
        </Alert>
      );
  }
}
