import { useEffect } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  SHOWCASE_TYPES,
  badgesById,
  useHighEndBadges,
  useHighEndTerms,
  useShowcase,
  useShowcaseCounts,
  type ShowcaseSegment,
  type ShowcaseType,
} from '@motoria/api';
import { ErrorAlert, Loading, Pagination } from '@motoria/ui';
import { usePageMeta } from '../../seo';
import { BuyTabs } from './BuyTabs';
import { ClassicIllustration } from './ClassicIllustration';
import { HighEndCard } from './HighEndCard';
import { PhotoCredit } from '../categorias/CategoryLandingPage';
import { HIGH_END_PHOTO } from '../categorias/categoryLandings';
import './highEnd.css';

const PAGE_SIZE = 12;
const INCLUDES = ['a', 'b', 'c', 'd', 'e'] as const;

/** ?seccion=coleccion abre la pestaña de clásicos; ?tipo=SUV_LUXURY filtra por tipo. */
export function readShowcaseParams(params: URLSearchParams): { segment: ShowcaseSegment; type: ShowcaseType | null; page: number } {
  const segment: ShowcaseSegment = params.get('seccion') === 'coleccion' ? 'COLLECTION' : 'HIGH_END';
  const rawType = params.get('tipo');
  const type = SHOWCASE_TYPES.find((item) => item === rawType) ?? null;
  const page = Math.max(0, Number.parseInt(params.get('pagina') ?? '1', 10) - 1 || 0);
  return { segment, type, page };
}

/**
 * Vitrina «Gama alta y colección» (add-gama-alta-coleccion): portada oscura con detalles dorados, pestañas «Gama alta» y
 * «Colección y clásicos», filtros por tipo con conteo, tarjetas grandes y el bloque de servicios de la sección.
 */
