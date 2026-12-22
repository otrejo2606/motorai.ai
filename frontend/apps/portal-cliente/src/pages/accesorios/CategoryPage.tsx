import { useEffect, useMemo, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  DELIVERY_FILTERS,
  PRODUCT_CONDITIONS,
  PRODUCT_SORTS,
  TIRE_USAGES,
  carTireSize,
  facetCount,
  parseTireSize,
  partsHref,
  readPartsFilters,
  tireSizeCode,
  tireSizeLabel,
  toggleValue,
  usePartsBrands,
  usePartsCategories,
  usePartsContext,
  usePartsSearch,
  useTireSizes,
  writePartsFilters,
  type PartsFacet,
  type PartsFilters,
  type ProductSort,
} from '@motoria/api';
import { EmptyState, ErrorAlert, Loading, Pagination, useBreadcrumbs } from '@motoria/ui';
import { usePageMeta } from '../../seo';
import { CartLink } from './CartLink';
import {
  BrandRow,
  CategoryIcon,
  HowItWorks,
  LegalNote,
  OfferCard,
  TiveAlertBox,
  useCategoryName,
  usePartsFormat,
} from './partsUi';
import './accesorios.css';

function FacetChecks<T extends string>({
  title,
  values,
  selected,
  facets,
  label,
  onToggle,
}: {
  title: string;
  values: readonly T[];
  selected: readonly T[];
  facets: PartsFacet[] | undefined;
  label: (value: T) => string;
  onToggle: (value: T) => void;
}) {
  const shown = values.filter((value) => selected.includes(value) || facetCount(facets, value) > 0);
  if (shown.length === 0) return null;
  return (
    <fieldset className="m-parts-filter">
      <legend>{title}</legend>
      {shown.map((value) => (
        <label key={value} className="m-parts-filter__check">
          <input type="checkbox" checked={selected.includes(value)} onChange={() => onToggle(value)} />
          <span>{label(value)}</span>
          <span className="m-parts-filter__count">{facetCount(facets, value)}</span>
        </label>
      ))}
    </fieldset>
  );
}

/**
 * Una categoría del marketplace (o la búsqueda en todas). Llantas usan la medida (Mi Garaje, el anuncio o los selectores
 * Ancho/Perfil/Rin); el resto, la compatibilidad con el carro elegido. El aviso TIVE aparece con los defectos de la
 * tarjeta que corresponden a la categoría.
 */
