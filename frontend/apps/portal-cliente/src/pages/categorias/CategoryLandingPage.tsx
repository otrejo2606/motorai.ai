import { useMemo, useState, type CSSProperties } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useListingFacets, useListings, type Fuel, type ListingFacets } from '@motoria/api';
import { BodyTypeIcon, DrivetrainIcon, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { ListingCard } from '../../components/ListingCard';
import { usePageMeta, useJsonLd } from '../../seo';
import { emptySearch, toQuery, type SearchState } from '../search/searchState';
import {
  HIGH_END_PHOTO,
  LANDINGS,
  LANDING_SLUGS,
  landingSearchHref,
  type Landing,
  type LandingPhoto,
  type LandingSlug,
  type LandingSubtype,
} from './categoryLandings';
import './categorias.css';

const LATEST_SIZE = 4;

function FuelIcon({ value }: { value: Fuel }) {
  return (
    <svg width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
      {value === 'ELECTRIC' ? <path d="M13 2 5 13.5h6L10 22l8-11.5h-6z" /> : null}
      {value === 'PLUG_IN_HYBRID' ? (
        <>
          <path d="M9 3v5M15 3v5M6 8h12v3a6 6 0 0 1-12 0zM12 17v4" />
        </>
      ) : null}
      {value === 'HYBRID' ? (
        <>
          <path d="M5 19c0-8 6-14 14-14 0 8-6 14-14 14z" />
          <path d="M5 19 14 10" />
        </>
      ) : null}
    </svg>
  );
}

function SubtypeIcon({ subtype }: { subtype: LandingSubtype }) {
  const icon = subtype.icon;
  if (icon.kind === 'body') return <BodyTypeIcon value={icon.value} size={34} />;
  if (icon.kind === 'drivetrain') return <DrivetrainIcon value={icon.value} size={34} />;
  return <FuelIcon value={icon.value} />;
}

function Arrow() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M5 12h14M13 6l6 6-6 6" />
    </svg>
  );
}

/** Conteo de un subtipo según la faceta de la categoría; undefined mientras no hay datos o sin faceta. */
export function subtypeCount(subtype: LandingSubtype, facets: ListingFacets | undefined): number | undefined {
  if (!facets || !subtype.count) return undefined;
  const { group, values } = subtype.count;
  return facets[group].filter((item) => values.includes(item.value)).reduce((total, item) => total + item.count, 0);
}

/** Crédito visible de la foto (licencias CC BY / CC BY-SA): autor, Commons y licencia, con enlace a la ficha. */
export function PhotoCredit({ photo, className }: { photo: LandingPhoto; className?: string }) {
  const { t } = useTranslation();
  return (
    <a className={'m-cat-credit' + (className ? ' ' + className : '')} href={photo.source} target="_blank" rel="noopener noreferrer">
      {t('landing.credit', { author: photo.author, license: photo.license })}
    </a>
  );
}

