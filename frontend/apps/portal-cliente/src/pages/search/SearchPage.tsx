import { usePageMeta } from '../../seo';
import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type KeyboardEvent as ReactKeyboardEvent,
  type ReactNode,
} from 'react';
import { useLocation, useNavigationType, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  LISTING_SORTS,
  makeOfCode,
  modelOfVersionCode,
  useListingFacets,
  useListings,
  type CatalogFacetCount,
  type ListingFacets,
  type ListingSort,
  VEHICLE_FAMILIES,
} from '@motoria/api';
import {
  Button,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  useFormat,
  useMediaQuery,
} from '@motoria/ui';
import { appConfig } from '../../config';
import { CompareTray } from '../pricing/CompareToggle';
import { ListingCard } from '../../components/ListingCard';
import { FeaturedStrip } from '../../components/FeaturedStrip';
import { SaveSearchButton } from '../market/SaveSearchButton';
import { QuickChips, SearchFilters, flagPatch, type SearchPatch } from './SearchFilters';
import {
  FLAG_KEYS,
  activeFilterCount,
  brandOfModel,
  clearFilters,
  parseSearch,
  serializeSearch,
  toQuery,
  toggle,
  type SearchState,
} from './searchState';
import { useSearchReturnMemory, wantsScrollRestore } from './searchReturn';
import './search.css';

// Busqueda publica (add-busqueda-dinamica, design D9 a D13). Escritorio: panel lateral fijo y resultados en vivo (los
// cambios se envian 300 ms despues del ultimo, sin boton «Aplicar»; mientras llega la respuesta se conservan los
// resultados anteriores). Movil: hoja inferior con «Filtros (n)», boton fijo «Ver N vehiculos» y «Limpiar». Todo el
// estado vive en la URL.

const DEBOUNCE_MS = 300;
const DESKTOP_QUERY = '(min-width: 960px)';
const FOCUSABLE = 'button:not([disabled]), input:not([disabled]), select:not([disabled]), a[href], summary, [tabindex]:not([tabindex="-1"])';

interface ActiveChip {
  key: string;
  label: string;
  remove: SearchPatch;
}