export function HighEndPage() {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const { segment, type, page } = readShowcaseParams(params);
  const showcase = useShowcase(segment, type, page, PAGE_SIZE);
  const counts = useShowcaseCounts(segment);
  const terms = useHighEndTerms();
  const items = showcase.data?.items ?? [];
  const badges = badgesById(useHighEndBadges(items.map((item) => item.id)).data);
  const total = showcase.data?.total ?? 0;
  const years = terms.data?.collectionMinAgeYears ?? 25;
  const listingHero = segment === 'HIGH_END' ? items.find((item) => item.coverPhotoUrl)?.coverPhotoUrl : null;
  // add-portadas-categorias: sin foto de un anuncio, la foto de la portada de gama alta (con su crédito).
  const stockHero = segment === 'HIGH_END' && !listingHero && showcase.data ? HIGH_END_PHOTO : null;
  const hero = listingHero ?? stockHero?.src ?? null;
  usePageMeta({ title: t('highEnd.nav'), description: t('highEnd.hero.bodyHIGH_END') });

  useEffect(() => {
    document.body.classList.add('m-body--he');
    return () => document.body.classList.remove('m-body--he');
  }, []);

  const go = (next: { segment?: ShowcaseSegment; type?: ShowcaseType | null; page?: number }) => {
    const target = new URLSearchParams();
    const nextSegment = next.segment ?? segment;
    if (nextSegment === 'COLLECTION') target.set('seccion', 'coleccion');
    const nextType = next.segment && next.segment !== segment ? null : next.type === undefined ? type : next.type;
    if (nextType) target.set('tipo', nextType);
    if (next.page) target.set('pagina', String(next.page + 1));
    setParams(target);
  };

  return (
    <div className={'m-he m-he--' + segment.toLowerCase()}>
      <section className="m-he-hero" style={hero ? { backgroundImage: `url("${hero}")` } : undefined}>
        {segment === 'COLLECTION' ? <ClassicIllustration className="m-he-hero__art" /> : null}
        <div className="m-he-hero__inner">
          <div className="m-he-hero__copy">
            <BuyTabs tone="dark" />
            <p className="m-he-hero__eyebrow">{t('highEnd.eyebrow.' + segment)}</p>
            <h1>{t('highEnd.hero.title' + segment)}</h1>
            <p className="m-he-hero__body">{t('highEnd.hero.body' + segment, { years })}</p>
            <div className="m-he-tabs" role="tablist" aria-label={t('highEnd.tabs.label')}>
              {(['HIGH_END', 'COLLECTION'] as const).map((item) => (
                <button
                  key={item}
                  type="button"
                  role="tab"
                  aria-selected={segment === item}
                  className={segment === item ? 'on' : undefined}
                  onClick={() => go({ segment: item, page: 0 })}
                >
                  {t('highEnd.tabs.' + item)}
                </button>
              ))}
            </div>
          </div>
          <aside className="m-he-hero__includes">
            <h2>{t('highEnd.hero.includesTitle')}</h2>
            <ul>
              {INCLUDES.map((key) => (
                <li key={key}>{t('highEnd.hero.includes' + segment + '.' + key)}</li>
              ))}
            </ul>
          </aside>
        </div>
        {stockHero ? <PhotoCredit photo={stockHero} /> : null}
      </section>

      <section className="m-he-list" aria-labelledby="m-he-list-title" role="tabpanel">
        <header className="m-he-list__head">
          <h2 id="m-he-list-title">{t('highEnd.list.title' + segment)}</h2>
          {showcase.data ? <p className="m-he-list__count">{t('highEnd.list.count', { count: total })}</p> : null}
        </header>
        <div className="m-he-chips" role="group" aria-label={t('highEnd.list.filtersLabel')}>
          <button type="button" aria-pressed={type === null} className={type === null ? 'on' : undefined} onClick={() => go({ type: null, page: 0 })}>
            {t('highEnd.list.all')}
          </button>
          {SHOWCASE_TYPES.map((item) => {
            const count = counts.data?.[item] ?? 0;
            if (counts.data && count === 0 && type !== item) return null;
            return (
              <button
                key={item}
                type="button"
                aria-pressed={type === item}
                className={type === item ? 'on' : undefined}
                onClick={() => go({ type: item, page: 0 })}
              >
                {t('highEnd.type.' + item)}
                {counts.data ? <span className="m-he-chips__n">{count}</span> : null}
              </button>
            );
          })}
        </div>
        {showcase.isLoading ? <Loading /> : null}
        <ErrorAlert error={showcase.error} />
        {showcase.data && items.length === 0 ? (
          <div className="m-he-empty">
            <p>{segment === 'COLLECTION' && !type ? t('highEnd.list.emptyCOLLECTION') : t('highEnd.list.empty')}</p>
            <Link to="/sell" className="m-he-btn m-he-btn--gold">
              {t('highEnd.list.sellCta')}
            </Link>
          </div>
        ) : null}
        <div className="m-he-grid">
          {items.map((item) => (
            <HighEndCard key={item.id} listing={item} badge={badges.get(item.id)} />
          ))}
        </div>
        {total > PAGE_SIZE ? (
          <div className="m-he-pages">
            <Pagination page={page} size={PAGE_SIZE} total={total} onChange={(next) => go({ page: next })} />
          </div>
        ) : null}
      </section>

      <section className="m-he-services" aria-labelledby="m-he-services-title">
        <h2 id="m-he-services-title" className="m-he-services__title">
          {t('highEnd.services.title')}
        </h2>
        <ul>
          {(segment === 'COLLECTION'
            ? (['appraisal', 'inspection', 'deposit', 'advisor'] as const)
            : (['inspection', 'advisor', 'buyers', 'financing'] as const)
          ).map((key) => (
            <li key={key}>
              <span className="m-he-services__icon" aria-hidden="true">
                {ICONS[key]}
              </span>
              <h3>{t('highEnd.services.' + key + 'Title')}</h3>
              <p>{t('highEnd.services.' + key + 'Body', { days: terms.data?.reservationDays ?? 7 })}</p>
            </li>
          ))}
        </ul>
        <p className="m-he-services__sell">
          <Link to="/sell">{t('highEnd.list.sellCta')} →</Link>
        </p>
      </section>
    </div>
  );
}

const ICONS: Record<string, string> = {
  inspection: '◎',
  advisor: '✦',
  buyers: '◈',
  financing: '₡',
  appraisal: '◇',
  deposit: '◆',
};
