import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useCatalogMakes, type CatalogFacetCount } from '@motoria/api';
import { useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { brandHref, HOME_BRANDS_SHOWN, homeBrands } from './homeBrands';
import './home-brands.css';

/**
 * «Buscar por marca» (add-logos-marcas): tarjetas blancas con el logo a su color original y el nombre debajo; una
 * marca sin logo (o con el logo retirado en el backoffice) muestra solo su nombre en una tarjeta igual. Los logos solo
 * identifican los vehiculos: nada sugiere alianza ni respaldo de la marca.
 */
export function HomeBrands({
  facetMakes,
  searchHref,
}: {
  facetMakes: readonly CatalogFacetCount[] | undefined;
  searchHref: (code: string) => string;
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const catalog = useCatalogMakes();
  const [showAll, setShowAll] = useState(false);
  const brands = homeBrands(facetMakes, catalog.data);
  if (brands.length === 0) return null;
  const visible = showAll ? brands : brands.slice(0, HOME_BRANDS_SHOWN);

  return (
    <section className="m-home-section" aria-labelledby="home-brands-title">
      <div className="m-home-section__header">
        <div>
          <h2 id="home-brands-title" className="m-home-section__title">
            {t('home.brandsByLogoTitle')}
          </h2>
          <p className="m-home-section__subtitle">{t('home.brandsByLogoSubtitle')}</p>
        </div>
      </div>
      <ul className="m-home-makes" id="home-brands-list">
        {visible.map((brand) => (
          <li key={brand.code}>
            <Link className="m-home-make" to={brandHref(brand, searchHref)}>
              <span className={'m-home-make__mark' + (brand.logoUrl ? '' : ' m-home-make__mark--text')}>
                {brand.logoUrl ? (
                  <img src={brand.logoUrl} alt="" loading="lazy" decoding="async" />
                ) : (
                  brand.name
                )}
              </span>
              {brand.logoUrl ? <span className="m-home-make__name">{brand.name}</span> : null}
              {brand.count > 0 ? (
                <span className="m-home-make__count">{t('home.brandsCount', { value: format.number(brand.count) })}</span>
              ) : null}
            </Link>
          </li>
        ))}
      </ul>
      {brands.length > HOME_BRANDS_SHOWN ? (
        <button
          type="button"
          className="m-btn m-btn--secondary m-home-makes__more"
          aria-expanded={showAll}
          aria-controls="home-brands-list"
          onClick={() => setShowAll(!showAll)}
        >
          {showAll ? t('home.brandsFewerMakes') : t('home.brandsAllMakes')}
        </button>
      ) : (
        <Link className="m-btn m-btn--secondary m-home-makes__more" to="/carros">
          {t('home.brandsAllMakes')}
        </Link>
      )}
    </section>
  );
}
