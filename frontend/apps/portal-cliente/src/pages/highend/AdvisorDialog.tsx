import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import { useAskAdvisor, type AdvisorRequestKind } from '@motoria/api';
import { Alert, Button, Dialog, ErrorAlert, TextAreaField, errorCode, useSignIn } from '@motoria/ui';

/**
 * «Hablar con asesor» y «Solicitar precio» (add-gama-alta-coleccion): el comprador deja una solicitud y un asesor de
 * Motoria lo contacta; desde el backoffice se pasa a la venta asistida. Sin sesión, el botón lleva a iniciar sesión.
 */
export function AdvisorButton({
  listingId,
  kind,
  className,
  children,
}: {
  listingId: string;
  kind: AdvisorRequestKind;
  className?: string;
  children: React.ReactNode;
}) {
  const auth = useAuth();
  const signIn = useSignIn();
  const [open, setOpen] = useState(false);
  return (
    <>
      <button
        type="button"
        className={className}
        onClick={() => (auth.isAuthenticated ? setOpen(true) : signIn())}
      >
        {children}
      </button>
      {open ? <AdvisorDialog listingId={listingId} kind={kind} onClose={() => setOpen(false)} /> : null}
    </>
  );
}

export function AdvisorDialog({
  listingId,
  kind,
  onClose,
}: {
  listingId: string;
  kind: AdvisorRequestKind;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const ask = useAskAdvisor();
  const [message, setMessage] = useState('');
  const done = ask.isSuccess || errorCode(ask.error) === 'HIGH_END_REQUEST_ALREADY_OPEN';
  const needsIdentity = errorCode(ask.error) === 'HIGH_END_VERIFIED_BUYERS_ONLY';
  return (
    <Dialog
      open
      title={kind === 'PRICE' ? t('highEnd.detail.priceTitle') : t('highEnd.detail.advisorTitle')}
      onClose={onClose}
      footer={
        done ? (
          <Button onClick={onClose}>{t('common.close')}</Button>
        ) : (
          <>
            <Button variant="secondary" onClick={onClose}>
              {t('highEnd.detail.cancel')}
            </Button>
            <Button
              loading={ask.isPending}
              disabled={needsIdentity}
              onClick={() => ask.mutate({ listingId, kind, message: message.trim() || null })}
            >
              {t('highEnd.detail.send')}
            </Button>
          </>
        )
      }
    >
      {done ? (
        <Alert tone="success">{ask.isSuccess ? t('highEnd.detail.sent') : t('errors.HIGH_END_REQUEST_ALREADY_OPEN')}</Alert>
      ) : (
        <>
          <p>{kind === 'PRICE' ? t('highEnd.detail.priceBody') : t('highEnd.detail.advisorBody')}</p>
          <TextAreaField
            label={t('highEnd.detail.message')}
            value={message}
            maxLength={1000}
            rows={3}
            onChange={(event) => setMessage(event.target.value)}
          />
          {needsIdentity ? (
            <Alert tone="info">
              <p>{t('highEnd.detail.verifiedOnlyNote')}</p>
              <Link to="/identity">{t('highEnd.detail.verifyIdentity')}</Link>
            </Alert>
          ) : (
            <ErrorAlert error={ask.error} />
          )}
        </>
      )}
    </Dialog>
  );
}