/** Filtros aplicados como chips con ×; cada uno sabe como quitarse. */
function useActiveChips(state: SearchState, facets: ListingFacets | undefined): ActiveChip[] {
  const { t } = useTranslation();
  const format = useFormat(state.currency);
  const range = (low: number | null, high: number | null, show: (value: number) => string) => {
    if (low !== null && high !== null) return show(low) + ' – ' + show(high);
    if (low !== null) return t('search.rangeFrom', { value: show(low) });
    return t('search.rangeTo', { value: show(high ?? 0) });
  };
  const chips: ActiveChip[] = [];
  if (state.q.trim() !== '') chips.push({ key: 'q', label: t('search.chips.text', { text: state.q.trim() }), remove: { q: '' } });
  for (const brand of state.brands) {
    chips.push({
      key: 'brand-' + brand,
      label: brand,
      remove: {
        brands: state.brands.filter((item) => item !== brand),
        models: state.models.filter((model) => brandOfModel(model).toLowerCase() !== brand.toLowerCase()),
      },
    });
  }
  for (const model of state.models) {
    chips.push({ key: 'model-' + model, label: model.replace(':', ' '), remove: { models: toggle(state.models, model) } });
  }
  // Catalogo (add-catalogo-vehiculos): el nombre llega en las facetas; mientras tanto se muestra el codigo.
  const nameOf = (list: CatalogFacetCount[] | undefined, code: string) =>
    list?.find((item) => item.code === code)?.name ?? code;
  for (const make of state.makes) {
    chips.push({
      key: 'make-' + make,
      label: nameOf(facets?.makes, make),
      remove: {
        makes: state.makes.filter((item) => item !== make),
        versions: state.versions.filter((version) => makeOfCode(version) !== make),
      },
    });
  }
  for (const model of state.catalogModels) {
    chips.push({
      key: 'model-code-' + model,
      label: nameOf(facets?.makes, makeOfCode(model)) + ' ' + nameOf(facets?.catalogModels, model).replace(makeOfCode(model) + '.', ''),
      remove: {
        catalogModels: state.catalogModels.filter((item) => item !== model),
        versions: state.versions.filter((version) => modelOfVersionCode(version) !== model),
      },
    });
  }
  for (const version of state.versions) {
    chips.push({
      key: 'version-' + version,
      label: nameOf(facets?.versions, version),
      remove: { versions: state.versions.filter((item) => item !== version) },
    });
  }
  const catalog = <T extends string>(values: T[], prefix: string, remove: (rest: T[]) => SearchPatch) => {
    for (const value of values) {
      chips.push({
        key: prefix + value,
        label: t(prefix + value),
        remove: remove(values.filter((item) => item !== value)),
      });
    }
  };
  catalog(state.bodyTypes, 'specs.bodyType.', (rest) => ({ bodyTypes: rest }));
  catalog(state.drivetrains, 'specs.drivetrain.', (rest) => ({ drivetrains: rest }));
  catalog(state.fuels, 'fuel.', (rest) => ({ fuels: rest }));
  catalog(state.transmissions, 'transmission.', (rest) => ({ transmissions: rest }));
  catalog(state.provinces, 'province.', (rest) => ({ provinces: rest }));
  catalog(state.exteriorColors, 'specs.exteriorColor.', (rest) => ({ exteriorColors: rest }));
  catalog(state.conditions, 'condition.', (rest) => ({ conditions: rest }));
  catalog(state.usages, 'specs.usage.', (rest) => ({ usages: rest }));
  catalog(state.cargoBodyTypes, 'specs.cargoBodyType.', (rest) => ({ cargoBodyTypes: rest }));
  catalog(state.features, 'features.', (rest) => ({ features: rest }));
  for (const digit of state.plateDigits) {
    chips.push({
      key: 'plate-' + digit,
      label: t('listing.plateEndsIn', { digit }),
      remove: { plateDigits: state.plateDigits.filter((item) => item !== digit) },
    });
  }
  if (state.minPrice !== null || state.maxPrice !== null) {
    chips.push({
      key: 'price',
      label: t('search.chips.price', { range: range(state.minPrice, state.maxPrice, (value) => format.price(value, state.currency)) }),
      remove: { minPrice: null, maxPrice: null },
    });
  }
  if (state.yearFrom !== null || state.yearTo !== null) {
    chips.push({
      key: 'year',
      label: t('search.chips.year', { range: range(state.yearFrom, state.yearTo, String) }),
      remove: { yearFrom: null, yearTo: null },
    });
  }
  if (state.minMileage !== null || state.maxMileage !== null) {
    chips.push({
      key: 'mileage',
      label: t('search.chips.mileage', {
        range: range(state.minMileage, state.maxMileage, (value) => t('listing.mileageValue', { value: format.number(value) })),
      }),
      remove: { minMileage: null, maxMileage: null },
    });
  }
  if (state.minDisplacement !== null || state.maxDisplacement !== null) {
    chips.push({
      key: 'displacement',
      label: t('search.chips.displacement', {
        range: range(state.minDisplacement, state.maxDisplacement, (value) => t('specs.value.cc', { value: format.number(value) })),
      }),
      remove: { minDisplacement: null, maxDisplacement: null },
    });
  }
  if (state.minSeats !== null) {
    chips.push({ key: 'seats', label: t('search.chips.seats', { value: state.minSeats }), remove: { minSeats: null } });
  }
  if (state.minCargoCapacityKg !== null) {
    chips.push({
      key: 'cargo',
      label: t('search.chips.cargo', { value: format.number(state.minCargoCapacityKg) }),
      remove: { minCargoCapacityKg: null },
    });
  }
  for (const key of FLAG_KEYS) {
    if (state[key]) chips.push({ key, label: t('search.flags.' + key), remove: flagPatch(key, false) });
  }
  if (state.premium) {
    chips.push({ key: 'premium', label: t('search.quick.premium'), remove: { premium: false } });
  }
  if (state.sellerKind !== null) {
    chips.push({ key: 'sellerKind', label: t('sellerKind.' + state.sellerKind), remove: { sellerKind: null } });
  }
  if (state.stock !== null) {
    chips.push({ key: 'stock', label: t('vehicleStock.' + state.stock), remove: { stock: null } });
  }
  if (state.certification !== null) {
    chips.push({
      key: 'certification',
      label: t('search.certificationChip', { level: t('certificationLevel.' + state.certification) }),
      remove: { certification: null },
    });
  }
  return chips;
}

