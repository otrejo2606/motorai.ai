import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { BrandMark, Wordmark } from '@motoria/ui';
import { PROVINCE_SLUGS } from '../seo';
import { DATA_DELETION_PATH, PRIVACY_PATH, TERMS_PATH } from '../config';
import './site-footer.css';

/** Pie del portal: marca, enlaces por tema y la nota legal (Ley 8968). */
export function SiteFooter() {
  const { t } = useTranslation();
  const columns = [
    {
      title: t('site.buyTitle'),
      links: [
        { to: '/search', label: t('site.search') },
        { to: '/search?certified=true', label: t('site.certified') },
        { to: '/gama-alta', label: t('highEnd.nav') },
        { to: '/verificar', label: t('site.verify') },
        { to: '/compare', label: t('site.compare') },
        { to: '/guia-de-precios', label: t('bluebook.footer') },
        { to: '/financiamiento', label: t('creditCompare.nav') },
        { to: '/assistant', label: t('site.assistant') },
      ],
    },
    {
      // add-seo-portal: enlaces internos a las paginas por provincia que los buscadores indexan.
      title: t('site.usedCars'),
      links: [
        { to: '/carros', label: t('site.allUsed') },
        { to: '/motos', label: t('site.usedMotorcycles') },
        { to: '/cuadraciclos', label: t('site.usedAtvs') },
        { to: '/casas-rodantes', label: t('site.usedRvs') },
        ...['SAN_JOSE', 'ALAJUELA', 'HEREDIA', 'CARTAGO', 'GUANACASTE', 'PUNTARENAS', 'LIMON'].map((code) => ({
          to: '/carros/provincia/' + PROVINCE_SLUGS[code],
          label: t('site.inProvince', { province: t('province.' + code) }),
        })),
      ],
    },
    {
      title: t('site.sellTitle'),
      links: [
        { to: '/sell', label: t('site.sell') },
        { to: '/my-listings', label: t('site.myListings') },
        { to: '/agencias', label: t('commercial.agencies.footer') },
      ],
    },
    {
      title: t('site.companyTitle'),
      links: [
        { to: '/partners/apply', label: t('site.partner') },
        { to: '/notary', label: t('site.notary') },
      ],
    },
  ];
  return (
    <footer className="m-site-footer">
      <div className="m-site-footer__inner">
        <div className="m-site-footer__brand">
          <Link to="/" className="m-site-footer__logo">
            <BrandMark size={30} />
            <Wordmark name={t('app.portalName')} className="m-on-dark" />
          </Link>
          <p>{t('site.tagline')}</p>
        </div>
        <nav className="m-site-footer__nav" aria-label={t('site.footerNav')}>
          {columns.map((column) => (
            <div key={column.title}>
              <h2 className="m-site-footer__title">{column.title}</h2>
              <ul>
                {column.links.map((link) => (
                  <li key={link.to}>
                    <Link to={link.to}>{link.label}</Link>
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </nav>
      </div>
      <p className="m-site-footer__legal">
        {t('site.legal', { year: new Date().getFullYear() })} <Link to={TERMS_PATH}>{t('legal.links.terms')}</Link>
        {' · '}
        <Link to={PRIVACY_PATH}>{t('legal.links.privacy')}</Link>
        {' · '}
        <Link to={DATA_DELETION_PATH}>{t('dataDeletion.footer')}</Link>
      </p>
      {/* add-logos-marcas: los logos solo identifican los vehiculos; no hay alianza ni respaldo de las marcas. */}
      <p className="m-site-footer__trademarks">{t('site.trademarks')}</p>
    </footer>
  );
}
