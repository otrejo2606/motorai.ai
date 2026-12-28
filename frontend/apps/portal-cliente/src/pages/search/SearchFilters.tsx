import { useId, useMemo, useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import {
  BODY_TYPES,
  bodyTypesFor,
  CARGO_BODY_TYPES,
  CERTIFICATION_LEVELS,
  CURRENCIES,
  DRIVETRAINS,
  EXTERIOR_COLORS,
  FUELS,
  PLATE_DIGITS,
  PROVINCES,
  TRANSMISSIONS,
  VEHICLE_CONDITIONS,
  VEHICLE_FEATURES,
  VEHICLE_USAGES,
  makeLogoMap,
  makeOfCode,
  modelOfVersionCode,
  useCatalogMakes,
  type CatalogFacetCount,
  type Currency,
  type Drivetrain,
  type FacetCount,
  type ListingFacets,
  type RangeStats,
  type VehicleFeature,
} from '@motoria/api';
import {
  BodyTypeIcon,
  CargoBodyIcon,
  DrivetrainIcon,
  EXTERIOR_COLOR_SWATCHES,
  FeatureIcon,
  UsageIcon,
  useFormat,
} from '@motoria/ui';
import { drivetrainMatches, featureMatches, foldText } from '../sell/equipmentPresets';
import { RangeSlider } from './RangeSlider';
import { FLAG_KEYS, SEARCH_LIMITS, toggle, type FlagKey, type SearchState } from './searchState';
import { matchesBudget, readSavedBudget } from '../credit/savedBudget';

// Panel de filtros de la busqueda (add-busqueda-dinamica, design D9 a D12). Cada grupo es un fieldset con su legend;
// los conteos llegan de GET /listings/facets (cada grupo contado sin su propio filtro) y las opciones que darian 0
// resultados se atenuan y no se pueden marcar. Los cambios se aplican al momento: la pagina los envia con 300 ms de
// espera, sin boton «Aplicar».

export type SearchPatch = Partial<SearchState>;

export interface SearchFiltersProps {
  state: SearchState;
  facets: ListingFacets | undefined;
  /** Facetas de toda la sección, sin los demás filtros: fijan la escala de los deslizadores. */
  scale?: ListingFacets | undefined;
  onChange: (patch: SearchPatch) => void;
}

/** Las 12 caracteristicas mas buscadas, como atajo del filtro de equipamiento. */
export const TOP_SEARCH_FEATURES: readonly VehicleFeature[] = [
  'AIR_CONDITIONING',
  'AUTOMATIC_CLIMATE_CONTROL',
  'REAR_CAMERA',
  'APPLE_CARPLAY',
  'ANDROID_AUTO',
  'KEYLESS_ENTRY',
  'PUSH_BUTTON_START',
  'SUNROOF',
  'LEATHER_UPHOLSTERY',
  'CRUISE_CONTROL',
  'ALLOY_WHEELS',
  'FOG_LIGHTS',
];

const BRANDS_SHOWN = 8;
const FEATURE_MATCHES_SHOWN = 24;
const SEAT_OPTIONS = [2, 5, 7, 8, 12] as const;
const FOUR_BY_FOUR = ['FOUR_WD', 'FOUR_WD_NO_LOW'] as const;
const AUTOMATIC = ['AUTOMATIC', 'CVT', 'DUAL_CLUTCH'] as const;
/** Mismas carrocerias que commercialApplies de @motoria/api: abren el bloque comercial. */
const COMMERCIAL_BODY_TYPES = ['PICKUP', 'TRUCK', 'VAN', 'MICROBUS'] as const;

function countMap(counts: readonly FacetCount[] | undefined): Map<string, number> | null {
  if (!counts) return null;
  return new Map(counts.map((item) => [item.value.toLowerCase(), item.count]));
}

function countOf(map: Map<string, number> | null, value: string): number | null {
  if (!map) return null;
  return map.get(value.toLowerCase()) ?? 0;
}

/** Cambio de una sola bandera, tipado sin propiedades calculadas. */
export function flagPatch(key: FlagKey, value: boolean): SearchPatch {
  const patch: SearchPatch = {};
  patch[key] = value;
  return patch;
}

function hasAll<T>(values: readonly T[], wanted: readonly T[]): boolean {
  return wanted.every((value) => values.includes(value));
}

/** Paso del control deslizante: unas 100 posiciones redondeadas a 1, 2 o 5 por potencia de 10. */
function niceStep(span: number): number {
  if (span <= 100) return 1;
  const raw = span / 100;
  const power = Math.pow(10, Math.floor(Math.log10(raw)));
  const unit = raw / power;
  return (unit <= 1 ? 1 : unit <= 2 ? 2 : unit <= 5 ? 5 : 10) * power;
}

/** Tope del rango de precio cuando los resultados no dan uno (sin anuncios o un solo precio). */
const PRICE_FALLBACK_MAX: Record<string, number> = { CRC: 50_000_000, USD: 100_000 };

/**
 * Escala de un deslizador: de 0 (o del mínimo real) al máximo real, redondeada al paso hacia afuera y ampliada para
 * incluir los valores elegidos. Sin datos, o con un solo valor, usa el tope por defecto.
 */
function sliderScale(
  stats: RangeStats | undefined,
  low: number | null,
  high: number | null,
  fallbackMax: number,
): { min: number; max: number; step: number } {
  const statMin = stats?.min ?? null;
  const statMax = stats?.max ?? null;
  const usable = statMin !== null && statMax !== null && statMax > statMin;
  const rawMin = Math.min(usable ? statMin : 0, low ?? Infinity, high ?? Infinity);
  const rawMax = Math.max(usable ? statMax : fallbackMax, low ?? 0, high ?? 0);
  const step = niceStep(rawMax - rawMin);
  return { min: Math.floor(rawMin / step) * step, max: Math.ceil(rawMax / step) * step, step };
}

interface ChipOption<T> {
  value: T;
  label: string;
  icon?: ReactNode;
  count: number | null;
}

/** Varias opciones como chips (aria-pressed), con el conteo de cada una. */
function MultiChips<T extends string | number>({
  legend,
  hint,
  options,
  selected,
  onToggle,
}: {
  legend: string;
  hint?: string;
  options: ChipOption<T>[];
  selected: readonly T[];
  onToggle: (value: T) => void;
}) {
  const { t } = useTranslation();
  return (
    <fieldset className="m-choice m-search-group">
      <legend className="m-choice__legend">{legend}</legend>
      {hint ? <p className="m-field__hint">{hint}</p> : null}
      <div className="m-choice__list m-choice__list--compact">
        {options.map((option) => {
          const on = selected.includes(option.value);
          const empty = !on && option.count === 0;
          return (
            <button
              key={String(option.value)}
              type="button"
              className={'m-chip' + (on ? ' m-chip--on' : '') + (empty ? ' m-search-empty' : '')}
              aria-pressed={on}
              disabled={empty}
              onClick={() => onToggle(option.value)}
            >
              {option.icon ? <span className="m-chip__icon">{option.icon}</span> : null}
              <span className="m-chip__label">{option.label}</span>
              {option.count !== null ? (
                <>
                  <span className="m-search-count" aria-hidden="true">
                    {option.count}
                  </span>
                  <span className="m-visually-hidden">{t('search.optionCount', { count: option.count })}</span>
                </>
              ) : null}
            </button>
          );
        })}
      </div>
    </fieldset>
  );
}

/** Lista de casillas con conteo (marcas y modelos). */
function CheckList({
  items,
  selected,
  onToggle,
  label,
}: {
  items: { value: string; label: string; count: number | null; logoUrl?: string }[];
  selected: (value: string) => boolean;
  onToggle: (value: string) => void;
  label: string;
}) {
  const { t } = useTranslation();
  const id = useId();
  return (
    <ul className="m-search-checklist" aria-label={label}>
      {items.map((item, index) => {
        const on = selected(item.value);
        const empty = !on && item.count === 0;
        return (
          <li key={item.value}>
            <input
              id={id + index}
              type="checkbox"
              className="m-search-checklist__input"
              checked={on}
              disabled={empty}
              onChange={() => onToggle(item.value)}
            />
            <label htmlFor={id + index} className={'m-search-checklist__label' + (empty ? ' m-search-empty' : '')}>
              <span>
                {/* add-logos-marcas: logo de 20 px junto al nombre (decorativo: el nombre ya lo dice). */}
                {item.logoUrl ? (
                  <img
                    src={item.logoUrl}
                    alt=""
                    width={20}
                    height={20}
                    loading="lazy"
                    decoding="async"
                    style={{ objectFit: 'contain', verticalAlign: 'middle', marginRight: 8, padding: 2, borderRadius: 4, background: '#fff' }}
                  />
                ) : null}
                {item.label}
              </span>
              {item.count !== null ? (
                <>
                  <span className="m-search-count" aria-hidden="true">
                    {item.count}
                  </span>
                  <span className="m-visually-hidden">{t('search.optionCount', { count: item.count })}</span>
                </>
              ) : null}
            </label>
          </li>
        );
      })}
    </ul>
  );
}

/** Nombre de una entrada del catalogo; las marcas y modelos nunca se traducen. */
function catalogLabel(item: CatalogFacetCount): string {
  return item.name ?? item.code;
}

/**
 * Marcas del catalogo (add-catalogo-vehiculos, design D6): todas las activas, con 0 si los demas filtros las dejan sin
 * anuncios. Las de mas anuncios primero; luego el resto por nombre.
 */
function BrandFilter({ state, facets, onChange }: SearchFiltersProps) {
  const { t } = useTranslation();
  const [query, setQuery] = useState('');
  const [showAll, setShowAll] = useState(false);
  const id = useId();
  const catalogMakes = useCatalogMakes().data;

  const brands = useMemo(() => {
    const logos = makeLogoMap(catalogMakes);
    const list: { value: string; label: string; count: number | null; logoUrl?: string }[] = [...(facets?.makes ?? [])]
      .sort((a, b) => b.count - a.count || catalogLabel(a).localeCompare(catalogLabel(b)))
      .map((item) => ({
        value: item.code,
        label: catalogLabel(item),
        count: item.count as number | null,
        logoUrl: logos.get(item.code),
      }));
    const chosen = [...state.makes, ...state.catalogModels.map(makeOfCode)];
    for (const make of chosen) {
      if (!list.some((item) => item.value === make)) list.unshift({ value: make, label: make, count: facets ? 0 : null });
    }
    return list;
  }, [facets, state.makes, state.catalogModels, catalogMakes]);

  const isSelected = (make: string) =>
    state.makes.includes(make) || state.catalogModels.some((model) => makeOfCode(model) === make);

  const folded = foldText(query.trim());
  const filtered = folded === '' ? brands : brands.filter((item) => foldText(item.label).includes(folded));
  const visible = folded !== '' || showAll ? filtered : filtered.slice(0, BRANDS_SHOWN);

  const onToggle = (make: string) => {
    if (isSelected(make)) {
      // Quitar la marca quita tambien sus modelos y versiones.
      onChange({
        makes: state.makes.filter((item) => item !== make),
        catalogModels: state.catalogModels.filter((model) => makeOfCode(model) !== make),
        versions: state.versions.filter((version) => makeOfCode(version) !== make),
      });
    } else if (state.makes.length < SEARCH_LIMITS.brands) {
      onChange({ makes: [...state.makes, make] });
    }
  };

  return (
    <fieldset className="m-search-group">
      <legend className="m-choice__legend">{t('search.brands')}</legend>
      <label className="m-visually-hidden" htmlFor={id}>
        {t('search.brandSearch')}
      </label>
      <input
        id={id}
        type="search"
        className="m-input m-search-filter-input"
        placeholder={t('search.brandSearch')}
        autoComplete="off"
        value={query}
        onChange={(event) => setQuery(event.target.value)}
      />
      {visible.length > 0 ? (
        <CheckList items={visible} selected={isSelected} onToggle={onToggle} label={t('search.brands')} />
      ) : (
        <p className="m-field__hint">{t('search.noBrands')}</p>
      )}
      {folded === '' && filtered.length > BRANDS_SHOWN ? (
        <button type="button" className="m-search-link" aria-expanded={showAll} onClick={() => setShowAll(!showAll)}>
          {showAll ? t('search.brandsFewer') : t('search.brandsAll', { count: filtered.length })}
        </button>
      ) : null}
    </fieldset>
  );
}

/** Modelos del catalogo de las marcas elegidas, agrupados por marca (todos, con 0 si no tienen anuncios). */
function ModelFilter({ state, facets, onChange }: SearchFiltersProps) {
  const { t } = useTranslation();
  const models = facets?.catalogModels ?? [];
  const chosenMakes = Array.from(new Set([...state.makes, ...state.catalogModels.map(makeOfCode)]));
  if (chosenMakes.length === 0) {
    return (
      <fieldset className="m-search-group">
        <legend className="m-choice__legend">{t('search.models')}</legend>
        <p className="m-field__hint">{t('search.modelsHint')}</p>
      </fieldset>
    );
  }
  const makeName = (make: string) => {
    const found = facets?.makes.find((item) => item.code === make);
    return found ? catalogLabel(found) : make;
  };
  const isSelected = (value: string) => state.catalogModels.includes(value);
  const onToggle = (value: string) => {
    if (isSelected(value)) {
      onChange({
        catalogModels: state.catalogModels.filter((model) => model !== value),
        versions: state.versions.filter((version) => modelOfVersionCode(version) !== value),
      });
    } else if (state.catalogModels.length < SEARCH_LIMITS.models) {
      onChange({ catalogModels: [...state.catalogModels, value] });
    }
  };
  return (
    <fieldset className="m-search-group">
      <legend className="m-choice__legend">{t('search.models')}</legend>
      {chosenMakes.map((make) => {
        const brandLabel = makeName(make);
        const items = models
          .filter((item) => (item.parentCode ?? makeOfCode(item.code)) === make)
          .map((item) => ({ value: item.code, label: catalogLabel(item), count: item.count as number | null }));
        for (const model of state.catalogModels.filter((value) => makeOfCode(value) === make)) {
          if (!items.some((item) => item.value === model)) {
            items.unshift({ value: model, label: model.slice(model.indexOf('.') + 1), count: facets ? 0 : null });
          }
        }
        return (
          <div key={make} className="m-search-model-group">
            <p className="m-search-model-group__title">{t('search.modelsOfBrand', { brand: brandLabel })}</p>
            {items.length > 0 ? (
              <CheckList
                items={items}
                selected={isSelected}
                onToggle={onToggle}
                label={t('search.modelsOfBrand', { brand: brandLabel })}
              />
            ) : (
              <p className="m-field__hint">{t('search.noModels')}</p>
            )}
          </div>
        );
      })}
    </fieldset>
  );
}

/** Versiones de los modelos elegidos (opcional); solo cuentan los anuncios con version del catalogo. */
function VersionFilter({ state, facets, onChange }: SearchFiltersProps) {
  const { t } = useTranslation();
  if (state.catalogModels.length === 0) return null;
  const versions = facets?.versions ?? [];
  const items = versions.map((item) => ({
    value: item.code,
    label:
      catalogLabel(item) +
      (item.yearFrom !== null
        ? ' (' + (item.yearTo !== null && item.yearTo !== item.yearFrom ? item.yearFrom + '-' + item.yearTo : String(item.yearFrom)) + ')'
        : ''),
    count: item.count as number | null,
  }));
  for (const version of state.versions) {
    if (!items.some((item) => item.value === version)) {
      items.unshift({ value: version, label: version.split('.').slice(2).join(' '), count: facets ? 0 : null });
    }
  }
  const onToggle = (value: string) => {
    if (state.versions.includes(value)) {
      onChange({ versions: state.versions.filter((version) => version !== value) });
    } else if (state.versions.length < SEARCH_LIMITS.models) {
      onChange({ versions: [...state.versions, value] });
    }
  };
  return (
    <fieldset className="m-search-group">
      <legend className="m-choice__legend">{t('catalog.search.versions')}</legend>
      <p className="m-field__hint">{t('catalog.search.versionsHint')}</p>
      {items.length > 0 ? (
        <CheckList
          items={items}
          selected={(value) => state.versions.includes(value)}
          onToggle={onToggle}
          label={t('catalog.search.versions')}
        />
      ) : (
        <p className="m-field__hint">{t('catalog.search.noVersions')}</p>
      )}
    </fieldset>
  );
}

function FeatureFilter({ state, onChange }: Pick<SearchFiltersProps, 'state' | 'onChange'>) {
  const { t, i18n } = useTranslation();
  const [query, setQuery] = useState('');
  const id = useId();
  const folded = foldText(query.trim());
  const shown: VehicleFeature[] =
    folded === ''
      ? Array.from(new Set([...state.features, ...TOP_SEARCH_FEATURES]))
      : VEHICLE_FEATURES.filter((feature) => featureMatches(feature, folded, t('features.' + feature), i18n.language)).slice(
          0,
          FEATURE_MATCHES_SHOWN,
        );
  // «dual» o «reductora» tambien encuentran la traccion (drivetrainKeywords): se ofrece como chip aqui mismo.
  const drivetrains: Drivetrain[] =
    folded === ''
      ? []
      : DRIVETRAINS.filter((value) => drivetrainMatches(value, folded, t('specs.drivetrain.' + value), i18n.language));
  const onToggle = (feature: VehicleFeature) => {
    if (state.features.includes(feature) || state.features.length < SEARCH_LIMITS.features) {
      onChange({ features: toggle(state.features, feature) });
    }
  };
  return (
    <fieldset className="m-search-group">
      <legend className="m-choice__legend">{t('search.equipment')}</legend>
      <p className="m-field__hint">{t('search.equipmentHint')}</p>
      <label className="m-visually-hidden" htmlFor={id}>
        {t('search.equipmentSearch')}
      </label>
      <input
        id={id}
        type="search"
        className="m-input m-search-filter-input"
        placeholder={t('search.equipmentPlaceholder')}
        autoComplete="off"
        value={query}
        onChange={(event) => setQuery(event.target.value)}
      />
      {folded === '' ? <p className="m-search-model-group__title">{t('search.equipmentTop')}</p> : null}
      {drivetrains.length > 0 ? (
        <div className="m-choice__list m-choice__list--compact" role="group" aria-label={t('search.drivetrain')}>
          {drivetrains.map((value) => {
            const on = state.drivetrains.includes(value);
            return (
              <button
                key={value}
                type="button"
                className={on ? 'm-chip m-chip--on' : 'm-chip'}
                aria-pressed={on}
                onClick={() => onChange({ drivetrains: toggle(state.drivetrains, value) })}
              >
                <span className="m-chip__icon">
                  <DrivetrainIcon value={value} size={18} />
                </span>
                <span className="m-chip__label">{t('specs.drivetrain.' + value)}</span>
              </button>
            );
          })}
        </div>
      ) : null}
      {shown.length > 0 ? (
        <div className="m-choice__list m-choice__list--compact" role="group" aria-label={t('search.equipment')}>
          {shown.map((feature) => {
            const on = state.features.includes(feature);
            return (
              <button
                key={feature}
                type="button"
                className={on ? 'm-chip m-chip--on' : 'm-chip'}
                aria-pressed={on}
                onClick={() => onToggle(feature)}
              >
                <span className="m-chip__icon">
                  <FeatureIcon feature={feature} size={18} />
                </span>
                <span className="m-chip__label">{t('features.' + feature)}</span>
              </button>
            );
          })}
        </div>
      ) : drivetrains.length === 0 ? (
        <p className="m-field__hint">{t('search.equipmentNoMatch')}</p>
      ) : null}
    </fieldset>
  );
}

/**
 * Nivel minimo de inspeccion certificada (add-inspeccion-ia-certificacion): una sola opcion a la vez, como un minimo;
 * tocar la elegida la quita. Cada conteo es «al menos ese nivel» con los demas filtros (facets.certificationLevels).
 */
function CertificationFilter({ state, facets, onChange }: SearchFiltersProps) {
  const { t } = useTranslation();
  const counts = countMap(facets?.certificationLevels);
  return (
    <fieldset className="m-choice m-search-group">
      <legend className="m-choice__legend">{t('search.certification')}</legend>
      <p className="m-field__hint">{t('search.certificationHint')}</p>
      <div className="m-choice__list m-choice__list--compact">
        {CERTIFICATION_LEVELS.map((level) => {
          const on = state.certification === level;
          const count = countOf(counts, level);
          const empty = !on && count === 0;
          return (
            <button
              key={level}
              type="button"
              className={'m-chip' + (on ? ' m-chip--on' : '') + (empty ? ' m-search-empty' : '')}
              aria-pressed={on}
              disabled={empty}
              onClick={() => onChange({ certification: on ? null : level })}
            >
              <span className="m-chip__label">{t('certificationLevel.' + level)}</span>
              {count !== null ? (
                <>
                  <span className="m-search-count" aria-hidden="true">
                    {count}
                  </span>
                  <span className="m-visually-hidden">{t('search.optionCount', { count })}</span>
                </>
              ) : null}
            </button>
          );
        })}
      </div>
    </fieldset>
  );
}

/** Atajos de un toque: combinan varias opciones de un grupo o una bandera. */
export function QuickChips({ state, onChange }: Pick<SearchFiltersProps, 'state' | 'onChange'>) {
  const { t } = useTranslation();
  const fourByFour = hasAll(state.drivetrains, FOUR_BY_FOUR);
  const automatic = hasAll(state.transmissions, AUTOMATIC);
  // add-que-carro-me-alcanza: solo para quien calculó su presupuesto en /financiamiento en esta pestaña.
  const budget = readSavedBudget();
  const withinBudget = matchesBudget(state, budget);
  const chips: {
    key: string;
    label: string;
    on: boolean;
    apply: () => void;
  }[] = [
    ...(budget
      ? [
          {
            key: 'budget',
            label: t('affordability.searchChip'),
            on: withinBudget,
            apply: () =>
              onChange(
                withinBudget
                  ? { minPrice: null, maxPrice: null }
                  : { currency: budget.currency, minPrice: null, maxPrice: budget.maxPrice },
              ),
          },
        ]
      : []),
    // add-atajos-agencia-premium: atraviesan carros, motos y tipos de carrocería.
    {
      key: 'electric',
      label: t('search.quick.electric'),
      on: state.fuels.includes('ELECTRIC'),
      apply: () => onChange({ fuels: toggle(state.fuels, 'ELECTRIC') }),
    },
    {
      key: 'premium',
      label: t('search.quick.premium'),
      on: state.premium,
      apply: () => onChange({ premium: !state.premium }),
    },
    ...(['NEW', 'USED'] as const).map((stock) => {
      const on = state.sellerKind === 'DEALER' && state.stock === stock;
      return {
        key: 'dealer' + stock,
        label: t('search.quick.dealer' + stock),
        on,
        apply: () => onChange(on ? { sellerKind: null, stock: null } : { sellerKind: 'DEALER' as const, stock }),
      };
    }),
    {
      key: 'fourByFour',
      label: t('search.quick.fourByFour'),
      on: fourByFour,
      apply: () =>
        onChange({
          drivetrains: fourByFour
            ? state.drivetrains.filter((item) => !(FOUR_BY_FOUR as readonly string[]).includes(item))
            : Array.from(new Set([...state.drivetrains, ...FOUR_BY_FOUR])),
        }),
    },
    {
      key: 'diesel',
      label: t('search.quick.diesel'),
      on: state.fuels.includes('DIESEL'),
      apply: () => onChange({ fuels: toggle(state.fuels, 'DIESEL') }),
    },
    {
      key: 'automatic',
      label: t('search.quick.automatic'),
      on: automatic,
      apply: () =>
        onChange({
          transmissions: automatic
            ? state.transmissions.filter((item) => !(AUTOMATIC as readonly string[]).includes(item))
            : Array.from(new Set([...state.transmissions, ...AUTOMATIC])),
        }),
    },
    ...(['taxPaid', 'inspectionCurrent', 'singleOwner', 'acceptsTradeIn', 'negotiable', 'certified'] as const).map((key) => ({
      key,
      label: t('search.quick.' + key),
      on: state[key],
      apply: () => onChange(flagPatch(key, !state[key])),
    })),
  ];
  return (
    <div className="m-search-quick" role="group" aria-label={t('search.quick.label')}>
      {/* Las motos no tienen 4×4 (add-motos-cuadraciclos). */}
      {chips
        .filter((chip) => chip.key !== 'fourByFour' || state.category !== 'MOTORCYCLE')
        .map((chip) => (
          <button
            key={chip.key}
            type="button"
            className={chip.on ? 'm-chip m-chip--on' : 'm-chip'}
            aria-pressed={chip.on}
            onClick={chip.apply}
          >
            <span className="m-chip__label">{chip.label}</span>
          </button>
        ))}
    </div>
  );
}

function hasMoreFilters(state: SearchState): boolean {
  return (
    state.provinces.length > 0 ||
    state.plateDigits.length > 0 ||
    state.exteriorColors.length > 0 ||
    state.minSeats !== null ||
    state.conditions.length > 0 ||
    state.features.length > 0 ||
    state.usages.length > 0 ||
    state.cargoBodyTypes.length > 0 ||
    state.minCargoCapacityKg !== null ||
    FLAG_KEYS.some((key) => state[key])
  );
}

export function SearchFilters({ state, facets, scale, onChange }: SearchFiltersProps) {
  const { t } = useTranslation();
  const format = useFormat(state.currency);
  const [moreOpen, setMoreOpen] = useState(() => hasMoreFilters(state));

  const counts = useMemo(
    () => ({
      provinces: countMap(facets?.provinces),
      fuels: countMap(facets?.fuels),
      transmissions: countMap(facets?.transmissions),
      drivetrains: countMap(facets?.drivetrains),
      bodyTypes: countMap(facets?.bodyTypes),
      usages: countMap(facets?.usages),
      cargoBodyTypes: countMap(facets?.cargoBodyTypes),
      exteriorColors: countMap(facets?.exteriorColors),
      conditions: countMap(facets?.conditions),
      plateDigits: countMap(facets?.plateLastDigits),
    }),
    [facets],
  );

  // Escala de los deslizadores: sale de TODA la sección (scale), no de los resultados filtrados, para que la barra no
  // cambie de tamaño al aplicar otro filtro y el valor elegido no quede fuera. Cada escala empieza y termina en un
  // múltiplo del paso (así el control llega a los dos extremos), incluye siempre lo que la persona eligió y nunca
  // queda bloqueada: sin datos se ofrece un rango amplio por defecto.
  const source = scale ?? facets;
  const priceStats = source?.prices.find((item) => item.currency === state.currency);
  const price = sliderScale(priceStats, state.minPrice, state.maxPrice, PRICE_FALLBACK_MAX[state.currency] ?? PRICE_FALLBACK_MAX.CRC);
  const thisYear = new Date().getFullYear();
  const yearLow = source?.year?.min ?? thisYear - 30;
  const yearHigh = source?.year?.max ?? thisYear + 1;
  const year = {
    min: Math.min(yearLow, state.yearFrom ?? yearLow, yearHigh - 1),
    max: Math.max(yearHigh, state.yearTo ?? yearHigh),
    step: 1,
  };
  const mileage = sliderScale(source?.mileage ? { min: 0, max: source.mileage.max } : undefined, state.minMileage, state.maxMileage, 300_000);
  const displacement = sliderScale(source?.displacement, state.minDisplacement, state.maxDisplacement, 6_000);
  // El bloque comercial aparece cuando la carroceria o el uso lo justifican, o si ya tiene un filtro puesto.
  const commercialOpen =
    state.bodyTypes.some((value) => (COMMERCIAL_BODY_TYPES as readonly string[]).includes(value)) ||
    state.usages.some((value) => value !== 'PRIVATE') ||
    state.cargoBodyTypes.length > 0 ||
    state.minCargoCapacityKg !== null;

  const flagCount = (key: FlagKey): number | null => (facets ? facets.flags[key] : null);

  return (
    <div className="m-search-filters">
      <BrandFilter state={state} facets={facets} onChange={onChange} />
      <ModelFilter state={state} facets={facets} onChange={onChange} />
      <VersionFilter state={state} facets={facets} onChange={onChange} />

      <fieldset className="m-search-group">
        <legend className="m-choice__legend">{t('search.priceCurrency')}</legend>
        <div className="m-choice__list m-choice__list--compact">
          {CURRENCIES.map((currency: Currency) => (
            <button
              key={currency}
              type="button"
              className={state.currency === currency ? 'm-chip m-chip--on' : 'm-chip'}
              aria-pressed={state.currency === currency}
              onClick={() => onChange({ currency, minPrice: null, maxPrice: null })}
            >
              <span className="m-chip__label">{t('currency.' + currency)}</span>
            </button>
          ))}
        </div>
      </fieldset>
      <RangeSlider
        legend={t('search.price')}
        hint={t('search.priceHint', { currency: state.currency })}
        min={price.min}
        max={price.max}
        step={price.step}
        low={state.minPrice}
        high={state.maxPrice}
        onChange={(low, high) => onChange({ minPrice: low, maxPrice: high })}
        format={(value) => format.price(value, state.currency)}
        formatField={format.number}
        lowLabel={t('search.min')}
        highLabel={t('search.max')}
        anyLabel={t('search.any')}
      />
      <RangeSlider
        legend={t('search.year')}
        min={year.min}
        max={year.max}
        step={1}
        low={state.yearFrom}
        high={state.yearTo}
        onChange={(low, high) => onChange({ yearFrom: low, yearTo: high })}
        format={(value) => String(value)}
        formatField={(value) => String(value)}
        lowLabel={t('search.from')}
        highLabel={t('search.to')}
        anyLabel={t('search.any')}
      />
      <RangeSlider
        legend={t('search.mileage')}
        min={mileage.min}
        max={mileage.max}
        step={mileage.step}
        low={state.minMileage}
        high={state.maxMileage}
        onChange={(low, high) => onChange({ minMileage: low, maxMileage: high })}
        format={(value) => t('listing.mileageValue', { value: format.number(value) })}
        formatField={format.number}
        lowLabel={t('search.min')}
        highLabel={t('search.max')}
        anyLabel={t('search.any')}
      />
      <RangeSlider
        legend={t('search.displacement')}
        min={displacement.min}
        max={displacement.max}
        step={displacement.step}
        low={state.minDisplacement}
        high={state.maxDisplacement}
        onChange={(low, high) => onChange({ minDisplacement: low, maxDisplacement: high })}
        format={(value) => t('specs.value.cc', { value: format.number(value) })}
        formatField={format.number}
        lowLabel={t('search.min')}
        highLabel={t('search.max')}
        anyLabel={t('search.any')}
      />

      <MultiChips
        legend={t('search.bodyType')}
        options={(state.category === null ? BODY_TYPES : bodyTypesFor(state.category)).map((value) => ({
          value,
          label: t('specs.bodyType.' + value),
          icon: <BodyTypeIcon value={value} size={22} />,
          count: countOf(counts.bodyTypes, value),
        }))}
        selected={state.bodyTypes}
        onToggle={(value) => onChange({ bodyTypes: toggle(state.bodyTypes, value) })}
      />
      <MultiChips
        legend={t('search.drivetrain')}
        options={DRIVETRAINS.map((value) => ({
          value,
          label: t('specs.drivetrain.' + value),
          icon: <DrivetrainIcon value={value} size={22} />,
          count: countOf(counts.drivetrains, value),
        }))}
        selected={state.drivetrains}
        onToggle={(value) => onChange({ drivetrains: toggle(state.drivetrains, value) })}
      />
      <MultiChips
        legend={t('search.fuel')}
        options={FUELS.map((value) => ({ value, label: t('fuel.' + value), count: countOf(counts.fuels, value) }))}
        selected={state.fuels}
        onToggle={(value) => onChange({ fuels: toggle(state.fuels, value) })}
      />
      <MultiChips
        legend={t('search.transmission')}
        options={TRANSMISSIONS.map((value) => ({
          value,
          label: t('transmission.' + value),
          count: countOf(counts.transmissions, value),
        }))}
        selected={state.transmissions}
        onToggle={(value) => onChange({ transmissions: toggle(state.transmissions, value) })}
      />
      <CertificationFilter state={state} facets={facets} onChange={onChange} />

      <details className="m-search-more" open={moreOpen} onToggle={(event) => setMoreOpen(event.currentTarget.open)}>
        <summary className="m-search-more__summary">{t('search.moreFilters')}</summary>
        <div className="m-search-more__body">
          <MultiChips
            legend={t('search.provinces')}
            options={PROVINCES.map((value) => ({
              value,
              label: t('province.' + value),
              count: countOf(counts.provinces, value),
            }))}
            selected={state.provinces}
            onToggle={(value) => onChange({ provinces: toggle(state.provinces, value) })}
          />
          <MultiChips
            legend={t('search.plateDigit')}
            hint={t('search.plateDigitHint')}
            options={PLATE_DIGITS.map((value) => ({
              value: value as number,
              label: String(value),
              count: countOf(counts.plateDigits, String(value)),
            }))}
            selected={state.plateDigits}
            onToggle={(value) => onChange({ plateDigits: toggle(state.plateDigits, value).sort((a, b) => a - b) })}
          />
          <fieldset className="m-choice m-search-group">
            <legend className="m-choice__legend">{t('search.colors')}</legend>
            <div className="m-swatches">
              {EXTERIOR_COLORS.map((value) => {
                const on = state.exteriorColors.includes(value);
                const count = countOf(counts.exteriorColors, value);
                const empty = !on && count === 0;
                return (
                  <button
                    key={value}
                    type="button"
                    className={'m-swatch' + (on ? ' m-swatch--on' : '') + (empty ? ' m-search-empty' : '')}
                    aria-pressed={on}
                    disabled={empty}
                    onClick={() => onChange({ exteriorColors: toggle(state.exteriorColors, value) })}
                  >
                    <span className="m-swatch__color" style={{ background: EXTERIOR_COLOR_SWATCHES[value] }} aria-hidden="true" />
                    <span className="m-swatch__label">{t('specs.exteriorColor.' + value)}</span>
                    {count !== null ? <span className="m-visually-hidden">{t('search.optionCount', { count })}</span> : null}
                  </button>
                );
              })}
            </div>
          </fieldset>
          <fieldset className="m-choice m-search-group">
            <legend className="m-choice__legend">{t('search.seats')}</legend>
            <div className="m-choice__list m-choice__list--compact">
              {SEAT_OPTIONS.map((value) => {
                const on = state.minSeats === value;
                return (
                  <button
                    key={value}
                    type="button"
                    className={on ? 'm-chip m-chip--on' : 'm-chip'}
                    aria-pressed={on}
                    onClick={() => onChange({ minSeats: on ? null : value })}
                  >
                    <span className="m-chip__label">{t('search.seatsOption', { value })}</span>
                  </button>
                );
              })}
            </div>
          </fieldset>
          <MultiChips
            legend={t('search.condition')}
            hint={t('declaredStatus.declaredBySeller')}
            options={VEHICLE_CONDITIONS.map((value) => ({
              value,
              label: t('condition.' + value),
              count: countOf(counts.conditions, value),
            }))}
            selected={state.conditions}
            onToggle={(value) => onChange({ conditions: toggle(state.conditions, value) })}
          />
          <FeatureFilter state={state} onChange={onChange} />

          <fieldset className="m-search-group">
            <legend className="m-choice__legend">{t('search.saleTerms')}</legend>
            <ul className="m-search-checklist">
              {FLAG_KEYS.map((key) => {
                const count = flagCount(key);
                const on = state[key];
                const empty = !on && count === 0;
                const inputId = 'search-flag-' + key;
                return (
                  <li key={key}>
                    <input
                      id={inputId}
                      type="checkbox"
                      className="m-search-checklist__input"
                      checked={on}
                      disabled={empty}
                      onChange={() => onChange(flagPatch(key, !on))}
                    />
                    <label htmlFor={inputId} className={'m-search-checklist__label' + (empty ? ' m-search-empty' : '')}>
                      <span>{t('search.flags.' + key)}</span>
                      {count !== null ? (
                        <>
                          <span className="m-search-count" aria-hidden="true">
                            {count}
                          </span>
                          <span className="m-visually-hidden">{t('search.optionCount', { count })}</span>
                        </>
                      ) : null}
                    </label>
                  </li>
                );
              })}
            </ul>
          </fieldset>

          <MultiChips
            legend={t('search.usage')}
            options={VEHICLE_USAGES.map((value) => ({
              value,
              label: t('specs.usage.' + value),
              icon: <UsageIcon value={value} size={22} />,
              count: countOf(counts.usages, value),
            }))}
            selected={state.usages}
            onToggle={(value) => onChange({ usages: toggle(state.usages, value) })}
          />
          {commercialOpen ? (
            <fieldset className="m-search-group m-search-commercial">
              <legend className="m-choice__legend">{t('search.commercial')}</legend>
              <MultiChips
                legend={t('search.cargoBodyType')}
                options={CARGO_BODY_TYPES.map((value) => ({
                  value,
                  label: t('specs.cargoBodyType.' + value),
                  icon: <CargoBodyIcon value={value} size={22} />,
                  count: countOf(counts.cargoBodyTypes, value),
                }))}
                selected={state.cargoBodyTypes}
                onToggle={(value) => onChange({ cargoBodyTypes: toggle(state.cargoBodyTypes, value) })}
              />
              <MinimumField
                label={t('search.minCargoCapacity')}
                value={state.minCargoCapacityKg}
                onChange={(value) => onChange({ minCargoCapacityKg: value })}
              />
            </fieldset>
          ) : (
            <p className="m-field__hint">{t('search.commercialHint')}</p>
          )}
        </div>
      </details>
    </div>
  );
}

/** Campo numerico de un minimo; se aplica al salir del campo o con Enter. */
function MinimumField({
  label,
  value,
  onChange,
}: {
  label: string;
  value: number | null;
  onChange: (value: number | null) => void;
}) {
  const id = useId();
  const [text, setText] = useState(value === null ? '' : String(value));
  const [lastValue, setLastValue] = useState(value);
  if (lastValue !== value) {
    setLastValue(value);
    setText(value === null ? '' : String(value));
  }
  const commit = () => {
    const trimmed = text.trim();
    if (trimmed === '') {
      onChange(null);
      return;
    }
    for (const char of trimmed) {
      if (char < '0' || char > '9') return;
    }
    onChange(Number(trimmed));
  };
  return (
    <div className="m-field">
      <label className="m-field__label" htmlFor={id}>
        {label}
      </label>
      <input
        id={id}
        className="m-input"
        inputMode="numeric"
        autoComplete="off"
        value={text}
        onChange={(event) => setText(event.target.value)}
        onBlur={commit}
        onKeyDown={(event) => {
          if (event.key === 'Enter') {
            event.preventDefault();
            commit();
          }
        }}
      />
    </div>
  );
}