function LandingSearch({ landing, facets }: { landing: Landing; facets: ListingFacets | undefined }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const format = useFormat(appConfig.currency);
  const [type, setType] = useState('');
  const [extra, setExtra] = useState('');
  const [maxPrice, setMaxPrice] = useState('');
  const name = t('landing.' + landing.slug + '.name');
  const makes = (facets?.makes ?? []).filter((item) => item.count > 0);

  return (
    <form
      className="m-cat-search"
      role="search"
      aria-label={t('landing.searchLabel', { name })}
      onSubmit={(event) => {
        event.preventDefault();
        const patch: Partial<SearchState> = { ...(landing.subtypes.find((item) => item.key === type)?.patch ?? {}) };
        if (extra) {
          if (landing.extra.kind === 'make') patch.makes = [extra];
          else patch[landing.extra.param] = Number(extra);
        }
        if (maxPrice) patch.maxPrice = Number(maxPrice);
        navigate(landingSearchHref(landing, patch, appConfig.currency));
      }}
    >
      <label className="m-cat-search__field">
        <span className="m-cat-search__label">{t('landing.typeLabel')}</span>
        <select className="m-cat-search__input" value={type} onChange={(event) => setType(event.target.value)}>
          <option value="">{t('landing.anyType')}</option>
          {landing.subtypes.map((item) => (
            <option key={item.key} value={item.key}>
              {t('landing.' + landing.slug + '.types.' + item.key + '.label')}
            </option>
          ))}
        </select>
      </label>
      <label className="m-cat-search__field">
        <span className="m-cat-search__label">{t('landing.' + landing.slug + '.extraLabel')}</span>
        <select className="m-cat-search__input" value={extra} onChange={(event) => setExtra(event.target.value)}>
          <option value="">{t('landing.' + landing.slug + '.extraAny')}</option>
          {landing.extra.kind === 'make'
            ? makes.map((item) => (
                <option key={item.code} value={item.code}>
                  {item.name ?? item.code} ({format.number(item.count)})
                </option>
              ))
            : landing.extra.options.map((value) => (
                <option key={value} value={value}>
                  {t('landing.' + landing.slug + '.extraOption', { value: format.number(value) })}
                </option>
              ))}
        </select>
      </label>
      <label className="m-cat-search__field">
        <span className="m-cat-search__label">{t('landing.priceLabel')}</span>
        <select className="m-cat-search__input" value={maxPrice} onChange={(event) => setMaxPrice(event.target.value)}>
          <option value="">{t('landing.anyPrice')}</option>
          {landing.maxPrices[appConfig.currency].map((value) => (
            <option key={value} value={value}>
              {t('landing.upTo', { value: format.price(value, appConfig.currency) })}
            </option>
          ))}
        </select>
      </label>
      <button type="submit" className="m-btn m-btn--accent m-btn--lg m-cat-search__submit">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" aria-hidden="true">
          <circle cx="11" cy="11" r="7" />
          <path d="M20 20l-4-4" />
        </svg>
        {t('landing.submit')}
      </button>
    </form>
  );
}

/** Fondo de la portada: la foto con licencia libre o, sin foto, el degradado de la marca. */
function photoStyle(photo: LandingPhoto | null): CSSProperties | undefined {
  if (!photo) return undefined;
  // --cat-pos: encuadre a lo ancho; --cat-x: en móvil la foto ocupa la franja de arriba con el mismo eje horizontal.
  return {
    backgroundImage: `url("${photo.src}")`,
    '--cat-pos': photo.position,
    '--cat-x': photo.position.split(' ')[0],
  } as CSSProperties;
}

interface OtherCard {
  key: string;
  to: string;
  eyebrow: string;
  title1: string;
  title2: string;
  body: string;
  chips: string[];
  photo: LandingPhoto | null;
}

