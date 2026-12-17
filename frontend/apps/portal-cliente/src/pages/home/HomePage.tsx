import { usePageMeta } from '../../seo';
import { useMemo, useState, type ReactNode } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useListingFacets, useListings, type BodyType } from '@motoria/api';
import { BodyTypeIcon, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { ListingCard } from '../../components/ListingCard';
import { FeaturedStrip } from '../../components/FeaturedStrip';
import { emptySearch, hasSearchParams, toQuery, type SearchState } from '../search/searchState';
import { searchHref as toSearchHref } from './searchLinks';
import './home.css';

// Inicio del portal: buscador principal sobre el hero, accesos por tipo y marca, anuncios recientes (certificados
// primero si los hay) y la propuesta de valor. Los numeros salen de GET /listings/facets; nada se inventa.

const HOME_BODY_TYPES: readonly BodyType[] = [
  'SUV',
  'SEDAN',
  'PICKUP',
  'HATCHBACK',
  'CROSSOVER',
  'COUPE',
  'VAN',
  'MOTORCYCLE',
  'QUAD',
];

/** add-motos-cuadraciclos: estas tarjetas abren la seccion de motos o de cuadraciclos, no un tipo de carroceria. */
const HOME_SECTIONS: Partial<Record<BodyType, 'MOTORCYCLE' | 'ATV'>> = {
  MOTORCYCLE: 'MOTORCYCLE',
  QUAD: 'ATV',
};
const MAX_PRICES: Record<'CRC' | 'USD', number[]> = {
  CRC: [5_000_000, 8_000_000, 12_000_000, 18_000_000, 25_000_000, 40_000_000],
  USD: [10_000, 15_000, 20_000, 30_000, 45_000, 70_000],
};
const FEATURED_SIZE = 8;

function searchHref(patch: Partial<SearchState>): string {
  return toSearchHref(patch, appConfig.currency);
}

function Icon({ children }: { children: ReactNode }) {
  return (
    <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
      {children}
    </svg>
  );
}

const PILLAR_ICONS: Record<'registry' | 'ai' | 'price' | 'notary', ReactNode> = {
  registry: (
    <Icon>
      <path d="M12 3l8 3.5v5c0 4.7-3.4 8.6-8 9.5-4.6-.9-8-4.8-8-9.5v-5z" />
      <path d="M8.5 12l2.5 2.5 4.5-5" />
    </Icon>
  ),
  ai: (
    <Icon>
      <rect x="3" y="6" width="18" height="13" rx="3" />
      <circle cx="12" cy="12.5" r="3.5" />
      <path d="M8 6l1.5-2h5L16 6M17.5 9.5h.01" />
    </Icon>
  ),
  price: (
    <Icon>
      <path d="M4 18l5-6 4 3 7-9" />
      <path d="M15 6h5v5" />
    </Icon>
  ),
  notary: (
    <Icon>
      <path d="M7 3h7l5 5v13H7z" />
      <path d="M14 3v5h5M10 13h6M10 17h4" />
    </Icon>
  ),
};

function HeroArt() {
  // Ilustracion propia: carretera en perspectiva y silueta de un SUV con luces. Decorativa.
  return (
    <svg className="m-hero__art" viewBox="0 0 640 420" aria-hidden="true" focusable="false">
      <defs>
        <linearGradient id="m-hero-car" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor="#6d86ff" />
          <stop offset="1" stopColor="#2546e8" />
        </linearGradient>
        <linearGradient id="m-hero-road" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#ffffff" stopOpacity="0" />
          <stop offset="1" stopColor="#ffffff" stopOpacity="0.18" />
        </linearGradient>
        <radialGradient id="m-hero-glow" cx="0.5" cy="0.5" r="0.5">
          <stop offset="0" stopColor="#ff7a3d" stopOpacity="0.55" />
          <stop offset="1" stopColor="#ff7a3d" stopOpacity="0" />
        </radialGradient>
      </defs>
      <path d="M250 420 L330 170 L350 170 L560 420 Z" fill="url(#m-hero-road)" />
      <path d="M338 190 L336 230 M334 260 L330 320 M326 350 L320 420" stroke="#fff" strokeOpacity="0.5" strokeWidth="4" strokeLinecap="round" />
      <ellipse cx="330" cy="352" rx="210" ry="18" fill="#000" opacity="0.35" />
      <path
        d="M120 330 c0-26 10-44 30-52 l62-24 c22-30 48-52 92-58 l92-2 c40 0 70 18 98 48 l46 12 c22 6 34 22 34 44 v30 c0 8-6 14-14 14 H134 c-8 0-14-6-14-12z"
        fill="url(#m-hero-car)"
      />
      <path d="M232 252 c18-24 40-40 74-44 l72-2 c28 0 50 14 70 40 z" fill="#0b1433" opacity="0.75" />
      <path d="M340 207 v45" stroke="#6d86ff" strokeWidth="5" />
      <circle cx="200" cy="344" r="36" fill="#0b1020" />
      <circle cx="200" cy="344" r="16" fill="#c9d3ff" />
      <circle cx="470" cy="344" r="36" fill="#0b1020" />
      <circle cx="470" cy="344" r="16" fill="#c9d3ff" />
      <rect x="520" y="282" width="34" height="12" rx="6" fill="#ffd9c4" />
      <circle cx="560" cy="290" r="60" fill="url(#m-hero-glow)" />
      <path d="M128 300 h28" stroke="#ff7a3d" strokeWidth="8" strokeLinecap="round" />
    </svg>
  );
}

function HeroSearch() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const format = useFormat(appConfig.currency);
  const facets = useListingFacets(useMemo(() => toQuery(emptySearch(appConfig.currency), 1), []));
  const [text, setText] = useState('');
  const [brand, setBrand] = useState('');
  const [maxPrice, setMaxPrice] = useState('');
  const brands = facets.data?.brands ?? [];

  return (
    <form
      className="m-hero-search"
      role="search"
      aria-label={t('home.searchLabel')}
      onSubmit={(event) => {
        event.preventDefault();
        navigate(
          searchHref({
            q: text.trim().slice(0, 80),
            brands: brand ? [brand] : [],
            maxPrice: maxPrice ? Number(maxPrice) : null,
          }),
        );
      }}
    >
      <label className="m-hero-search__field m-hero-search__field--text">
        <span className="m-hero-search__label">{t('home.textLabel')}</span>
        <input
          type="search"
          className="m-hero-search__input"
          placeholder={t('home.textPlaceholder')}
          maxLength={80}
          autoComplete="off"
          value={text}
          onChange={(event) => setText(event.target.value)}
        />
      </label>
      <label className="m-hero-search__field">
        <span className="m-hero-search__label">{t('home.brandLabel')}</span>
        <select className="m-hero-search__input" value={brand} onChange={(event) => setBrand(event.target.value)}>
          <option value="">{t('home.anyBrand')}</option>
          {brands.map((item) => (
            <option key={item.value} value={item.value}>
              {item.value} ({format.number(item.count)})
            </option>
          ))}
        </select>
      </label>
      <label className="m-hero-search__field">
        <span className="m-hero-search__label">{t('home.maxPriceLabel')}</span>
        <select className="m-hero-search__input" value={maxPrice} onChange={(event) => setMaxPrice(event.target.value)}>
          <option value="">{t('home.anyPrice')}</option>
          {MAX_PRICES[appConfig.currency].map((value) => (
            <option key={value} value={value}>
              {t('home.upTo', { value: format.price(value, appConfig.currency) })}
            </option>
          ))}
        </select>
      </label>
      <button type="submit" className="m-btn m-btn--accent m-btn--lg m-hero-search__submit">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" aria-hidden="true">
          <circle cx="11" cy="11" r="7" />
          <path d="M20 20l-4-4" />
        </svg>
        {t('home.submit')}
      </button>
    </form>
  );
}