export function CategoryPage() {
  // En el teléfono los filtros empiezan plegados, arriba de los resultados.
  const [filtersOpen, setFiltersOpen] = useState(() => typeof window === 'undefined' || !window.matchMedia || window.matchMedia('(min-width: 901px)').matches);
  const { t, i18n } = useTranslation();
  const auth = useAuth();
  const format = usePartsFormat();
  const params = useParams();
  const code = params.category ?? null;
  const [searchParams, setSearchParams] = useSearchParams();
  const filters = useMemo(() => readPartsFilters(searchParams), [searchParams]);
  const categories = usePartsCategories();
  const brands = usePartsBrands();
  const context = usePartsContext(filters.listing, auth.isAuthenticated);
  const sizes = useTireSizes();
  const categoryName = useCategoryName();
  const category = code ? categories.data?.find((item) => item.code === code) : undefined;
  const parent = category?.parentCode ? categories.data?.find((item) => item.code === category.parentCode) : undefined;
  const tireSizing = Boolean(category?.tireSizing || parent?.tireSizing);
  const cars = context.data?.cars ?? [];
  const car = filters.car ? cars.find((item) => item.id === filters.car) : undefined;
  const listing = context.data?.listing ?? null;
  const [priceMin, setPriceMin] = useState(filters.priceMin ? String(filters.priceMin) : '');
  const [priceMax, setPriceMax] = useState(filters.priceMax ? String(filters.priceMax) : '');

  const update = (patch: Partial<PartsFilters>, keepPage = false) => {
    const next = { ...filters, ...patch, page: keepPage ? (patch.page ?? filters.page) : 0 };
    setSearchParams(writePartsFilters(next), { replace: false });
  };

  // El primer carro de Mi Garaje (o el del anuncio) se elige solo; su medida llena la búsqueda de llantas.
  useEffect(() => {
    if (!context.data || filters.car || filters.listing) return;
    const first = context.data.cars[0];
    if (!first) return;
    const patch: Partial<PartsFilters> = { car: first.id };
    if (tireSizing && !filters.size) patch.size = carTireSize(first);
    setSearchParams(writePartsFilters({ ...filters, ...patch }), { replace: true });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [context.data, tireSizing]);
  useEffect(() => {
    if (!tireSizing || filters.size) return;
    const size = car ? carTireSize(car) : listing?.suggestedSize ?? null;
    if (size) setSearchParams(writePartsFilters({ ...filters, size }), { replace: true });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tireSizing, car?.id, listing?.listingId]);

  const listingCar = !filters.car && listing ? { make: listing.makeCode, model: listing.modelCode, year: listing.modelYear } : null;
  const ready = categories.isSuccess && (code === null || Boolean(category)) && (!tireSizing || Boolean(filters.size));
  const search = usePartsSearch(code, filters, listingCar, ready);
  const title = code ? categoryName(category, code) : t('parts.title');
  usePageMeta(category || !code ? { title: title + ' · Motoria', description: t('parts.metaDescription') } : null);
  // Migas: Inicio › Accesorios y repuestos › [categoría madre] › categoría.
  useBreadcrumbs(
    category
      ? {
          items: [
            { label: t('crumbs.parts'), to: '/accesorios' },
            ...(parent ? [{ label: categoryName(parent), to: '/accesorios/' + parent.code }] : []),
            { label: title },
          ],
        }
      : null,
  );

  if (categories.isLoading) return <Loading />;
  if (categories.error) return <ErrorAlert error={categories.error} />;
  if (code && !category) return <EmptyState>{t('errors.PARTS_CATEGORY_NOT_FOUND')}</EmptyState>;

  const result = search.data;
  const facets = result?.facets;
  const carTitle = car?.title ?? listing?.title ?? null;
  const alerts = (car?.alerts ?? listing?.alerts ?? []).filter((alert) => code === null || alert.category === code);
  const size = parseTireSize(filters.size);
  const sizeOptions = sizes.data;
  const changeSize = (part: 'width' | 'profile' | 'rim', value: number) => {
    const current = size ?? { width: 205, profile: 55, rim: 16 };
    update({ size: tireSizeCode({ ...current, [part]: value }) });
  };
  const brandList = (brands.data ?? []).filter((brand) => filters.brands.includes(brand.slug) || facetCount(facets?.brand, brand.slug) > 0);
  const attributeDefs = (category?.attributes.length ? category.attributes : parent?.attributes ?? []).filter((def) => def.filterable);
  const attrSelected = (key: string) => filters.attrs.filter((value) => value.startsWith(key + ':')).map((value) => value.slice(key.length + 1));
  const toggleAttr = (key: string, value: string) => update({ attrs: toggleValue(filters.attrs, key + ':' + value) });
  const subcategories = (categories.data ?? []).filter((item) => item.parentCode === code);
  const countText = result
    ? size && tireSizing
      ? t('parts.results.countSize', { count: result.total, size: tireSizeLabel(size) })
      : t('parts.results.count', { count: result.total })
    : '';
  const sortOptions = PRODUCT_SORTS.filter((sort) => tireSizing || (sort !== 'SET_PRICE' && sort !== 'DOT_YEAR'));

  return (
    <div className="m-parts">
      <header className="m-parts__head">
        <div>
          <h1>
            {category ? <CategoryIcon icon={category.icon} size={34} /> : null} {title}
          </h1>
          {filters.q ? <p className="m-parts__sub">«{filters.q}»</p> : null}
        </div>
        <CartLink />
      </header>

      {subcategories.length > 0 ? (
        <div className="m-parts-subcats">
          {subcategories.map((item) => (
            <Link key={item.code} to={'/accesorios/' + item.code + (searchParams.toString() ? '?' + searchParams.toString() : '')} className="m-parts-pill">
              {categoryName(item)}
            </Link>
          ))}
        </div>
      ) : null}

      <div className={'m-parts-fit' + (alerts.length ? '' : ' m-parts-fit--single')}>
        <section className="m-parts-box m-parts-car" aria-label={t('parts.car.choose')}>
          <CategoryIcon icon="car" size={48} />
          <div className="m-parts-car__info">
            <p className="m-parts-eyebrow">{car ? t('parts.car.fromGarage') : listing ? t('parts.car.fromListing') : t('parts.car.choose')}</p>
            {cars.length > 1 || (cars.length > 0 && !car) ? (
              <select
                className="m-parts-select"
                value={filters.car ?? ''}
                aria-label={t('parts.car.choose')}
                onChange={(event) => {
                  const next = cars.find((item) => item.id === event.target.value);
                  update({ car: next?.id ?? null, size: tireSizing && next ? carTireSize(next) ?? filters.size : filters.size });
                }}
              >
                <option value="">{t('parts.car.none')}</option>
                {cars.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.title}
                  </option>
                ))}
              </select>
            ) : (
              <h2 className="m-parts-car__title">{carTitle ?? t('parts.car.none')}</h2>
            )}
            {tireSizing ? (
              size ? (
                <p className="m-parts-car__size">
                  <span className="m-parts-size">{tireSizeLabel(size)}</span>{' '}
                  {car && car.tireSize && tireSizeCode(size) === car.tireSize ? (
                    <em>✓ {t('parts.car.sizeOfCar')}</em>
                  ) : (car && carTireSize(car) === tireSizeCode(size)) || listing?.suggestedSize === tireSizeCode(size) ? (
                    <em className="m-parts-car__hint">{t('parts.car.sizeSuggested')}</em>
                  ) : null}
                </p>
              ) : (
                <p className="m-parts__sub">{t('parts.car.noSize')}</p>
              )
            ) : carTitle ? (
              <label className="m-parts-filter__check m-parts-car__compat">
                <input type="checkbox" checked={filters.compatible} onChange={() => update({ compatible: !filters.compatible })} />
                <span>{t('parts.filters.compatible', { car: carTitle })}</span>
                {facets ? <span className="m-parts-filter__count">{facetCount(facets.compat, 'COMPATIBLE')}</span> : null}
              </label>
            ) : !auth.isAuthenticated ? (
              <p className="m-parts__sub">{t('parts.forYourCarSignIn')}</p>
            ) : null}
          </div>
          {tireSizing && sizeOptions ? (
            <div className="m-parts-sizes">
              <span className="m-parts-sizes__other">{t('parts.car.otherSize')}</span>
              {(
                [
                  ['width', sizeOptions.widths],
                  ['profile', sizeOptions.profiles],
                  ['rim', sizeOptions.rims],
                ] as const
              ).map(([part, options]) => (
                <label key={part} className="m-parts-sizes__field">
                  <span>{t('parts.car.' + part)}</span>
                  <select value={size ? size[part] : ''} onChange={(event) => changeSize(part, Number(event.target.value))}>
                    {!size ? <option value="">—</option> : null}
                    {(size && !(options as readonly number[]).includes(size[part]) ? [...options, size[part]] : options).map((value) => (
                      <option key={value} value={value}>
                        {value}
                      </option>
                    ))}
                  </select>
                </label>
              ))}
            </div>
          ) : null}
        </section>
        {alerts.map((alert) => (
          <TiveAlertBox key={alert.category} alert={alert} />
        ))}
      </div>

      <BrandRow brands={brandList} selected={filters.brands} onToggle={(slug) => update({ brands: toggleValue(filters.brands, slug) })} />

      <div className="m-parts-main">
        <aside className="m-parts-box m-parts-filters" aria-label={t('parts.filters.title')}>
          <details
            className="m-parts-filters__fold"
            open={filtersOpen}
            onToggle={(event) => setFiltersOpen((event.currentTarget as HTMLDetailsElement).open)}
          >
          <summary>
            <h2>{t('parts.filters.title')}</h2>
          </summary>
          {code === null && facets?.category.length ? (
            <fieldset className="m-parts-filter">
              <legend>{t('parts.filters.category')}</legend>
              {facets.category.map((facet) => (
                <Link key={facet.value} className="m-parts-filter__link" to={'/accesorios/' + facet.value + (filters.q ? '?q=' + encodeURIComponent(filters.q) : '')}>
                  <span>{categoryName(categories.data?.find((item) => item.code === facet.value), facet.value)}</span>
                  <span className="m-parts-filter__count">{facet.count}</span>
                </Link>
              ))}
            </fieldset>
          ) : null}
          {tireSizing ? (
            <FacetChecks
              title={t('parts.filters.usage')}
              values={TIRE_USAGES}
              selected={filters.usages}
              facets={facets?.usage}
              label={(value) => t('parts.usage.' + value)}
              onToggle={(value) => update({ usages: toggleValue(filters.usages, value) })}
            />
          ) : null}
          <FacetChecks
            title={t('parts.filters.condition')}
            values={PRODUCT_CONDITIONS}
            selected={filters.conditions}
            facets={facets?.condition}
            label={(value) => t('parts.condition.' + value)}
            onToggle={(value) => update({ conditions: toggleValue(filters.conditions, value) })}
          />
          {attributeDefs.map((def) => {
            const values = (facets?.attributes[def.key] ?? []).map((facet) => facet.value);
            const selected = attrSelected(def.key);
            const all = [...new Set([...selected, ...values])];
            return (
              <FacetChecks
                key={def.key}
                title={(i18n.language === 'en' ? def.labelEn : def.labelEs) + (def.unit ? ' (' + def.unit + ')' : '')}
                values={all}
                selected={selected}
                facets={facets?.attributes[def.key]}
                label={(value) => (def.type === 'BOOLEAN' ? t(value === 'true' ? 'parts.filters.yes' : 'parts.filters.no') : value)}
                onToggle={(value) => toggleAttr(def.key, value)}
              />
            );
          })}
          <fieldset className="m-parts-filter">
            <legend>{t('parts.filters.price')}</legend>
            {result?.priceMin != null && result.priceMax != null ? (
              <p className="m-parts-filter__range">
                {format.price(result.priceMin)} – {format.price(result.priceMax)}
              </p>
            ) : null}
            <form
              className="m-parts-filter__prices"
              onSubmit={(event) => {
                event.preventDefault();
                update({ priceMin: Number(priceMin) > 0 ? Math.round(Number(priceMin)) : null, priceMax: Number(priceMax) > 0 ? Math.round(Number(priceMax)) : null });
              }}
            >
              <input inputMode="numeric" aria-label={t('parts.filters.priceMin')} placeholder={t('parts.filters.priceMin')} value={priceMin} onChange={(event) => setPriceMin(event.target.value.replace(/\D/g, ''))} />
              <input inputMode="numeric" aria-label={t('parts.filters.priceMax')} placeholder={t('parts.filters.priceMax')} value={priceMax} onChange={(event) => setPriceMax(event.target.value.replace(/\D/g, ''))} />
              <button type="submit" className="m-btn m-btn--secondary">
                {t('parts.filters.apply')}
              </button>
            </form>
          </fieldset>
          <FacetChecks
            title={t('parts.filters.delivery')}
            values={DELIVERY_FILTERS}
            selected={filters.deliveries}
            facets={facets?.delivery}
            label={(value) => t('parts.delivery.' + value)}
            onToggle={(value) => update({ deliveries: toggleValue(filters.deliveries, value) })}
          />
          <FacetChecks
            title={t('parts.filters.province')}
            values={(facets?.province ?? []).map((facet) => facet.value).concat(filters.provinces.filter((value) => !facets?.province.some((facet) => facet.value === value)))}
            selected={filters.provinces}
            facets={facets?.province}
            label={(value) => t('province.' + value, value)}
            onToggle={(value) => update({ provinces: toggleValue(filters.provinces, value) })}
          />
          <FacetChecks
            title={t('parts.filters.warranty')}
            values={['DECLARED'] as const}
            selected={filters.warranty ? (['DECLARED'] as const) : []}
            facets={facets?.warranty}
            label={() => t('parts.filters.withWarranty')}
            onToggle={() => update({ warranty: !filters.warranty })}
          />
          </details>
        </aside>

        <section className="m-parts-results" aria-live="polite" aria-busy={search.isFetching}>
          <div className="m-parts-results__top">
            <h2>
              {countText}
              {carTitle && !tireSizing ? <span className="m-parts-results__car"> {t('parts.results.forCar', { car: carTitle })}</span> : null}
            </h2>
            <label className="m-parts-sort">
              {t('parts.sort.label')}:{' '}
              <select value={filters.sort} onChange={(event) => update({ sort: event.target.value as ProductSort })}>
                {sortOptions.map((sort) => (
                  <option key={sort} value={sort}>
                    {t('parts.sort.' + sort)}
                  </option>
                ))}
              </select>
            </label>
          </div>
          {tireSizing && !size ? null : search.isLoading ? (
            <Loading />
          ) : search.error ? (
            <ErrorAlert error={search.error} />
          ) : result && result.items.length + (result.sponsored ? 1 : 0) > 0 ? (
            <>
              <div className="m-parts-grid">
                {result.sponsored ? <OfferCard offer={result.sponsored} carId={filters.car} showCompat={Boolean(carTitle) && !tireSizing} /> : null}
                {result.items.map((offer) => (
                  <OfferCard key={offer.id} offer={offer} carId={filters.car} showCompat={Boolean(carTitle) && !tireSizing} />
                ))}
              </div>
              <Pagination page={result.page} size={result.size} total={result.total} onChange={(page) => update({ page }, true)} />
            </>
          ) : (
            <EmptyState>
              {t('parts.noResults')}{' '}
              <Link to={partsHref(code, { size: filters.size, car: filters.car, listing: filters.listing })}>{t('parts.clearFilters')}</Link>
            </EmptyState>
          )}
        </section>

        <aside className="m-parts-side">
          <HowItWorks />
        </aside>
      </div>
      <LegalNote />
    </div>
  );
}