/** «Explore otras categorías»: las demás portadas y la vitrina de gama alta, con foto. */
export function OtherCategories({ current }: { current: LandingSlug | 'gama-alta' }) {
  const { t } = useTranslation();
  const cards: OtherCard[] = LANDING_SLUGS.filter((slug) => slug !== current).map((slug) => {
    const landing = LANDINGS[slug];
    return {
      key: slug,
      to: '/' + slug,
      eyebrow: t('landing.' + slug + '.eyebrow'),
      title1: t('landing.' + slug + '.title1'),
      title2: t('landing.' + slug + '.title2'),
      body: t('landing.' + slug + '.card'),
      chips: landing.chips.slice(0, 3).map((chip) => t('landing.' + slug + '.chips.' + chip.key)),
      photo: landing.photo,
    };
  });
  if (current !== 'gama-alta') {
    cards.push({
      key: 'gama-alta',
      to: '/gama-alta',
      eyebrow: t('landing.highEnd.eyebrow'),
      title1: t('landing.highEnd.title1'),
      title2: t('landing.highEnd.title2'),
      body: t('landing.highEnd.card'),
      chips: (['premium', 'collection', 'reserve'] as const).map((key) => t('landing.highEnd.chips.' + key)),
      photo: HIGH_END_PHOTO,
    });
  }
  return (
    <section className="m-cat-section" aria-labelledby="cat-others-title">
      <h2 id="cat-others-title" className="m-cat-section__title">
        {t('landing.othersTitle')}
      </h2>
      <ul className="m-cat-others">
        {cards.map((card) => (
          <li key={card.key} className={'m-cat-other' + (card.photo ? '' : ' m-cat-other--plain')} style={photoStyle(card.photo)}>
            <Link className="m-cat-other__link" to={card.to}>
              <span className="m-cat-other__go" aria-hidden="true">
                {t('landing.see')} <Arrow />
              </span>
              <span className="m-cat-other__eyebrow">{card.eyebrow}</span>
              <span className="m-cat-other__title">
                {card.title1} {card.title2}
              </span>
              <span className="m-cat-other__body">{card.body}</span>
              <span className="m-cat-other__chips" aria-hidden="true">
                {card.chips.map((chip) => (
                  <span key={chip}>{chip}</span>
                ))}
              </span>
              <span className="m-cat-other__path" aria-hidden="true">
                {card.to}
              </span>
            </Link>
            {card.photo ? <PhotoCredit photo={card.photo} className="m-cat-credit--card" /> : null}
          </li>
        ))}
      </ul>
    </section>
  );
}

function StatValue({ value }: { value: number | null }) {
  const format = useFormat(appConfig.currency);
  return <>{value === null ? '—' : format.number(value)}</>;
}

/**
 * Portada de una categoría (add-portadas-categorias): hero de foto con titular, buscador propio, atajos y cifras reales;
 * accesos por subtipo; anuncios recién publicados; venta cruzada y las demás portadas.
 */
