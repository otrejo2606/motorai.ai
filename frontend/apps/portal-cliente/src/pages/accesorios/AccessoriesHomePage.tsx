import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import { carTireSize, partsHref, tireSizeLabel, usePartsContext, usePartsHome } from '@motoria/api';
import { ErrorAlert, Loading } from '@motoria/ui';
import { usePageMeta } from '../../seo';
import { BrandRow, CategoryIcon, HowItWorks, LegalNote, OfferCard, TiveAlertBox, useCategoryName } from './partsUi';
import { CartLink } from './CartLink';
import './accesorios.css';

/** Inicio de «Accesorios y repuestos»: búsqueda, categorías, «Para su carro», destacados y marcas. */
export function AccessoriesHomePage() {
  const { t } = useTranslation();
  const auth = useAuth();
  const navigate = useNavigate();
  const home = usePartsHome();
  const context = usePartsContext(null, auth.isAuthenticated);
  const categoryName = useCategoryName();
  const [text, setText] = useState('');
  usePageMeta({ title: t('parts.title') + ' · Motoria', description: t('parts.metaDescription') });

  const search = (event: FormEvent) => {
    event.preventDefault();
    const q = text.trim();
    navigate('/accesorios/buscar' + (q ? '?q=' + encodeURIComponent(q) : ''));
  };

  // Reserva de altura mientras carga la tienda: el pie y las secciones no saltan (CLS).
  if (home.isLoading) {
    return (
      <div className="m-route-fallback">
        <Loading />
      </div>
    );
  }
  if (home.error || !home.data) return <ErrorAlert error={home.error} />;
  const categories = home.data.categories.filter((category) => category.parentCode === null);
  const cars = context.data?.cars ?? [];

  return (
    <div className="m-parts">
      <header className="m-parts__head">
        <div>
          <h1>{t('parts.title')}</h1>
          <p className="m-parts__sub">{t('parts.subtitle')}</p>
        </div>
        <CartLink />
      </header>

      <form className="m-parts-search" role="search" onSubmit={search}>
        <input
          type="search"
          value={text}
          maxLength={100}
          aria-label={t('parts.searchPlaceholder')}
          placeholder={t('parts.searchPlaceholder')}
          onChange={(event) => setText(event.target.value)}
        />
        <button type="submit" className="m-btn m-btn--primary m-btn--pill">
          {t('parts.search')}
        </button>
      </form>

      <section aria-labelledby="parts-categories">
        <h2 id="parts-categories" className="m-parts__h2">
          {t('parts.categories')}
        </h2>
        <ul className="m-parts-cats">
          {categories.map((category) => (
            <li key={category.id}>
              <Link to={'/accesorios/' + category.code} className="m-parts-cat">
                <CategoryIcon icon={category.icon} size={34} />
                <span className="m-parts-cat__name">{categoryName(category)}</span>
                <span className="m-parts-cat__count">{t('parts.offersCount', { count: category.activeOffers })}</span>
              </Link>
            </li>
          ))}
        </ul>
      </section>

      <section className="m-parts-forcar" aria-labelledby="parts-forcar">
        <h2 id="parts-forcar" className="m-parts__h2">
          {t('parts.forYourCar')}
        </h2>
        {/* add-accesorios-compatibles: todo lo que calza, por sección, con el kit de Motoria. */}
        <p>
          <Link className="m-btn m-btn--primary m-btn--pill" to="/accesorios/para-su-carro">
            {t('parts.fit.title')} →
          </Link>
        </p>
        {!auth.isAuthenticated ? (
          <p className="m-parts__sub">{t('parts.forYourCarSignIn')}</p>
        ) : cars.length === 0 ? (
          <p className="m-parts__sub">
            <Link to="/mi-garaje">{t('parts.addCarToGarage')}</Link>
          </p>
        ) : (
          <>
            <p className="m-parts__sub">{t('parts.forYourCarHint')}</p>
            <div className="m-parts-forcar__cars">
              {cars.map((car) => (
                <div key={car.id} className="m-parts-box m-parts-forcar__car">
                  <div className="m-parts-forcar__title">
                    <CategoryIcon icon="car" size={30} />
                    <div>
                      <p className="m-parts-eyebrow">{t('parts.car.fromGarage')}</p>
                      <h3>{car.title}</h3>
                      {carTireSize(car) ? <span className="m-parts-size">{tireSizeLabel(carTireSize(car))}</span> : null}
                    </div>
                  </div>
                  <p className="m-parts-forcar__links">
                    <Link to={'/accesorios/para-su-carro?carro=' + encodeURIComponent(car.id)}>{t('parts.fit.garageLink')}</Link>
                    <Link to={partsHref('llantas', { size: carTireSize(car), car: car.id })}>{categoryName(categories.find((c) => c.code === 'llantas'), 'Llantas')}</Link>
                    {categories
                      .filter((category) => category.code !== 'llantas' && ['baterias', 'frenos', 'luces', 'aceites-filtros'].includes(category.code))
                      .map((category) => (
                        <Link key={category.code} to={partsHref(category.code, { car: car.id, compatible: true })}>
                          {categoryName(category)}
                        </Link>
                      ))}
                  </p>
                  {car.alerts.map((alert) => (
                    <TiveAlertBox
                      key={alert.category}
                      alert={alert}
                      href={partsHref(alert.category, { car: car.id, size: alert.category === 'llantas' ? carTireSize(car) : null, compatible: alert.category !== 'llantas' })}
                    />
                  ))}
                </div>
              ))}
            </div>
          </>
        )}
      </section>

      {home.data.featured.length > 0 ? (
        <section aria-labelledby="parts-featured">
          <h2 id="parts-featured" className="m-parts__h2">
            {t('parts.featured')}
          </h2>
          <div className="m-parts-grid m-parts-grid--4">
            {home.data.featured.map((offer) => (
              <OfferCard key={offer.id} offer={offer} carId={null} showCompat={false} />
            ))}
          </div>
        </section>
      ) : null}

      <BrandRow brands={home.data.brands} hrefOf={(brand) => '/accesorios/buscar?marca=' + encodeURIComponent(brand.slug)} />

      <div className="m-parts-foot">
        <HowItWorks />
        <div className="m-parts-box m-parts-sell">
          <h2>{t('parts.apply.title')}</h2>
          <p>{t('parts.apply.subtitle')}</p>
          <Link className="m-btn m-btn--secondary m-btn--pill" to="/tienda/solicitud">
            {t('parts.navApply')}
          </Link>
        </div>
      </div>
      <LegalNote />
    </div>
  );
}
