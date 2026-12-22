import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { Alert, Card, PageTitle } from '@motoria/ui';
import { usePageMeta } from '../seo';
import { DATA_DELETION_PATH, PRIVACY_PATH, TERMS_PATH, appConfig } from '../config';

/** Fecha de la versión de trabajo de los textos legales (se cambia al editar los textos). */
export const LEGAL_DRAFT_DATE = '2026-12-22';

interface LegalSection {
  title: string;
  body: string[];
}

/**
 * Documento legal del portal. Hoy son BORRADORES pendientes de revisión legal y la página lo dice arriba, a la vista:
 * describen lo que el sistema hace, sin citar normas que nadie ha verificado.
 */
function LegalPage({ kind, privacyEmail }: { kind: 'privacy' | 'terms'; privacyEmail: string }) {
  const { t, i18n } = useTranslation();
  const path = kind === 'privacy' ? PRIVACY_PATH : TERMS_PATH;
  usePageMeta({ title: t('legal.' + kind + '.title'), description: t('legal.' + kind + '.intro'), canonicalPath: path });
  const sections = t('legal.' + kind + '.sections', { returnObjects: true }) as LegalSection[];
  const date = new Intl.DateTimeFormat(i18n.language === 'en' ? 'en-US' : 'es-CR', { dateStyle: 'long', timeZone: 'UTC' }).format(
    new Date(LEGAL_DRAFT_DATE),
  );
  return (
    <>
      <PageTitle subtitle={t('legal.' + kind + '.intro')}>{t('legal.' + kind + '.title')}</PageTitle>
      <Alert tone="warning" title={t('legal.draftTitle')}>
        <span data-testid="legal-draft">
          {t('legal.draftBody')} {t('legal.updated', { date })}
        </span>
      </Alert>
      {(Array.isArray(sections) ? sections : []).map((section, index) => (
        <Card key={section.title} title={index + 1 + '. ' + section.title}>
          {section.body.map((paragraph) => (
            <p key={paragraph}>{paragraph}</p>
          ))}
        </Card>
      ))}
      <Card title={t('legal.contactTitle')}>
        {privacyEmail ? (
          <p>
            {t('legal.contactEmail')} <a href={'mailto:' + privacyEmail}>{privacyEmail}</a>.
          </p>
        ) : (
          <p>{t('legal.contactGeneric')}</p>
        )}
        <p>
          {t('legal.seeAlso')}{' '}
          {kind === 'privacy' ? <Link to={TERMS_PATH}>{t('legal.links.terms')}</Link> : <Link to={PRIVACY_PATH}>{t('legal.links.privacy')}</Link>}
          {' · '}
          <Link to="/consents">{t('legal.links.consents')}</Link>
          {' · '}
          <Link to={DATA_DELETION_PATH}>{t('legal.links.deletion')}</Link>
        </p>
      </Card>
    </>
  );
}

export function PrivacyPage({ privacyEmail = appConfig.privacyEmail }: { privacyEmail?: string }) {
  return <LegalPage kind="privacy" privacyEmail={privacyEmail} />;
}

export function TermsPage({ privacyEmail = appConfig.privacyEmail }: { privacyEmail?: string }) {
  return <LegalPage kind="terms" privacyEmail={privacyEmail} />;
}
