import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAgencyPlans } from '@motoria/api';
import { Alert, Card, ErrorAlert, Loading, PageTitle, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { usePageMeta } from '../../seo';
import { agencyContact } from './agencyContact';

/**
 * «Agencias» (add-plan-maestro-comercial D5): tabla de planes mensuales por anuncios activos, desde la configuracion del
 * backend (nunca escritos aqui), y un contacto. Durante el piloto las agencias publican gratis.
 */
export function AgenciesPage() {
  const { t } = useTranslation();
  usePageMeta({ title: t('commercial.agencies.seoTitle'), description: t('commercial.agencies.intro'), canonicalPath: '/agencias' });
  const plans = useAgencyPlans();
  const format = useFormat('USD');
  const contact = agencyContact(plans.data?.contactEmail, appConfig.whatsappNumber, t('commercial.agencies.message'));

  return (
    <>
      <PageTitle subtitle={t('commercial.agencies.subtitle')}>{t('commercial.agencies.title')}</PageTitle>
      <p>{t('commercial.agencies.intro')}</p>
      {plans.isLoading ? <Loading /> : null}
      <ErrorAlert error={plans.error} />
      {plans.data && !plans.data.active ? <Alert tone="info" title={t('commercial.agencies.pilot')} /> : null}
      {plans.data && plans.data.plans.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('commercial.agencies.tableCaption')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('commercial.agencies.listings')}</th>
                <th scope="col">{t('commercial.agencies.price')}</th>
              </tr>
            </thead>
            <tbody>
              {plans.data.plans.map((plan) => (
                <tr key={plan.code}>
                  <td>{t('commercial.agencies.upTo', { count: plan.maxListings })}</td>
                  <td>{t('commercial.agencies.perMonth', { price: format.price(plan.monthlyPrice, plan.currency) })}</td>
                </tr>
              ))}
              {plans.data.quoteAbove !== null ? (
                <tr>
                  <td>{t('commercial.agencies.moreThan', { count: plans.data.quoteAbove })}</td>
                  <td>{t('commercial.agencies.quote')}</td>
                </tr>
              ) : null}
            </tbody>
          </table>
        </div>
      ) : null}
      <Card title={t('commercial.agencies.includesTitle')}>
        <ul>
          <li>{t('commercial.agencies.includes.catalog')}</li>
          <li>{t('commercial.agencies.includes.report')}</li>
          <li>{t('commercial.agencies.includes.whatsapp')}</li>
          <li>{t('commercial.agencies.includes.verifications')}</li>
          <li>{t('commercial.agencies.includes.assisted')}</li>
        </ul>
      </Card>
      <p className="m-actions">
        {contact.kind === 'sell' ? (
          <Link className="m-btn m-btn--accent" to={contact.href}>
            {t('commercial.agencies.ctaSell')}
          </Link>
        ) : (
          <a
            className="m-btn m-btn--accent"
            href={contact.href}
            target={contact.kind === 'whatsapp' ? '_blank' : undefined}
            rel={contact.kind === 'whatsapp' ? 'noopener noreferrer' : undefined}
          >
            {t(contact.kind === 'email' ? 'commercial.agencies.ctaEmail' : 'commercial.agencies.ctaWhatsapp')}
          </a>
        )}
      </p>
    </>
  );
}