function SectionHeader({
  id,
  title,
  subtitle,
  action,
}: {
  id: string;
  title: string;
  subtitle?: string;
  action?: ReactNode;
}) {
  return (
    <div className="m-home-section__header">
      <div>
        <h2 id={id} className="m-home-section__title">
          {title}
        </h2>
        {subtitle ? <p className="m-home-section__subtitle">{subtitle}</p> : null}
      </div>
      {action}
    </div>
  );
}

export function HomePage() {
  const { t } = useTranslation();
  usePageMeta({ title: t('seo.homeTitle'), description: t('seo.defaultDescription'), canonicalPath: '/' });
  const location = useLocation();
  const format = useFormat(appConfig.currency);
  const baseQuery = useMemo(() => toQuery(emptySearch(appConfig.currency), 1), []);
  const facets = useListingFacets(baseQuery);
  const certifiedQuery = useMemo(
    () => toQuery({ ...emptySearch(appConfig.currency), certified: true, sort: 'NEWEST' }, FEATURED_SIZE),
    [],
  );
  const newestQuery = useMemo(() => toQuery({ ...emptySearch(appConfig.currency), sort: 'NEWEST' }, FEATURED_SIZE), []);
  const certified = useListings(certifiedQuery);
  const newest = useListings(newestQuery);

  // Enlaces antiguos de la busqueda (cuando vivia en «/»): se llevan a /search con los mismos parametros. Solo cuentan
  // los parametros de busqueda; los de campana (utm_*, fbclid, gclid, ref) no saltan la portada.
  if (hasSearchParams(new URLSearchParams(location.search))) {
    return <Navigate to={'/search' + location.search} replace />;
  }

  const total = facets.data?.total ?? null;
  const certifiedCount = facets.data?.certificationLevels?.find((item) => item.value === 'AI_INSPECTED')?.count ?? null;
  const brandCount = facets.data ? facets.data.brands.filter((item) => item.count > 0).length : null;
  const bodyCounts = new Map((facets.data?.bodyTypes ?? []).map((item) => [item.value, item.count]));
  const topBrands = [...(facets.data?.brands ?? [])].filter((item) => item.count > 0).sort((a, b) => b.count - a.count).slice(0, 12);

  const useCertified = (certified.data?.items.length ?? 0) >= 4;
  const featured = (useCertified ? certified.data?.items : newest.data?.items) ?? [];
  const featuredHref = useCertified ? searchHref({ certified: true, sort: 'NEWEST' }) : searchHref({ sort: 'NEWEST' });

  const stats = [
    { key: 'listings', value: total, label: t('home.statListings') },
    { key: 'certified', value: certifiedCount, label: t('home.statCertified') },
    { key: 'brands', value: brandCount, label: t('home.statBrands') },
  ];

  return (
    <div className="m-home">
      <section className="m-hero" aria-labelledby="home-title">
        <div className="m-hero__glow" aria-hidden="true" />
        <div className="m-hero__inner">
          <div className="m-hero__copy">
            <p className="m-hero__eyebrow">
              <span className="m-hero__dot" aria-hidden="true" />
              {t('home.heroEyebrow')}
            </p>
            <h1 id="home-title" className="m-hero__title">
              {t('home.heroTitleStart')} <span className="m-hero__title-accent">{t('home.heroTitleEnd')}</span>
            </h1>
            <p className="m-hero__body">{t('home.heroBody')}</p>
          </div>
          <HeroArt />
        </div>
        <div className="m-hero__search-wrap">
          <HeroSearch />
          <div className="m-hero__quick">
            <span className="m-hero__quick-label">{t('home.popular')}</span>
            <Link to={searchHref({ certified: true })}>{t('home.quickCertified')}</Link>
            <Link to={searchHref({ fuels: ['ELECTRIC'] })}>{t('search.quick.electric')}</Link>
            <Link to={searchHref({ premium: true })}>{t('search.quick.premium')}</Link>
            <Link to={searchHref({ sellerKind: 'DEALER', stock: 'NEW' })}>{t('search.quick.dealerNEW')}</Link>
            <Link to={searchHref({ bodyTypes: ['SUV'] })}>{t('specs.bodyType.SUV')}</Link>
            <Link to={searchHref({ bodyTypes: ['PICKUP'] })}>{t('specs.bodyType.PICKUP')}</Link>
            <Link to={searchHref({ fuels: ['HYBRID', 'ELECTRIC'] })}>
              {t('fuel.HYBRID')} / {t('fuel.ELECTRIC')}
            </Link>
            <Link to={searchHref({ negotiable: true })}>{t('home.quickNegotiable')}</Link>
            <Link to={searchHref({ acceptsTradeIn: true })}>{t('home.quickTradeIn')}</Link>
          </div>
        </div>
        <dl className="m-hero__stats" aria-label={t('home.statsLabel')}>
          {stats.map((stat) => (
            <div key={stat.key} className="m-hero__stat">
              <dt>{stat.label}</dt>
              <dd>{stat.value === null ? '—' : format.number(stat.value)}</dd>
            </div>
          ))}
        </dl>
      </section>

      <FeaturedStrip id="home-promoted-title" wrapperClassName="m-home-section" />

      <section className="m-home-section" aria-labelledby="home-body-title">
        <SectionHeader id="home-body-title" title={t('home.bodyTitle')} subtitle={t('home.bodySubtitle')} />
        <ul className="m-home-types">
          {HOME_BODY_TYPES.map((type) => {
            const section = HOME_SECTIONS[type];
            const count = section ? undefined : bodyCounts.get(type);
            return (
              <li key={type}>
                <Link
                  className="m-home-type"
                  to={section ? searchHref({ category: section }) : searchHref({ bodyTypes: [type] })}
                >
                  <span className="m-home-type__icon">
                    <BodyTypeIcon value={type} size={40} />
                  </span>
                  <span className="m-home-type__label">
                    {section ? t('search.section.' + section) : t('specs.bodyType.' + type)}
                  </span>
                  {typeof count === 'number' ? (
                    <span className="m-home-type__count">{t('home.bodyCount', { value: format.number(count) })}</span>
                  ) : null}
                </Link>
              </li>
            );
          })}
        </ul>
      </section>

      {featured.length > 0 ? (
        <section className="m-home-section" aria-labelledby="home-featured-title">
          <SectionHeader
            id="home-featured-title"
            title={useCertified ? t('home.featuredCertifiedTitle') : t('home.featuredTitle')}
            subtitle={t('home.featuredSubtitle')}
            action={
              <Link className="m-home-more" to={featuredHref}>
                {t('home.seeAll')} <span aria-hidden="true">→</span>
              </Link>
            }
          />
          <div className="m-home-featured">
            {featured.map((listing) => (
              <ListingCard key={listing.id} listing={listing} />
            ))}
          </div>
        </section>
      ) : null}

      {topBrands.length > 0 ? (
        <section className="m-home-section" aria-labelledby="home-brands-title">
          <SectionHeader id="home-brands-title" title={t('home.brandsTitle')} />
          <ul className="m-home-brands">
            {topBrands.map((brand) => (
              <li key={brand.value}>
                <Link className="m-home-brand" to={searchHref({ brands: [brand.value] })}>
                  <span className="m-home-brand__initial" aria-hidden="true">
                    {brand.value.charAt(0).toUpperCase()}
                  </span>
                  <span className="m-home-brand__name">{brand.value}</span>
                  <span className="m-home-brand__count">{format.number(brand.count)}</span>
                </Link>
              </li>
            ))}
          </ul>
        </section>
      ) : null}

      <section className="m-home-why" aria-labelledby="home-why-title">
        <div className="m-home-why__inner">
          <p className="m-home-eyebrow">{t('home.whyEyebrow')}</p>
          <h2 id="home-why-title" className="m-home-why__title">
            {t('home.whyTitle')}
          </h2>
          <ul className="m-home-pillars">
            {(['registry', 'ai', 'price', 'notary'] as const).map((key) => (
              <li key={key} className="m-home-pillar">
                <span className="m-home-pillar__icon">{PILLAR_ICONS[key]}</span>
                <h3 className="m-home-pillar__title">{t('home.pillars.' + key + 'Title')}</h3>
                <p className="m-home-pillar__body">{t('home.pillars.' + key + 'Body')}</p>
              </li>
            ))}
          </ul>
        </div>
      </section>

      <section className="m-home-section m-home-sell" aria-labelledby="home-sell-title">
        <div className="m-home-sell__copy">
          <p className="m-home-eyebrow">{t('home.sellEyebrow')}</p>
          <h2 id="home-sell-title" className="m-home-sell__title">
            {t('home.sellTitle')}
          </h2>
          <p className="m-home-sell__body">{t('home.sellBody')}</p>
          <Link className="m-btn m-btn--accent m-btn--lg m-btn--pill" to="/sell">
            {t('home.sellCta')}
          </Link>
        </div>
        <ol className="m-home-steps">
          {(['plate', 'photos', 'publish'] as const).map((key, index) => (
            <li key={key} className="m-home-step">
              <span className="m-home-step__index" aria-hidden="true">
                {index + 1}
              </span>
              <div>
                <h3 className="m-home-step__title">{t('home.steps.' + key + 'Title')}</h3>
                <p className="m-home-step__body">{t('home.steps.' + key + 'Body')}</p>
              </div>
            </li>
          ))}
        </ol>
      </section>

      <section className="m-home-section m-home-assist" aria-labelledby="home-assist-title">
        <div>
          <h2 id="home-assist-title" className="m-home-assist__title">
            {t('home.assistantTitle')}
          </h2>
          <p className="m-home-assist__body">{t('home.assistantBody')}</p>
        </div>
        <div className="m-home-assist__actions">
          <Link className="m-btn m-btn--primary m-btn--lg m-btn--pill" to="/assistant">
            {t('home.assistantCta')}
          </Link>
          <Link className="m-btn m-btn--secondary m-btn--lg m-btn--pill" to="/compare">
            {t('home.compareCta')}
          </Link>
        </div>
      </section>
    </div>
  );
}
