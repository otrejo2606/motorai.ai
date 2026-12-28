import { usePageMeta } from '../../seo';
import { useId, useMemo, useState, type ReactNode } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useCoverageSettings, useListingFacets, useListings, type BodyType, type Fuel, type ListingSummary } from '@motoria/api';
import { BodyTypeIcon, BrandMark, Combobox, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { ListingCard } from '../../components/ListingCard';
import { FeaturedStrip } from '../../components/FeaturedStrip';
import { HomeBrands } from './HomeBrands';
import { NearbyRow } from './NearbyRow';
import { emptySearch, hasSearchParams, toQuery, type SearchState } from '../search/searchState';
import { searchHref as toSearchHref } from './searchLinks';
import './home.css';
import './hero.css';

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
  'MOTORHOME',
];

/**
 * add-motos-cuadraciclos y add-casas-rodantes: estas tarjetas abren la seccion de motos, de cuadraciclos o de casas
 * rodantes, no un tipo de carroceria.
 */
const HOME_SECTIONS: Partial<Record<BodyType, 'MOTORCYCLE' | 'ATV' | 'RV'>> = {
  MOTORCYCLE: 'MOTORCYCLE',
  QUAD: 'ATV',
  MOTORHOME: 'RV',
};
/** add-portadas-categorias: tarjetas que abren la portada de su categoría en vez de la búsqueda. */
const HOME_LANDINGS: Partial<Record<BodyType, string>> = {
  MOTORCYCLE: '/motos',
  QUAD: '/cuadraciclos',
  MOTORHOME: '/casas-rodantes',
  SUV: '/suv-4x4',
};
/** Tarjetas que agrupan varios valores: vehículos de trabajo (por carrocería) y eléctricos e híbridos (por combustible). */
const WORK_BODY_TYPES: BodyType[] = ['TRUCK', 'MICROBUS', 'VAN', 'PICKUP'];
const ELECTRIFIED_FUELS: Fuel[] = ['ELECTRIC', 'PLUG_IN_HYBRID', 'HYBRID'];

function sumCounts(counts: Map<string, number>, values: readonly string[]): number | undefined {
  if (counts.size === 0) return undefined;
  return values.reduce((total, value) => total + (counts.get(value) ?? 0), 0);
}

function ElectricIcon() {
  return (
    <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
      <path d="M13 2 5 13.5h6L10 22l8-11.5h-6z" />
    </svg>
  );
}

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

function Check({ size = 14 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M5 12.5l4.5 4.5L19 7.5" />
    </svg>
  );
}

function Arrow() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M5 12h14M13 6l6 6-6 6" />
    </svg>
  );
}

function Shield({ size = 16 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M12 3l8 3.5v5c0 4.7-3.4 8.6-8 9.5-4.6-.9-8-4.8-8-9.5v-5z" />
      <path d="M8.5 12l2.5 2.5 4.5-5" />
    </svg>
  );
}

function ReportCheck({ tone, title, body, status }: { tone: 'ok' | 'obs'; title: string; body: string; status: string }) {
  return (
    <li className={'m-report__check m-report__check--' + tone}>
      <span className="m-report__mark">
        {tone === 'ok' ? (
          <Check size={12} />
        ) : (
          <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="3" strokeLinecap="round">
            <path d="M12 6v8M12 18h.01" />
          </svg>
        )}
      </span>
      <span className="m-report__text">
        <span className="m-report__title">{title}</span>
        <span className="m-report__body">{body}</span>
        <span className="m-report__status">{status}</span>
      </span>
    </li>
  );
}

/**
 * Tres pantallas de ejemplo (modelo comercial, seccion 7): catalogo con anuncios reales del portal, informe con el sello
 * y atencion por WhatsApp. Son ilustrativas y se rotulan asi; para lectores de pantalla basta la descripcion del grupo.
 */
