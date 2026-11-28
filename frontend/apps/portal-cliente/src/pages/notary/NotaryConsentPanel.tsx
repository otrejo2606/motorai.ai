import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  NOTARY_CONSENTS,
  useWithdrawNotaryConsent,
  type NotaryApplication,
  type NotaryConsent,
} from '@motoria/api';
import { Alert, Badge, Button, Card, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { NotaryErrorAlert } from './NotaryErrorAlert';

/**
 * Consentimientos del notario (design D13 de add-inscripcion-notarios). Se gestionan aqui y no en /consents del portal.
 * Retirar uno es posible en cualquier estado, queda registrado y deja al notario sin asignar; antes de retirarlo se
 * le advierte, con mas detalle si la solicitud esta en revision o aprobada.
 */
export function NotaryConsentPanel({ application }: { application: NotaryApplication }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const withdraw = useWithdrawNotaryConsent();
  const [confirming, setConfirming] = useState<NotaryConsent | null>(null);
  const critical = ['PENDING', 'ACTIVE', 'SUSPENDED'].includes(application.status);

  const view = (consent: NotaryConsent) =>
    consent === 'DATA_PROCESSING'
      ? {
          version: application.dataConsentVersion,
          at: application.dataConsentAt,
          revokedAt: application.dataConsentRevokedAt,
          revokedVersion: application.dataConsentRevokedVersion,
        }
      : {
          version: application.termsVersion,
          at: application.termsAcceptedAt,
          revokedAt: application.termsRevokedAt,
          revokedVersion: application.termsRevokedVersion,
        };

  return (
    <Card title={t('notary.portal.consentsTitle')}>
      {!application.consentsInForce && application.status !== 'DRAFT' ? (
        <Alert tone="warning">
          <p>{t('notary.portal.consentMissing')}</p>
        </Alert>
      ) : null}
      <ul>
        {NOTARY_CONSENTS.map((consent) => {
          const current = view(consent);
          return (
            <li key={consent}>
              <strong>{t('notary.consent.' + consent)}</strong>{' '}
              {current.version && current.at ? (
                <Badge tone="success">
                  {t('notary.portal.consentGranted', { version: current.version, date: format.dateTime(current.at) })}
                </Badge>
              ) : (
                <Badge tone="warning">{t('notary.portal.consentNotGiven')}</Badge>
              )}
              {current.revokedAt ? (
                <p className="m-field__hint">
                  {t('notary.portal.consentRevoked', {
                    version: current.revokedVersion ?? '',
                    date: format.dateTime(current.revokedAt),
                  })}
                </p>
              ) : null}
              {current.version && confirming !== consent ? (
                <div className="m-actions">
                  <Button variant="secondary" onClick={() => setConfirming(consent)}>
                    {t('notary.portal.withdraw')}
                  </Button>
                </div>
              ) : null}
              {confirming === consent ? (
                <Alert tone="warning" title={t('notary.portal.withdrawTitle')}>
                  <p>{critical ? t('notary.portal.withdrawWarningActive') : t('notary.portal.withdrawWarning')}</p>
                  <div className="m-actions">
                    <Button
                      variant="danger"
                      loading={withdraw.isPending}
                      onClick={() => withdraw.mutate(consent, { onSuccess: () => setConfirming(null) })}
                    >
                      {t('notary.portal.withdrawConfirm')}
                    </Button>
                    <Button variant="secondary" disabled={withdraw.isPending} onClick={() => setConfirming(null)}>
                      {t('notary.portal.withdrawCancel')}
                    </Button>
                  </div>
                </Alert>
              ) : null}
            </li>
          );
        })}
      </ul>
      <NotaryErrorAlert error={withdraw.error} />
    </Card>
  );
}