export function CategoryLandingPage({ slug }: { slug: LandingSlug }) {
  const { t } = useTranslation();
  const landing = LANDINGS[slug];
  const format = useFormat(appConfig.currency);
  const currency = appConfig.currency;
  const name = t('landing.' + slug + '.name');
  const baseState = useMemo(() => ({ ...emptySearch(currency), ...landing.base }), [currency, landing]);
  const facets = useListingFacets(useMemo(() => toQuery(baseState, 1), [baseState]));
  const latest = useListings(useMemo(() => toQuery({ ...baseState, sort: 'NEWEST' }, LATEST_SIZE), [baseState]));
  const data = facets.data;
  const items = latest.data?.items ?? [];
  const total = data?.total ?? null;

  usePageMeta({
    title: t('landing.' + slug + '.seoTitle'),
    description: t('landing.' + slug + '.seoDescription'),
    canonicalPath: '/' + slug,
  });
  useJsonLd(
    'category-landing',
    typeof window === 'undefined'
      ? null
      : {
          '@context': 'https://schema.org',
          '@type': 'CollectionPage',
          name: t('landing.' + slug + '.seoTitle'),
          description: t('landing.' + slug + '.seoDescription'),
          url: window.location.origin + '/' + slug,
          ...(landing.photo ? { image: window.location.origin + landing.photo.src } : {}),
        },
  );

  const stats = [
    { key: 'listings', value: total, label: t('landing.statListings') },
    {
      key: 'certified',
      value: data ? (data.certificationLevels.find((item) => item.value === 'AI_INSPECTED')?.count ?? 0) : null,
      label: t('landing.statCertified'),
    },
    { key: 'brands', value: data ? data.brands.filter((item) => item.count > 0).length : null, label: t('landing.statBrands') },
  ];

  const crossSell = (
    <section className="m-cat-cross" aria-label={t('landing.crossSellLabel')}>
      {landing.crossSell.map((item) => (
        <Link key={item.key} className="m-cat-cross__card" to={item.to}>
          <strong>{t('landing.crossSell.' + item.key + '.title')}</strong>
          <span>{t('landing.crossSell.' + item.key + '.body')}</span>
          <span className="m-cat-cross__arrow" aria-hidden="true">
            <Arrow />
          </span>
        </Link>
      ))}
    </section>
  );

  return (
    <div className={'m-cat m-cat--' + slug}>
      <section
        className={'m-cat-hero' + (landing.photo ? '' : ' m-cat-hero--plain')}
        style={photoStyle(landing.photo)}
        aria-labelledby="cat-title"
      >
        <div className="m-cat-hero__copy">
          <p className="m-cat-hero__eyebrow">{t('landing.' + slug + '.eyebrow')}</p>
          <h1 id="cat-title" className="m-cat-hero__title">
            {t('landing.' + slug + '.title1')} <em>{t('landing.' + slug + '.title2')}</em>
          </h1>
          <p className="m-cat-hero__lead">{t('landing.' + slug + '.lead')}</p>
          <LandingSearch landing={landing} facets={data} />
          <nav className="m-cat-hero__chips" aria-label={t('landing.quickLabel', { name })}>
            {landing.chips.map((chip) => (
              <Link key={chip.key} to={landingSearchHref(landing, chip.patch, currency)}>
                {t('landing.' + slug + '.chips.' + chip.key)}
              </Link>
            ))}
          </nav>
          {/* Sin anuncios en la categoría no se muestran ceros: la sección de recién publicados invita a publicar. */}
          {total === 0 ? null : (
            <dl className="m-cat-hero__stats" aria-label={t('landing.statsLabel', { name })}>
              {stats.map((stat) => (
                <div key={stat.key}>
                  <dt>{stat.label}</dt>
                  <dd>
                    <StatValue value={stat.value} />
                  </dd>
                </div>
              ))}
            </dl>
          )}
        </div>
        {landing.photo ? <PhotoCredit photo={landing.photo} /> : null}
      </section>

      <ul className="m-cat-types" aria-label={t('landing.typesLabel', { name })}>
        {landing.subtypes.map((subtype) => {
          const count = subtypeCount(subtype, data);
          return (
            <li key={subtype.key}>
              <Link className="m-cat-type" to={landingSearchHref(landing, subtype.patch, currency)}>
                <span className="m-cat-type__icon">
                  <SubtypeIcon subtype={subtype} />
                </span>
                <span className="m-cat-type__text">
                  <strong>{t('landing.' + slug + '.types.' + subtype.key + '.label')}</strong>
                  <span>
                    {t('landing.' + slug + '.types.' + subtype.key + '.hint')}
                    {typeof count === 'number' && count > 0 ? ' · ' + t('landing.typeCount', { value: format.number(count) }) : ''}
                  </span>
                </span>
              </Link>
            </li>
          );
        })}
      </ul>

      <section className="m-cat-section" aria-labelledby="cat-latest-title">
        <div className="m-cat-section__head">
          <h2 id="cat-latest-title" className="m-cat-section__title">
            {t('landing.' + slug + '.latestTitle')}
          </h2>
          {total ? (
            <Link className="m-cat-section__more" to={landingSearchHref(landing, { sort: 'NEWEST' }, currency)}>
              {t('landing.seeAll', { value: format.number(total) })} <span aria-hidden="true">→</span>
            </Link>
          ) : null}
        </div>
        {items.length > 0 ? (
          <div className="m-cat-latest">
            {items.map((listing) => (
              <ListingCard key={listing.id} listing={listing} />
            ))}
          </div>
        ) : latest.data ? (
          <div className="m-cat-empty">
            <p className="m-cat-empty__title">{t('landing.emptyTitle')}</p>
            <p>{t('landing.emptyBody')}</p>
            <div className="m-cat-empty__actions">
              <Link className="m-btn m-btn--accent m-btn--pill" to="/sell">
                {t('landing.emptySell')}
              </Link>
              <Link className="m-btn m-btn--secondary m-btn--pill" to="/search">
                {t('landing.emptyBrowse')}
              </Link>
            </div>
          </div>
        ) : null}
      </section>

      {crossSell}

      <OtherCategories current={slug} />
    </div>
  );
}