/** Hoja inferior del movil: dialogo modal con foco atrapado, Escape para cerrar y el foco de vuelta al boton. */
function FilterSheet({
  open,
  onClose,
  title,
  children,
  footer,
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  children: ReactNode;
  footer: ReactNode;
}) {
  const { t } = useTranslation();
  const panel = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) return undefined;
    const previous = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    const overflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    panel.current?.focus();
    return () => {
      document.body.style.overflow = overflow;
      previous?.focus();
    };
  }, [open]);

  if (!open) return null;

  const onKeyDown = (event: ReactKeyboardEvent<HTMLDivElement>) => {
    if (event.key === 'Escape') {
      event.stopPropagation();
      onClose();
      return;
    }
    if (event.key !== 'Tab' || !panel.current) return;
    const focusable = Array.from(panel.current.querySelectorAll<HTMLElement>(FOCUSABLE)).filter(
      (element) => element.offsetParent !== null,
    );
    if (focusable.length === 0) return;
    const first = focusable[0];
    const last = focusable[focusable.length - 1];
    if (event.shiftKey && (document.activeElement === first || document.activeElement === panel.current)) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    }
  };

  return (
    <div className="m-sheet" onKeyDown={onKeyDown}>
      <div className="m-sheet__backdrop" aria-hidden="true" onClick={onClose} />
      <div
        ref={panel}
        className="m-sheet__panel"
        role="dialog"
        aria-modal="true"
        aria-labelledby="search-sheet-title"
        tabIndex={-1}
      >
        <div className="m-sheet__header">
          <h2 id="search-sheet-title" className="m-sheet__title">
            {title}
          </h2>
          <button type="button" className="m-sheet__close" onClick={onClose} aria-label={t('search.closeFilters')}>
            <span aria-hidden="true">×</span>
          </button>
        </div>
        <div className="m-sheet__body">{children}</div>
        <div className="m-sheet__footer">{footer}</div>
      </div>
    </div>
  );
}

