import { usePageMeta } from '../../seo';
import { searchCrumbs } from './searchCrumbs';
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
import type { ListingSummary } from '@motoria/api';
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
  Alert,
  Button,
  ErrorAlert,
  Loading,
  PageTitle,
  useBreadcrumbs,
  Pagination,
  useBuyerLocation,
  useFormat,
  useMediaQuery,
} from '@motoria/ui';
import { appConfig } from '../../config';
import { CompareTray } from '../pricing/CompareToggle';
import { ListingCard } from '../../components/ListingCard';
import { FeaturedStrip } from '../../components/FeaturedStrip';
import { SaveSearchButton } from '../market/SaveSearchButton';
import { QuickChips, SearchFilters, flagPatch, type SearchPatch } from './SearchFilters';
import { matchesBudget, readSavedBudget } from '../credit/savedBudget';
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
import {
  FROM_SEARCH_STATE,
  rememberGridScroll,
  saveSearchResults,
  shouldRestoreSearchScroll,
  useGridScrollMemory,
  useSearchReturnMemory,
} from './searchReturn';
import { OPEN_PARAM, afterRemoval, useOpenListing, useSplitKeyboard, withOpenId } from './openListing';
import { useHiddenListings, useHiddenListingsSync } from './hiddenListings';
import { NotInterestedButton, ResultCard, listingName } from './ResultCard';
import { DetailPanel } from './DetailPanel';
import { NearbyControls, canSortByDistance, sortPatch, useFollowBuyerLocation, useSearchOrigin } from './nearbySearch';
import { SearchToast, type ToastMessage } from './SearchToast';
import { SponsorCard, SponsorRail } from '../../components/sponsors/Sponsors';
import { sponsorSlots } from '../../components/sponsors/sponsors';
import { Fragment } from 'react';
import { BuyTabs } from '../highend/BuyTabs';
import './search.css';

// Busqueda publica (add-busqueda-dinamica, design D9 a D13). Escritorio: panel lateral fijo y resultados en vivo (los
// cambios se envian 300 ms despues del ultimo, sin boton «Aplicar»; mientras llega la respuesta se conservan los
// resultados anteriores). Movil: hoja inferior con «Filtros (n)», boton fijo «Ver N vehiculos» y «Limpiar». Todo el
// estado vive en la URL.

