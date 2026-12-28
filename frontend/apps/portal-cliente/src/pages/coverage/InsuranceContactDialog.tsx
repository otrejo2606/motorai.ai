import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  ApiError,
  insuranceContactPayload,
  safePartnerUrl,
  useCoverageSettings,
  useRequestInsuranceContact,
  type CoverageRequestOrigin,
  type InsuranceContactResult,
  type ManualCoverageVehicle,
  type Uuid,
} from '@motoria/api';
import { Alert, Button, Card, CheckboxField, Dialog, ErrorAlert, useSignIn } from '@motoria/ui';
import { InsuranceQuoteActions } from './InsuranceQuoteFlow';
import './coverage.css';

/** El carro de la solicitud segun el origen (ficha, informe propio, informe compartido, certificacion o Mi Garaje). */
export interface InsuranceContactTarget {
  listingId?: Uuid | null;
  verificationOrderId?: Uuid | null;
  reportToken?: string | null;
  inspectionId?: Uuid | null;
  vehicle?: ManualCoverageVehicle | null;
}

/**
 * «Solicitar contacto de …» (add-respaldo-aliados, design D13), desde D14 solo como respaldo de la cotización en línea
 * («Prefiero que me contacten»). Muestra quien asesora (la corredora y su licencia) y
 * quien respalda la cobertura, pide la autorizacion explicita para compartir nombre, telefono y el carro, y deja claro
 * que puede seguir con la compra sin pedir seguro. Componente reutilizable: «Mi Garaje» lo usa con origen MI_GARAJE.
 */
export function InsuranceContactDialog({
  origin,
  target,
  open,
  onClose,
}: {
  origin: CoverageRequestOrigin;
  target: InsuranceContactTarget;
  open: boolean;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const settings = useCoverageSettings();
  const request = useRequestInsuranceContact();
  const [consent, setConsent] = useState(false);
  const [showConsentError, setShowConsentError] = useState(false);
  const [done, setDone] = useState<InsuranceContactResult | null>(null);
  const broker = settings.data?.insuranceBroker;
  const name = broker?.name ?? '';
  const payload = insuranceContactPayload(origin, target, settings.data?.consentVersion ?? '');
  const error = request.error instanceof ApiError ? request.error : null;
  const duplicate = error?.code === 'COVERAGE_REQUEST_DUPLICATE' ? error.details[0] ?? '' : null;
  const needsProfile = error?.code === 'COVERAGE_CONTACT_PHONE_REQUIRED';

  const close = () => {
    setDone(null);
    setConsent(false);
    setShowConsentError(false);
    request.reset();
    onClose();
  };

  const submit = () => {
    if (!payload) return;
    if (!consent) {
      setShowConsentError(true);
      return;
    }
    request.mutate(payload, { onSuccess: (result) => setDone(result) });
  };

  const whatsapp = safePartnerUrl(done?.request.handoff?.whatsappUrl);

  return (
    <Dialog
      open={open}
      title={t('coverage.broker.title', { broker: name })}
      onClose={close}
      footer={
        done ? (
          <Link className="m-btn m-btn--primary" to="/mis-respaldos" onClick={close}>
            {t('coverage.dialog.goMine')}
          </Link>
        ) : auth.isAuthenticated ? (
          <>
            <Button variant="secondary" onClick={close}>
              {t('common.cancel')}
            </Button>
            <Button onClick={submit} loading={request.isPending} disabled={!payload || !broker?.available}>
              {t('coverage.broker.submit')}
            </Button>
          </>
        ) : (
          <Button onClick={signIn}>{t('coverage.broker.signIn')}</Button>
        )
      }
    >
      {done ? (
        <Alert tone="success" title={t('coverage.broker.doneTitle', { code: done.request.code })}>
          <p>{t('coverage.broker.doneBody', { broker: done.brokerName })}</p>
          {whatsapp ? (
            <p>
              <a className="m-btn m-btn--secondary" href={whatsapp} target="_blank" rel="noopener noreferrer">
                {t('coverage.dialog.continueWhatsapp')}
              </a>
            </p>
          ) : null}
        </Alert>
      ) : (
        <>
          <dl className="m-coverage-who">
            <dt>{t('coverage.broker.advisor', { broker: name })}</dt>
            {broker?.license ? <dd>{t('coverage.broker.license', { license: broker.license })}</dd> : null}
            <dt>{t('coverage.broker.backer', { broker: name })}</dt>
          </dl>
          <p>{t('coverage.broker.intro')}</p>
          <CheckboxField
            label={t('coverage.broker.consent', { broker: name })}
            checked={consent}
            onChange={(event) => {
              setConsent(event.target.checked);
              setShowConsentError(false);
            }}
            error={showConsentError ? t('coverage.dialog.consentRequired') : undefined}
          />
          <p className="m-field__hint">{t('coverage.broker.phoneHint')}</p>
          <Alert tone="info">{t('coverage.broker.optional')}</Alert>
          {duplicate !== null ? (
            <Alert tone="warning">{t('coverage.dialog.duplicate', { code: duplicate })}</Alert>
          ) : (
            <ErrorAlert error={request.error} />
          )}
          {needsProfile ? (
            <p>
              <Link to="/profile" onClick={close}>
                {t('coverage.broker.goProfile')}
              </Link>
            </p>
          ) : null}
        </>
      )}
    </Dialog>
  );
}

/**
 * Seguro desde la ficha, los informes y «Mi Garaje» (origen LISTING, VERIFICATION_REPORT, SHARED_REPORT,
 * CERTIFICATION_REPORT o MI_GARAJE). Desde D14 el camino principal es «Cotizar seguro en línea»; el contacto con la
 * corredora queda como respaldo («Prefiero que me contacten») o como único camino si el cotizador está apagado.
 */
export function InsuranceContactButton({
  origin,
  target,
  variant = 'primary',
}: {
  origin: CoverageRequestOrigin;
  target: InsuranceContactTarget;
  variant?: 'primary' | 'secondary';
}) {
  return (
    <InsuranceQuoteActions
      origin={origin}
      target={target}
      variant={variant}
      renderContact={({ open, onClose }) => (
        <InsuranceContactDialog origin={origin} target={target} open={open} onClose={onClose} />
      )}
    />
  );
}

/** Tarjeta para informes compartibles: el botón y la aclaración de que el seguro es opcional. */
export function InsuranceContactCard({ origin, target }: { origin: CoverageRequestOrigin; target: InsuranceContactTarget }) {
  const { t } = useTranslation();
  const settings = useCoverageSettings();
  const quoteOn = Boolean(settings.data?.insuranceQuote?.available);
  if (!quoteOn && !settings.data?.insuranceBroker.available) return null;
  return (
    <Card title={t('coverage.cta.title')}>
      <p>{quoteOn ? t('coverage.quote.optional') : t('coverage.broker.optional')}</p>
      <div className="m-coverage-actions">
        <InsuranceContactButton origin={origin} target={target} />
      </div>
    </Card>
  );
}