export function SearchPage() {
  const { t } = useTranslation();
  usePageMeta({ title: t('seo.searchTitle'), description: t('seo.defaultDescription'), canonicalPath: '/search' });
  const isDesktop = useMediaQuery(DESKTOP_QUERY, true);
  const [searchParams, setSearchParams] = useSearchParams();
  const defaultCurrency = appConfig.currency;

  // La URL es la fuente de verdad de la consulta; draft es lo que el usuario ve mientras corre la espera de 300 ms.
  // Se comparan siempre las formas normalizadas (serializeSearch), asi el orden de los parametros de un enlace no
  // provoca una escritura de la URL al cargar.
  const urlKey = searchParams.toString();
  const urlState = useMemo(() => parseSearch(new URLSearchParams(urlKey), defaultCurrency), [urlKey, defaultCurrency]);
  const urlNormalized = useMemo(() => serializeSearch(urlState, defaultCurrency).toString(), [urlState, defaultCurrency]);
  const [draft, setDraft] = useState<SearchState>(urlState);
  const written = useRef(urlNormalized);

  // Atras y Adelante del navegador (o un enlace) cambian la URL desde fuera: el borrador la sigue.
  useEffect(() => {
    if (urlNormalized !== written.current) {
      written.current = urlNormalized;
      setDraft(urlState);
    }
  }, [urlNormalized, urlState]);

  // Historial: los cambios en vivo (texto, rangos, casillas, chips, orden) reemplazan la entrada actual, para que
  // Atras no recorra fragmentos de la busqueda. Solo las navegaciones deliberadas agregan una entrada: cambiar de
  // pagina, elegir una seccion del catalogo y limpiar todos los filtros (commit).
  const writeUrl = useCallback(
    (state: SearchState, mode: 'push' | 'replace') => {
      const next = serializeSearch(state, defaultCurrency).toString();
      if (next === written.current) return;
      written.current = next;
      setSearchParams(new URLSearchParams(next), { replace: mode === 'replace' });
    },
    [defaultCurrency, setSearchParams],
  );

  useEffect(() => {
    const timer = window.setTimeout(() => writeUrl(draft, 'replace'), DEBOUNCE_MS);
    return () => window.clearTimeout(timer);
  }, [draft, writeUrl]);

  const update = useCallback((patch: SearchPatch) => setDraft((current) => ({ ...current, ...patch, page: 0 })), []);

  // Navegacion deliberada: se escribe ya, como entrada nueva del historial (la espera ya no tiene nada que escribir).
  const commit = (next: SearchState) => {
    setDraft(next);
    writeUrl(next, 'push');
  };

  const query = useMemo(() => toQuery(urlState, appConfig.pageSize), [urlState]);
  const listings = useListings(query);
  const facets = useListingFacets(query);

  const [sheetOpen, setSheetOpen] = useState(false);
  useEffect(() => {
    if (isDesktop) setSheetOpen(false);
  }, [isDesktop]);

  const [text, setText] = useState(draft.q);
  useEffect(() => setText(draft.q), [draft.q]);

  const format = useFormat(defaultCurrency);
  const chips = useActiveChips(draft, facets.data);
  const filterCount = activeFilterCount(draft);
  const total = listings.data?.total ?? null;
  const facetTotal = facets.data?.total ?? total;
  const updating = listings.isFetching && listings.isPlaceholderData;

  // Vuelta desde el detalle: se recuerda esta URL (filtros y pagina) y, al volver, la posicion de desplazamiento.
  const location = useLocation();
  const navigationType = useNavigationType();
  useSearchReturnMemory(
    '/search' + (urlKey ? '?' + urlKey : ''),
    Boolean(listings.data && !listings.isPlaceholderData) || Boolean(listings.error),
    navigationType === 'POP' || wantsScrollRestore(location.state),
  );

  const changePage = (page: number) => {
    commit({ ...draft, page });
    window.scrollTo({ top: 0 });
  };

  const clearAll = () => commit(clearFilters(draft));

  const filters = <SearchFilters state={draft} facets={facets.data} onChange={update} />;

  return (
    <>
      <div className="m-search-hero">
        <PageTitle subtitle={t('search.subtitle')}>{t('search.title')}</PageTitle>

        <form
          className="m-search-bar"
          role="search"
          aria-label={t('search.searchLabel')}
          onSubmit={(event) => {
            event.preventDefault();
            update({ q: text });
          }}
        >
          <label className="m-visually-hidden" htmlFor="search-text">
            {t('search.textLabel')}
          </label>
          <svg className="m-search-bar__icon" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" aria-hidden="true">
            <circle cx="11" cy="11" r="7" />
            <path d="M20 20l-4-4" />
          </svg>
          <input
            id="search-text"
            type="search"
            className="m-input"
            placeholder={t('search.textPlaceholder')}
            maxLength={80}
            autoComplete="off"
            value={text}
            onChange={(event) => {
              setText(event.target.value);
              update({ q: event.target.value });
            }}
          />
        </form>
      </div>

      {/* Seccion del catalogo (add-motos-cuadraciclos, add-casas-rodantes): carros, motos, cuadraciclos o casas rodantes; se aplica de inmediato. */}
      <div className="m-search-quick m-search-sections" role="group" aria-label={t('search.section.label')}>
        {([null, ...VEHICLE_FAMILIES] as const).map((family) => (
          <button
            key={family ?? 'ALL'}
            type="button"
            className={draft.category === family ? 'm-chip m-chip--on' : 'm-chip'}
            aria-pressed={draft.category === family}
            onClick={() => commit({ ...draft, category: family, page: 0 })}
          >
            {t('search.section.' + (family ?? 'ALL'))}
          </button>
        ))}
      </div>

      <div className="m-search-layout">
        {isDesktop ? (
          <aside className="m-search-aside" aria-labelledby="search-filters-title">
            <div className="m-search-aside__header">
              <h2 id="search-filters-title" className="m-search-aside__title">
                {t('search.filtersTitle')}
              </h2>
              {filterCount > 0 ? (
                <button type="button" className="m-search-link" onClick={clearAll}>
                  {t('search.clearAll')}
                </button>
              ) : null}
            </div>
            {filters}
          </aside>
        ) : null}

        <section className="m-search-results" aria-labelledby="search-results-title" aria-busy={listings.isFetching}>
          {!isDesktop ? (
            <div className="m-search-mobile-bar">
              <Button
                variant="secondary"
                className="m-search-open"
                aria-haspopup="dialog"
                aria-expanded={sheetOpen}
                onClick={() => setSheetOpen(true)}
              >
                {t('search.openFilters', { count: filterCount })}
              </Button>
            </div>
          ) : null}

          {draft.page === 0 ? <FeaturedStrip id="search-promoted-title" compact /> : null}

          <QuickChips state={draft} onChange={update} />

          <div className="m-search-results__header">
            <h2 id="search-results-title" className="m-search-results__title" aria-live="polite">
              {total === null ? t('search.resultsLoading') : t('search.results', { count: total, value: format.number(total) })}
            </h2>
            <SaveSearchButton searchParams={searchParams} />
            <label className="m-search-sort">
              <span>{t('search.sortLabel')}</span>
              <select
                className="m-input"
                value={draft.sort}
                onChange={(event) => setDraft({ ...draft, sort: event.target.value as ListingSort, page: 0 })}
              >
                {LISTING_SORTS.map((sort) => (
                  <option key={sort} value={sort}>
                    {t('sort.' + sort)}
                  </option>
                ))}
              </select>
            </label>
          </div>

          {chips.length > 0 ? (
            <ul className="m-search-active" aria-label={t('search.activeFilters')}>
              {chips.map((chip) => (
                <li key={chip.key}>
                  <button
                    type="button"
                    className="m-search-active__chip"
                    aria-label={t('search.removeFilter', { label: chip.label })}
                    onClick={() => update(chip.remove)}
                  >
                    <span>{chip.label}</span>
                    <span aria-hidden="true">×</span>
                  </button>
                </li>
              ))}
              <li>
                <button type="button" className="m-search-link" onClick={clearAll}>
                  {t('search.clearAll')}
                </button>
              </li>
            </ul>
          ) : null}

          <p className="m-visually-hidden" aria-live="polite">
            {updating ? t('search.updating') : ''}
          </p>
          {listings.isLoading ? <Loading /> : null}
          <ErrorAlert error={listings.error} />
          {listings.data && listings.data.items.length === 0 ? (
            <div className="m-empty">
              <p>{t('search.noResults')}</p>
              {filterCount > 0 ? <p>{t('search.noResultsHint')}</p> : null}
            </div>
          ) : null}
          {listings.data && listings.data.items.length > 0 ? (
            <div className={updating ? 'm-search-grid m-search-grid--updating' : 'm-search-grid'}>
              {listings.data.items.map((listing) => (
                <ListingCard key={listing.id} listing={listing} />
              ))}
            </div>
          ) : null}
          {listings.data && listings.data.items.length > 0 ? (
            <Pagination page={listings.data.page} size={listings.data.size} total={listings.data.total} onChange={changePage} />
          ) : null}
          <CompareTray />
        </section>
      </div>

      {!isDesktop ? (
        <FilterSheet
          open={sheetOpen}
          onClose={() => setSheetOpen(false)}
          title={t('search.filtersTitle')}
          footer={
            <>
              <Button variant="secondary" onClick={clearAll} disabled={filterCount === 0}>
                {t('search.clear')}
              </Button>
              <Button className="m-sheet__submit" onClick={() => setSheetOpen(false)}>
                {facetTotal === null
                  ? t('search.showResultsLoading')
                  : t('search.showResults', { count: facetTotal, value: format.number(facetTotal) })}
              </Button>
            </>
          }
        >
          {filters}
        </FilterSheet>
      ) : null}
    </>
  );
}
