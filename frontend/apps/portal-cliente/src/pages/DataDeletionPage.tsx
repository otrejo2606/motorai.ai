import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { Card, PageTitle } from '@motoria/ui';
import { usePageMeta } from '../seo';
import { DATA_DELETION_PATH, appConfig, oidcSettings } from '../config';

/** Cuentas vinculadas en la consola de cuenta de Keycloak (Google o Facebook se quitan ahi). */
export function linkedAccountsUrl(authority: string): string | null {
  const base = authority.trim().replace(/\/+$/, '');
  return base ? base + '/account/account-security/linked-accounts' : null;
}

const GOOGLE_CONNECTIONS_URL = 'https://myaccount.google.com/connections';

/**
 * «Eliminar sus datos» (Ley 8968): que recibe Motoria al ingresar con Google o Facebook, como quitar la conexion y
 * como pedir la supresion de la cuenta. Publica: es la URL de instrucciones de eliminacion de datos que piden Meta y
 * Google. La solicitud se atiende por correo (VITE_MOTORIA_PRIVACY_EMAIL) o WhatsApp; no hay borrado automatico.
 */
export function DataDeletionPage({
  authority = oidcSettings.authority,
  privacyEmail = appConfig.privacyEmail,
  whatsappNumber = appConfig.whatsappNumber,
}: {
  authority?: string;
  privacyEmail?: string;
  whatsappNumber?: string;
}) {
  const { t } = useTranslation();
  usePageMeta({ title: t('dataDeletion.title'), description: t('dataDeletion.intro'), canonicalPath: DATA_DELETION_PATH });
  const linked = linkedAccountsUrl(authority);
  const subject = encodeURIComponent(t('dataDeletion.request.subject'));
  return (
    <>
      <PageTitle subtitle={t('dataDeletion.intro')}>{t('dataDeletion.title')}</PageTitle>
      <Card title={t('dataDeletion.received.title')}>
        <p>{t('dataDeletion.received.body')}</p>
      </Card>
      <Card title={t('dataDeletion.unlink.title')}>
        <ol>
          {linked ? (
            <li>
              {t('dataDeletion.unlink.motoria')} <a href={linked}>{t('dataDeletion.unlink.motoriaLink')}</a>{' '}
              {t('dataDeletion.unlink.motoriaEnd')}
            </li>
          ) : null}
          <li>{t('dataDeletion.unlink.facebook')}</li>
          <li>
            {t('dataDeletion.unlink.google')}{' '}
            <a href={GOOGLE_CONNECTIONS_URL} target="_blank" rel="noopener noreferrer">
              {t('dataDeletion.unlink.googleLink')}
            </a>{' '}
            {t('dataDeletion.unlink.googleEnd')}
          </li>
        </ol>
        <p>{t('dataDeletion.unlink.note')}</p>
      </Card>
      <Card title={t('dataDeletion.request.title')}>
        {privacyEmail ? (
          <p>
            {t('dataDeletion.request.emailBefore')}{' '}
            <a href={`mailto:${privacyEmail}?subject=${subject}`}>{privacyEmail}</a>{' '}
            {t('dataDeletion.request.emailAfter')}
          </p>
        ) : whatsappNumber ? (
          <p>
            {t('dataDeletion.request.whatsapp')}{' '}
            <a href={`https://wa.me/${whatsappNumber}`} target="_blank" rel="noopener noreferrer">
              {t('dataDeletion.request.whatsappLink')}
            </a>
          </p>
        ) : (
          <p>{t('dataDeletion.request.generic')}</p>
        )}
        <p>{t('dataDeletion.request.verify')}</p>
        <p>{t('dataDeletion.request.retention')}</p>
        <p>{t('dataDeletion.request.law')}</p>
      </Card>
      <Card title={t('dataDeletion.self.title')}>
        <ul>
          <li>
            <Link to="/consents">{t('dataDeletion.self.consents')}</Link>
          </li>
          <li>
            <Link to="/ubicacion">{t('dataDeletion.self.location')}</Link>
          </li>
          <li>
            <Link to="/mi-garaje">{t('dataDeletion.self.garage')}</Link>
          </li>
        </ul>
      </Card>
    </>
  );
}