function HeroPhones({ listings }: { listings: ListingSummary[] }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const shown = listings.filter((item) => item.coverPhotoUrl).slice(0, 2);
  return (
    <figure className="m-hero__stage" role="img" aria-label={t('home.phones.label')}>
      <div className="m-phone m-phone--side m-phone--left" aria-hidden="true">
        <div className="m-phone__screen m-screen-catalog">
          <p className="m-screen-catalog__title">{t('home.phones.catalogTitle')}</p>
          <div className="m-screen-catalog__filters">
            <span>{t('home.phones.catalogFilter')}</span>
            <span>{t('home.phones.catalogPrice')}</span>
          </div>
          {shown.map((item, index) => (
            <div key={item.id} className="m-screen-catalog__card">
              <img src={item.coverPhotoUrl ?? ''} alt="" loading="lazy" decoding="async" />
              <div className="m-screen-catalog__row">
                <span className="m-screen-catalog__name">
                  {[item.brand, item.model].filter(Boolean).join(' ')}
                </span>
                <span className="m-screen-catalog__price">{format.price(item.price, item.currency)}</span>
              </div>
              <span className={'m-screen-catalog__chip' + (index === 0 ? '' : ' m-screen-catalog__chip--review')}>
                {index === 0 ? <Shield size={11} /> : null}
                {index === 0 ? t('home.report.seal') : t('home.phones.inReview')}
              </span>
            </div>
          ))}
        </div>
      </div>
      <div className="m-phone" aria-hidden="true">
        <div className="m-phone__screen">
          <div className="m-report">
            <span className="m-report__label">{t('home.report.label')}</span>
            <span className="m-report__vehicle">{t('home.report.vehicle')}</span>
            <p className="m-report__seal">
              <Shield size={18} />
              {t('home.report.seal')}
            </p>
            <ul className="m-report__checks">
              <ReportCheck tone="ok" title={t('home.report.registryTitle')} body={t('home.report.registryBody')} status={t('home.report.statusOk')} />
              <ReportCheck tone="obs" title={t('home.report.bodyTitle')} body={t('home.report.bodyBody')} status={t('home.report.statusObs')} />
              <ReportCheck tone="ok" title={t('home.report.mechTitle')} body={t('home.report.mechBody')} status={t('home.report.statusOk')} />
            </ul>
            <span className="m-screen-btn m-screen-btn--dark">{t('home.phones.quoteInsurance')}</span>
            <span className="m-screen-btn m-screen-btn--outline">{t('home.phones.seeWarranty')}</span>
          </div>
        </div>
      </div>
      <div className="m-phone m-phone--side m-phone--right" aria-hidden="true">
        <div className="m-phone__screen">
          <div className="m-screen-chat__head">
            <BrandMark size={22} />
            <span className="m-screen-chat__name">
              {t('home.phones.chatName')}
              <small>{t('home.phones.chatStatus')}</small>
            </span>
          </div>
          <div className="m-screen-chat__body">
            <p className="m-bubble m-bubble--me">{t('home.phones.chatMe')}</p>
            <p className="m-bubble">{t('home.phones.chatBot')}</p>
            <p className="m-bubble m-bubble--me">{t('home.phones.chatMe2')}</p>
            <p className="m-bubble">{t('home.phones.chatBot2')}</p>
          </div>
          <p className="m-screen-chat__input">{t('home.phones.chatInput')}</p>
        </div>
      </div>
      <figcaption className="m-hero__stage-tag" aria-hidden="true">
        {t('home.phones.tag')}
      </figcaption>
    </figure>
  );
}

const COVER_ICONS = {
  insurance: (
    <Icon>
      <path d="M12 3l8 3.5v5c0 4.7-3.4 8.6-8 9.5-4.6-.9-8-4.8-8-9.5v-5z" />
      <path d="M9 12h6M12 9v6" />
    </Icon>
  ),
  warranty: (
    <Icon>
      <circle cx="12" cy="9" r="5.5" />
      <path d="M8.5 13.5L7 21l5-2.5 5 2.5-1.5-7.5M10 9l1.5 1.5L14.5 7.5" />
    </Icon>
  ),
  claim: (
    <Icon>
      <path d="M14.5 6.5a4 4 0 0 0-5.3 5.3L4 17l3 3 5.2-5.2a4 4 0 0 0 5.3-5.3l-2.5 2.5-2.5-.5-.5-2.5z" />
    </Icon>
  ),
} as const;