const DEBOUNCE_MS = 300;
const DESKTOP_QUERY = '(min-width: 960px)';
/** Vista dividida «lista + carro abierto al lado»: solo desde 1200 px; por debajo, tocar abre la ficha completa. */
const SPLIT_QUERY = '(min-width: 1200px)';
/** Columna de patrocinantes: solo desde 1680 px y sin carro abierto. */
const SPONSOR_RAIL_QUERY = '(min-width: 1680px)';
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
    // add-que-carro-me-alcanza: el tope es el presupuesto calculado en /financiamiento.
    const withinBudget = matchesBudget(state, readSavedBudget());
    chips.push({
      key: 'price',
      label: withinBudget
        ? t('affordability.searchChipActive', { amount: format.price(state.maxPrice, state.currency) })
        : t('search.chips.price', { range: range(state.minPrice, state.maxPrice, (value) => format.price(value, state.currency)) }),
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
  side = false,
}: {
  side?: boolean;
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
    <div className={side ? 'm-sheet m-sheet--side' : 'm-sheet'} onKeyDown={onKeyDown}>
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
  const isWide = useMediaQuery(SPLIT_QUERY, true);
  const showSponsorRail = useMediaQuery(SPONSOR_RAIL_QUERY, false) && appConfig.sponsorsEnabled;
  const [searchParams, setSearchParams] = useSearchParams();
  const defaultCurrency = appConfig.currency;
  const { openId, open, close } = useOpenListing();
  const split = isWide && openId !== null;

  // La URL es la fuente de verdad de la consulta; draft es lo que el usuario ve mientras corre la espera de 300 ms.
  // Se comparan siempre las formas normalizadas (serializeSearch), asi el orden de los parametros de un enlace no
  // provoca una escritura de la URL al cargar. El carro abierto (v) no es parte de la consulta: se conserva aparte.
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
      const params = new URLSearchParams(next);
      const current = new URLSearchParams(window.location.search).get(OPEN_PARAM);
      if (current) params.set(OPEN_PARAM, current);
      setSearchParams(params, { replace: mode === 'replace' });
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

  // add-ubicacion-cercania: «Más cercanos» y «A menos de N km» con el punto de referencia del lugar near.
  useFollowBuyerLocation(draft, update);
  const origin = useSearchOrigin(urlState);
  const buyerCode = useBuyerLocation().code;
  const query = useMemo(() => toQuery(urlState, appConfig.pageSize, origin), [urlState, origin]);
  const listings = useListings(query);
  const facets = useListingFacets(query);
  // Escala de los deslizadores: toda la sección, sin los demás filtros (así no cambia al filtrar).
  const scaleQuery = useMemo(() => ({ category: query.category }), [String(query.category ?? '')]);
  const scaleFacets = useListingFacets(scaleQuery);
  // Migas: «… › Buscar › Toyota › Corolla» cuando la búsqueda está acotada a una sección, marca, modelo o provincia.
  useBreadcrumbs(searchCrumbs(t, urlState, facets.data));

  const [sheetOpen, setSheetOpen] = useState(false);
  const sheetAvailable = !isDesktop || split;
  useEffect(() => {
    if (!sheetAvailable) setSheetOpen(false);
  }, [sheetAvailable]);

  const [text, setText] = useState(draft.q);
  useEffect(() => setText(draft.q), [draft.q]);

  const format = useFormat(defaultCurrency);
  const chips = useActiveChips(draft, facets.data);
  if (split && draft.category !== null) {
    chips.unshift({ key: 'category', label: t('search.section.' + draft.category), remove: { category: null } });
  }
  if (draft.radiusKm !== null) {
    chips.push({ key: 'radius', label: t('location.radiusOption', { km: draft.radiusKm }), remove: { radiusKm: null } });
  }
  const filterCount = activeFilterCount(draft);
  const total = listings.data?.total ?? null;
  const updating = listings.isFetching && listings.isPlaceholderData;

  // «Ver N vehículos» (F07): N solo se muestra si corresponde a los filtros que el usuario ve. Mientras corre la espera
  // de 300 ms (el borrador todavía no es la URL) o llega la respuesta, el botón dice «Actualizando resultados…»; los
  // datos anteriores que la caché conserva (placeholderData) no cuentan. Si fallan los conteos, sirve el total de los
  // resultados, que es de la misma consulta.
  const draftKey = useMemo(() => serializeSearch(draft, defaultCurrency).toString(), [draft, defaultCurrency]);
  const draftPending = draftKey !== urlNormalized;
  const freshFacetTotal = facets.data && !facets.isPlaceholderData ? facets.data.total : null;
  const freshListingTotal = listings.data && !listings.isPlaceholderData ? listings.data.total : null;
  const sheetTotal = draftPending ? null : (freshFacetTotal ?? freshListingTotal);
  const sheetUpdating = sheetTotal === null && (draftPending || facets.isFetching || listings.isFetching);
  const applyAndCloseSheet = () => {
    // Confirmar no espera al temporizador: los filtros pendientes se aplican ya.
    writeUrl(draft, 'replace');
    setSheetOpen(false);
  };

  // Página fuera de rango (F06): un enlace viejo (?page=999) o anuncios retirados dejan la página pedida más allá de
  // la última. Con el total real se va a la última página válida, reemplazando la entrada del historial.
  const settledPage = listings.data && !listings.isPlaceholderData ? listings.data : null;
  const lastPage = settledPage ? Math.max(0, Math.ceil(settledPage.total / Math.max(1, settledPage.size)) - 1) : null;
  const outOfRange = settledPage !== null && lastPage !== null && settledPage.items.length === 0 && urlState.page > lastPage;
  useEffect(() => {
    if (!outOfRange || lastPage === null) return;
    const fromPage = urlState.page;
    setDraft((current) => (current.page === fromPage ? { ...current, page: lastPage } : current));
    writeUrl({ ...urlState, page: lastPage }, 'replace');
  }, [outOfRange, lastPage, urlState, writeUrl]);
  // Una página en rango que llega vacía aunque hay resultados: no es «sin resultados», y necesita una salida.
  const emptyPage = settledPage !== null && settledPage.items.length === 0 && settledPage.total > 0 && settledPage.page > 0;

  // «No me interesa»: los anuncios ocultos (localStorage) salen de la lista; el aviso permite deshacer.
  const hidden = useHiddenListings();
  useHiddenListingsSync();
  const items = listings.data?.items ?? [];
  const visible = items.filter((item) => !hidden.isHidden(item.id));
  const hiddenOnPage = items.filter((item) => hidden.isHidden(item.id)).map((item) => item.id);
  const visibleIds = visible.map((item) => item.id);
  const [toast, setToast] = useState<ToastMessage | null>(null);
  const dismissToast = useCallback(() => setToast(null), []);

  // Vuelta desde el detalle: se recuerda esta URL (filtros y pagina) y la posicion de desplazamiento. La posicion se
  // recupera con los enlaces que lo piden («← N resultados», «Volver a la búsqueda» y la miga «Buscar» de la ficha) y
  // con Atrás/Adelante del navegador; una navegación nueva hacia la búsqueda empieza arriba.
  const location = useLocation();
  const navigationType = useNavigationType();
  const ready = Boolean(listings.data && !listings.isPlaceholderData) || Boolean(listings.error);
  useSearchReturnMemory(
    '/search' + (urlKey ? '?' + urlKey : ''),
    ready,
    shouldRestoreSearchScroll(location.state, navigationType, location.key),
  );
  // Abrir un carro en el panel cambia la cuadrícula por una columna: al cerrarlo se vuelve a donde iba la cuadrícula.
  const gridQuery = useMemo(() => withOpenId(new URLSearchParams(urlKey), null).toString(), [urlKey]);
  const gridUrl = '/search' + (gridQuery ? '?' + gridQuery : '');
  useGridScrollMemory(gridUrl, split);
  const openFromGrid = (id: string) => {
    rememberGridScroll(gridUrl);
    open(id);
  };

  // La ficha muestra «← N resultados» y «‹ Anterior · k de N · Siguiente ›» con los anuncios de esta pagina.
  const pageOffset = listings.data ? listings.data.page * listings.data.size : 0;
  const visibleKey = visibleIds.join(',');
  useEffect(() => {
    if (!listings.data || listings.isPlaceholderData) return;
    saveSearchResults({
      url: '/search' + (urlKey ? '?' + urlKey : ''),
      ids: visibleKey ? visibleKey.split(',') : [],
      offset: pageOffset,
      total: listings.data.total,
    });
  }, [listings.data, listings.isPlaceholderData, urlKey, visibleKey, pageOffset]);

  const hideListing = (listing: Pick<ListingSummary, 'id'>, name: string) => {
    if (listing.id === openId) {
      const next = afterRemoval(visibleIds, listing.id);
      if (next) open(next);
      else close();
    }
    hidden.hide(listing.id);
    setToast({
      key: Date.now(),
      text: t('searchSplit.hiddenToast', { name }),
      note: t('searchSplit.hiddenNote'),
      onUndo: () => hidden.unhide([listing.id]),
    });
  };

  // Vista dividida: la tarjeta abierta queda a la vista (solo si hace falta: abrir con el raton no mueve nada).
  const cardRefs = useRef(new Map<string, HTMLLIElement>());
  const panelRef = useRef<HTMLElement>(null);
  useEffect(() => {
    if (!split || !openId) return;
    cardRefs.current.get(openId)?.scrollIntoView({ block: 'nearest' });
    panelRef.current?.scrollTo?.({ top: 0 });
  }, [split, openId]);

  // ↑/↓ pasan al anterior/siguiente (con el foco en la lista o el panel, o sin foco; nunca en un campo ni con un
  // dialogo abierto); Esc cierra el panel.
  useSplitKeyboard(split, visibleIds, openId, open, close);

  // Altura de la cabecera del sitio: la barra de filtros y el panel quedan pegados justo debajo.
  const pageRef = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const header = document.querySelector<HTMLElement>('.m-header');
    const page = pageRef.current;
    if (!header || !page) return undefined;
    const apply = () => page.style.setProperty('--m-search-top', header.offsetHeight + 'px');
    apply();
    if (typeof ResizeObserver === 'undefined') return undefined;
    const observer = new ResizeObserver(apply);
    observer.observe(header);
    return () => observer.disconnect();
  }, []);

  const share = async () => {
    const url = window.location.href;
    try {
      if (typeof navigator.share === 'function') {
        await navigator.share({ url });
        return;
      }
      await navigator.clipboard.writeText(url);
      setToast({ key: Date.now(), text: t('searchSplit.panel.shareCopied') });
    } catch (error) {
      if (error instanceof DOMException && error.name === 'AbortError') return;
      setToast({ key: Date.now(), text: t('searchSplit.panel.shareFailed') });
    }
  };

  const changePage = (page: number) => {
    commit({ ...draft, page });
    window.scrollTo({ top: 0 });
  };

  const clearAll = () => commit(clearFilters(draft));

  const filters = (
    <>
      {/* Sin conteos por un fallo (F07): se dice y se puede reintentar; los filtros siguen funcionando. */}
      {facets.isError ? (
        <Alert tone="error" title={t('search.facetsError')}>
          <p>{t('search.facetsErrorHint')}</p>
          <Button variant="secondary" loading={facets.isFetching} onClick={() => void facets.refetch()}>
            {t('search.facetsRetry')}
          </Button>
        </Alert>
      ) : null}
      <SearchFilters state={draft} facets={facets.data} scale={scaleFacets.data} onChange={update} />
    </>
  );

  const resultsTitle = (
    <h2 id="search-results-title" className="m-search-results__title" aria-live="polite">
      {total === null ? t('search.resultsLoading') : t('search.results', { count: total, value: format.number(total) })}
    </h2>
  );
  const sortSelect = (
    <>
      <NearbyControls state={draft} onChange={update} />
      <label className="m-search-sort m-search-sort--order">
        <span>{split ? t('searchSplit.sort') : t('search.sortLabel')}</span>
        <select
          className="m-input"
          value={draft.sort}
          onChange={(event) => setDraft({ ...draft, ...sortPatch(event.target.value as ListingSort, draft, buyerCode), page: 0 })}
        >
          {LISTING_SORTS.filter((sort) => sort !== 'DISTANCE' || canSortByDistance(draft, buyerCode)).map((sort) => (
            <option key={sort} value={sort}>
              {t('sort.' + sort)}
            </option>
          ))}
        </select>
      </label>
    </>
  );
  const chipItems = chips.map((chip) => (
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
  ));
  const hiddenNotice =
    hiddenOnPage.length > 0 ? (
      <p className="m-search-hidden">
        {t('searchSplit.hiddenOnPage', { count: hiddenOnPage.length })} ·{' '}
        <button type="button" className="m-search-link" onClick={() => hidden.unhide(hiddenOnPage)}>
          {t('searchSplit.showHidden')}
        </button>
      </p>
    ) : null;
  const status = (
    <>
      <p className="m-visually-hidden" aria-live="polite">
        {updating ? t('search.updating') : ''}
      </p>
      {listings.isLoading ? <Loading /> : null}
      <ErrorAlert error={listings.error} />
      {outOfRange ? null : emptyPage ? (
        <div className="m-empty">
          <p>{t('search.pageEmpty')}</p>
          <div className="m-empty__actions">
            <Button variant="secondary" onClick={() => changePage(Math.max(0, draft.page - 1))}>
              {t('common.previous')}
            </Button>
            <Button variant="secondary" onClick={() => changePage(0)}>
              {t('search.firstPage')}
            </Button>
          </div>
        </div>
      ) : listings.data && visible.length === 0 ? (
        <div className="m-empty">
          <p>{t('search.noResults')}</p>
          {filterCount > 0 ? <p>{t('search.noResultsHint')}</p> : null}
        </div>
      ) : null}
    </>
  );
  const pagination =
    listings.data && listings.data.items.length > 0 ? (
      <Pagination page={listings.data.page} size={listings.data.size} total={listings.data.total} onChange={changePage} />
    ) : null;

  const slots = appConfig.sponsorsEnabled && !showSponsorRail ? sponsorSlots(visible.length) : new Map();

  return (
    <div ref={pageRef} className={'m-search-page' + (split ? ' m-search-page--split' : '')}>
      {split ? (
        <div className="m-split-toolbar" role="region" aria-label={t('searchSplit.toolbarLabel')}>
          <button
            type="button"
            className="m-split-toolbar__filters"
            aria-haspopup="dialog"
            aria-expanded={sheetOpen}
            aria-label={t('searchSplit.filtersLabel', { count: filterCount })}
            onClick={() => setSheetOpen(true)}
          >
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" aria-hidden="true">
              <path d="M4 7h16M4 12h16M4 17h16" />
            </svg>
            {t('searchSplit.filters')}
            {filterCount > 0 ? <span className="m-split-toolbar__count">{filterCount}</span> : null}
          </button>
          <form
            className="m-split-toolbar__search"
            role="search"
            aria-label={t('search.searchLabel')}
            onSubmit={(event) => {
              event.preventDefault();
              update({ q: text });
            }}
          >
            <label className="m-visually-hidden" htmlFor="search-text-split">
              {t('search.textLabel')}
            </label>
            <input
              id="search-text-split"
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
          {chips.length > 0 ? (
            <>
              <ul className="m-search-active m-split-toolbar__chips" aria-label={t('search.activeFilters')}>
                {chipItems}
              </ul>
              <button type="button" className="m-search-link m-split-toolbar__clear" onClick={clearAll}>
                {t('search.clearAll')}
              </button>
            </>
          ) : (
            <span className="m-split-toolbar__spacer" />
          )}
          {sortSelect}
        </div>
      ) : (
        <>
          <div className="m-search-hero">
            {/* add-gama-alta-coleccion: «Gama alta y colección» como pestaña de «Comprar». */}
            <BuyTabs />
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
        </>
      )}

      {split && openId ? (
        <div className="m-split">
          <section className="m-split__list" aria-labelledby="search-results-title" aria-busy={listings.isFetching}>
            <div className="m-split__count">{resultsTitle}</div>
            <p className="m-visually-hidden">{t('searchSplit.keyboardHint')}</p>
            {hiddenNotice}
            {status}
            {visible.length > 0 ? (
              <ul className={'m-split__cards' + (updating ? ' m-search-grid--updating' : '')} aria-label={t('searchSplit.listLabel')}>
                {visible.map((listing) => (
                  <ResultCard
                    key={listing.id}
                    ref={(element) => {
                      if (element) cardRefs.current.set(listing.id, element);
                      else cardRefs.current.delete(listing.id);
                    }}
                    listing={listing}
                    selected={listing.id === openId}
                    onOpen={open}
                    onHide={(item) => hideListing(item, listingName(item, t('listing.untitled')))}
                  />
                ))}
              </ul>
            ) : null}
            {pagination}
          </section>
          <DetailPanel
            ref={panelRef}
            id={openId}
            summary={items.find((item) => item.id === openId)}
            onHide={(id, name) => hideListing({ id }, name)}
            onShare={() => void share()}
          />
        </div>
      ) : (
        <div className={'m-search-layout' + (showSponsorRail ? ' m-search-layout--rail' : '')}>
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
            {draft.page === 0 ? <FeaturedStrip id="search-promoted-title" compact /> : null}

            <QuickChips state={draft} onChange={update} />

            {/* En móvil «Filtros (n)» va en este encabezado, junto al conteo y el orden (antes ocupaba una franja
                propia encima de los atajos): la primera tarjeta empieza más arriba. */}
            <div className="m-search-results__header">
              {resultsTitle}
              {!isDesktop ? (
                <Button
                  variant="secondary"
                  className="m-search-open"
                  aria-haspopup="dialog"
                  aria-expanded={sheetOpen}
                  onClick={() => setSheetOpen(true)}
                >
                  {t('search.openFilters', { count: filterCount })}
                </Button>
              ) : null}
              <SaveSearchButton searchParams={searchParams} />
              {sortSelect}
            </div>

            {chips.length > 0 ? (
              <ul className="m-search-active" aria-label={t('search.activeFilters')}>
                {chipItems}
                <li>
                  <button type="button" className="m-search-link" onClick={clearAll}>
                    {t('search.clearAll')}
                  </button>
                </li>
              </ul>
            ) : null}

            {hiddenNotice}
            {status}
            {visible.length > 0 ? (
              <div className={updating ? 'm-search-grid m-search-grid--updating' : 'm-search-grid'}>
                {visible.map((listing, index) => {
                  const name = listingName(listing, t('listing.untitled'));
                  const sponsor = slots.get(index);
                  return (
                    <Fragment key={listing.id}>
                      <ListingCard
                        listing={listing}
                        onOpen={isWide ? openFromGrid : undefined}
                        linkState={FROM_SEARCH_STATE}
                        extraActions={
                          <NotInterestedButton name={name} className="m-fav m-fav--compact" onClick={() => hideListing(listing, name)} />
                        }
                      />
                      {sponsor ? <SponsorCard sponsor={sponsor} /> : null}
                    </Fragment>
                  );
                })}
              </div>
            ) : null}
            {pagination}
            <CompareTray />
          </section>

          {showSponsorRail ? <SponsorRail /> : null}
        </div>
      )}

      {sheetAvailable ? (
        <FilterSheet
          open={sheetOpen}
          side={split}
          onClose={() => setSheetOpen(false)}
          title={t('search.filtersTitle')}
          footer={
            <>
              <Button variant="secondary" onClick={clearAll} disabled={filterCount === 0}>
                {t('search.clear')}
              </Button>
              <Button className="m-sheet__submit" onClick={applyAndCloseSheet} aria-live="polite">
                {sheetTotal !== null
                  ? t('search.showResults', { count: sheetTotal, value: format.number(sheetTotal) })
                  : sheetUpdating
                    ? t('search.updating')
                    : t('search.showResultsLoading')}
              </Button>
            </>
          }
        >
          {filters}
        </FilterSheet>
      ) : null}
      <SearchToast toast={toast} onDismiss={dismissToast} />
    </div>
  );
}
