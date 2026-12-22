import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import { depositFor, safeCheckoutUrl, useReserveDeposit, type HighEndTerms } from '@motoria/api';
import { Alert, Button, Dialog, ErrorAlert, errorCode, useFormat, useSignIn } from '@motoria/ui';
import { appConfig } from '../../config';
import { paymentPath, rememberPaymentReturn, withReturnTo } from '../payments/paymentReturn';

/**
 * «Reservar con depósito» (add-gama-alta-coleccion): cobro en línea en la moneda del anuncio (₡500 000 o US$1 000 por
 * defecto) con el módulo de pagos. Pagado, el anuncio muestra «Reservado» por los días configurados.
 */
export function ReserveButton({
  listingId,
  currency,
  terms,
  className,
  disabled,
}: {
  listingId: string;
  currency: string;
  terms: HighEndTerms;
  className?: string;
  disabled?: boolean;
}) {
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const [open, setOpen] = useState(false);
  return (
    <>
      <button
        type="button"
        className={className}
        disabled={disabled}
        onClick={() => (auth.isAuthenticated ? setOpen(true) : signIn())}
      >
        {t('highEnd.detail.reserve')}
      </button>
      {open ? (
        <ReserveDialog listingId={listingId} currency={currency} terms={terms} onClose={() => setOpen(false)} />
      ) : null}
    </>
  );
}

function ReserveDialog({
  listingId,
  currency,
  terms,
  onClose,
}: {
  listingId: string;
  currency: string;
  terms: HighEndTerms;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const format = useFormat(appConfig.currency);
  const reserve = useReserveDeposit();
  const deposit = depositFor(terms, currency);
  const amount = format.price(deposit.amount, deposit.currency);
  const back = '/listings/' + encodeURIComponent(listingId);
  const needsIdentity = errorCode(reserve.error) === 'HIGH_END_VERIFIED_BUYERS_ONLY';
  const pay = () =>
    reserve.mutate(listingId, {
      onSuccess: (checkout) => {
        rememberPaymentReturn(checkout.chargeId, back);
        const url = safeCheckoutUrl(checkout.checkoutUrl, window.location.origin);
        if (url && url.startsWith('/')) navigate(withReturnTo(url, back));
        else if (url) window.location.assign(url);
        else navigate(paymentPath(checkout.chargeId, back));
      },
    });
  return (
    <Dialog
      open
      title={t('highEnd.detail.reserveTitle')}
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            {t('highEnd.detail.cancel')}
          </Button>
          <Button loading={reserve.isPending} disabled={needsIdentity} onClick={pay}>
            {t('highEnd.detail.reservePay', { amount })}
          </Button>
        </>
      }
    >
      <p>{t('highEnd.detail.reserveBody', { amount, days: terms.reservationDays })}</p>
      {needsIdentity ? (
        <Alert tone="info">
          <p>{t('highEnd.detail.reserveNeedsIdentity')}</p>
          <Link to="/identity">{t('highEnd.detail.verifyIdentity')}</Link>
        </Alert>
      ) : (
        <ErrorAlert error={reserve.error} />
      )}
    </Dialog>
  );
}