function HeroSearch() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const format = useFormat(appConfig.currency);
  const facets = useListingFacets(useMemo(() => toQuery(emptySearch(appConfig.currency), 1), []));
  const [text, setText] = useState('');
  const [brand, setBrand] = useState('');
  const brandId = useId();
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
      {/* Marca: lista de catálogo, con autocompletar. No va dentro de un <label>: el clic en una opción reabriría la lista. */}
      <div className="m-hero-search__field">
        <label className="m-hero-search__label" htmlFor={brandId}>
          {t('home.brandLabel')}
        </label>
        <Combobox
          id={brandId}
          className="m-hero-search__combobox"
          inputClassName="m-hero-search__input"
          placeholder={t('home.anyBrand')}
          options={brands.map((item) => ({ value: item.value, label: item.value, count: format.number(item.count) }))}
          value={brand}
          onChange={(event) => setBrand(event.target.value)}
        />
      </div>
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
  usePageMeta({ title: t('seo.homeTitle'), description: t('seo.homeDescription'), canonicalPath: '/' });
  // Texto honesto de la seccion de respaldo: «Con aliados en negociación» hasta que el flag de configuracion diga lo contrario.
  const partnersLive = useCoverageSettings().data?.partnersLive ?? false;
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
  const fuelCounts = new Map((facets.data?.fuels ?? []).map((item) => [item.value, item.count]));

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
        <div className="m-hero__inner">
          <div className="m-hero__copy">
            <p className="m-hero__eyebrow">
              <span className="m-hero__dot" aria-hidden="true">
                <Check size={12} />
              </span>
              {t('home.heroEyebrow')}
            </p>
            <h1 id="home-title" className="m-hero__title">
              {t('home.heroTitleStart')} <mark className="m-hero__mark">{t('home.heroTitleEnd')}</mark>
            </h1>
            <p className="m-hero__body">{partnersLive ? t('home.heroBodyLive') : t('home.heroBody')}</p>
            {/* El buscador va dentro del hero, antes de los accesos: visible sin desplazarse en escritorio y cerca
                del inicio en el celular. */}
            <HeroSearch />
            {/* Plan maestro, seccion 9: el mismo acceso para quien busca opciones y para quien ya encontro un carro;
                Mi Garaje es el tercer punto de entrada, para quien ya tiene carro. */}
            <ul className="m-hero__ctas m-hero__entries">
              <li>
                <span className="m-hero__entry-hint">{t('home.heroCtaBrowseHint')}</span>
                <Link className="m-btn m-btn--accent m-btn--pill m-hero__entry" to="/search">
                  {t('home.heroCtaBrowse')}
                  <Arrow />
                </Link>
              </li>
              <li>
                <span className="m-hero__entry-hint">{t('home.heroCtaVerifyHint')}</span>
                <Link className="m-btn m-btn--pill m-hero__cta-solid m-hero__entry" to="/verificar">
                  {t('home.heroCtaVerify')}
                  <Arrow />
                </Link>
              </li>
              <li>
                <span className="m-hero__entry-hint">{t('home.heroCtaGarageHint')}</span>
                <Link className="m-btn m-btn--pill m-hero__cta-outline m-hero__entry" to="/mi-garaje">
                  {t('home.heroCtaGarage')}
                  <Arrow />
                </Link>
              </li>
            </ul>
          </div>
          <HeroPhones listings={featured} />
        </div>
      </section>

      <div className="m-hero__search-wrap">
        <div className="m-hero__quick">
          <span className="m-hero__quick-label">{t('home.popular')}</span>
          <Link to={searchHref({ certified: true })}>{t('home.quickCertified')}</Link>
          <Link to={searchHref({ fuels: ['ELECTRIC'] })}>{t('search.quick.electric')}</Link>
          {/* add-gama-alta-coleccion: el atajo «Premium» lleva a la vitrina de gama alta y colección. */}
          <Link to="/gama-alta">{t('highEnd.nav')}</Link>
          <Link to={searchHref({ sellerKind: 'DEALER', stock: 'NEW' })}>{t('search.quick.dealerNEW')}</Link>
          <Link to={searchHref({ bodyTypes: ['SUV'] })}>{t('specs.bodyType.SUV')}</Link>
          <Link to={searchHref({ bodyTypes: ['PICKUP'] })}>{t('specs.bodyType.PICKUP')}</Link>
          <Link to={searchHref({ negotiable: true })}>{t('home.quickNegotiable')}</Link>
          <Link to={searchHref({ acceptsTradeIn: true })}>{t('home.quickTradeIn')}</Link>
        </div>
        <dl className="m-hero__stats" aria-label={t('home.statsLabel')}>
          {stats.map((stat) => (
            <div key={stat.key} className="m-hero__stat">
              <dt>{stat.label}</dt>
              <dd>{stat.value === null ? '—' : format.number(stat.value)}</dd>
            </div>
          ))}
        </dl>
        <ul className="m-hero__proof m-hero__proof--light">
          {(['verified', 'insured', 'warranty'] as const).map((key) => (
            <li key={key}>
              <span className="m-hero__proof-mark" aria-hidden="true">
                <Check size={14} />
              </span>
              <span>
                <strong>{t('home.proof.' + key)}</strong>
                <span>{t('home.proof.' + key + 'Body')}</span>
              </span>
            </li>
          ))}
        </ul>
        <p className="m-hero__note m-hero__note--light">{t('home.proof.note')}</p>
      </div>

      <FeaturedStrip id="home-promoted-title" wrapperClassName="m-home-section" />

      <section className="m-home-section" aria-labelledby="home-body-title">
        <SectionHeader id="home-body-title" title={t('home.bodyTitle')} subtitle={t('home.bodySubtitle')} />
        <ul className="m-home-types">
          {HOME_BODY_TYPES.map((type) => {
            const section = HOME_SECTIONS[type];
            const count = section ? undefined : bodyCounts.get(type);
            // Con los conteos ya cargados, una categoría sin anuncios no se ofrece en el inicio.
            if (!section && facets.data && (count ?? 0) === 0) return null;
            return (
              <li key={type}>
                <Link
                  className="m-home-type"
                  to={HOME_LANDINGS[type] ?? searchHref({ bodyTypes: [type] })}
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
          {[
            {
              key: 'electrified',
              href: '/electricos',
              icon: <ElectricIcon />,
              count: sumCounts(fuelCounts, ELECTRIFIED_FUELS),
            },
            {
              key: 'work',
              href: '/comerciales',
              icon: <BodyTypeIcon value="TRUCK" size={40} />,
              count: sumCounts(bodyCounts, WORK_BODY_TYPES),
            },
          ]
            .filter((tile) => !facets.data || (tile.count ?? 0) > 0)
            .map((tile) => (
            <li key={tile.key}>
              <Link className="m-home-type" to={tile.href}>
                <span className="m-home-type__icon">{tile.icon}</span>
                <span className="m-home-type__label">{t('home.groupTile.' + tile.key)}</span>
                {typeof tile.count === 'number' && tile.count > 0 ? (
                  <span className="m-home-type__count">{t('home.bodyCount', { value: format.number(tile.count) })}</span>
                ) : null}
              </Link>
            </li>
          ))}
        </ul>
      </section>

      {/* add-ubicacion-cercania: solo con ubicacion del comprador y anuncios cercanos. */}
      <NearbyRow />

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

      {/* «Después de la compra» (seguro y garantía, hoy con aliados en negociación): después de categorías y destacados. */}
      <section className="m-home-cover" aria-labelledby="home-cover-title">
        <div className="m-home-cover__inner">
          <p className="m-home-eyebrow">{t('home.cover.eyebrow')}</p>
          <h2 id="home-cover-title" className="m-home-cover__title">
            {t('home.cover.title')}
          </h2>
          <p className="m-home-cover__body">{t('home.cover.body')}</p>
          <ul className="m-home-cover__cards">
            {(['insurance', 'warranty', 'claim'] as const).map((key) => (
              <li key={key} className="m-home-cover__card">
                <span className="m-home-cover__icon">{COVER_ICONS[key]}</span>
                <h3 className="m-home-cover__card-title">{t('home.cover.' + key + 'Title')}</h3>
                <p className="m-home-cover__card-body">{t('home.cover.' + key + 'Body')}</p>
                <span className="m-home-cover__status">
                  {partnersLive ? t('coverage.home.statusLive') : t('home.cover.status')}
                </span>
              </li>
            ))}
          </ul>
          <p className="m-home-cover__legal">{t('home.cover.legal')}</p>
        </div>
      </section>

      <section className="m-home-band" aria-labelledby="home-band-title">
        <div className="m-home-band__inner">
          <div>
            <h2 id="home-band-title" className="m-home-band__title">
              {t('home.band.title')} <span className="m-home-band__title-end">{t('home.band.titleEnd')}</span>
            </h2>
            <p className="m-home-band__body">{t('home.band.body')}</p>
          </div>
          <div className="m-home-band__action">
            <Link className="m-home-band__cta" to="/verificar">
              {t('home.band.cta')}
              <Arrow />
            </Link>
            <p className="m-home-band__price">{t('home.band.price')}</p>
          </div>
        </div>
      </section>

      {/* add-mi-garaje: «Verificar otro carro» y «Mi Garaje» como puntos de entrada del piloto (Plan maestro). */}
      <section className="m-home-section" aria-labelledby="home-garage-title">
        <div className="m-home-garage">
          <p className="m-home-garage__eyebrow">{t('garage.home.eyebrow')}</p>
          <h2 id="home-garage-title" className="m-home-garage__title">
            {t('garage.home.title')}
          </h2>
          <p className="m-home-garage__body">{t('garage.home.body')}</p>
          <Link className="m-btn m-btn--accent m-btn--pill m-home-garage__cta" to="/mi-garaje">
            {t('garage.home.cta')}
            <Arrow />
          </Link>
        </div>
      </section>

      <HomeBrands facetMakes={facets.data?.makes} searchHref={(code) => searchHref({ makes: [code] })} />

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
