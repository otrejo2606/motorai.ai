import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { Card, PageTitle } from '@motoria/ui';
import { SAFETY_TIPS } from '../components/SafetyTips';
import { usePageMeta } from '../seo';

/** Consejos de seguridad para comprar y vender un carro usado (enlazada desde «Contactar al vendedor»). */
export function SafetyTipsPage() {
  const { t } = useTranslation();
  usePageMeta({ title: t('safety.pageTitle'), description: t('safety.pageSubtitle') });
  return (
    <article>
      <PageTitle subtitle={t('safety.pageSubtitle')}>{t('safety.pageTitle')}</PageTitle>
      <div className="m-grid">
        {SAFETY_TIPS.map((tip) => (
          <Card key={tip} title={t('safety.tips.' + tip + '.title')}>
            <p>{t('safety.tips.' + tip + '.body')}</p>
          </Card>
        ))}
      </div>
      <p>
        <Link to="/search">{t('safety.back')}</Link>
      </p>
    </article>
  );
}
