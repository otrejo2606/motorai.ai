import {
  BODY_TYPES,
  CARGO_BODY_TYPES,
  CERTIFICATION_LEVELS,
  CURRENCIES,
  DRIVETRAINS,
  EXTERIOR_COLORS,
  FUELS,
  LISTING_SORTS,
  PROVINCES,
  TRANSMISSIONS,
  VEHICLE_CONDITIONS,
  VEHICLE_USAGES,
  catalogSlug,
  isVehicleFeature,
  makeOfCode,
  type BodyType,
  type CargoBodyType,
  type CertificationLevel,
  type Currency,
  type Drivetrain,
  type ExteriorColor,
  type Fuel,
  type ListingSearchParams,
  type ListingSort,
  type Province,
  type Transmission,
  type VehicleCondition,
  type VehicleFeature,
  type VehicleUsage,
  SELLER_KINDS,
  VEHICLE_FAMILIES,
  VEHICLE_STOCKS,
  type SellerKind,
  type VehicleFamily,
  type VehicleStock,
} from '@motoria/api';

// Estado de la busqueda publica (add-busqueda-dinamica, design D9). Todo vive en la URL con los mismos nombres que los
// parametros de GET /listings (listas como parametro repetido), asi un enlace copiado reproduce la busqueda exacta y
// el boton Atras del navegador deshace el ultimo cambio. La URL se lee con tolerancia: un valor desconocido se ignora
// en lugar de romper la pagina.

/** Limites de las listas, iguales a los del backend (ListingSearchParser). */
export const SEARCH_LIMITS = { brands: 20, models: 40, features: 30, catalog: 20, text: 80 } as const;

export interface SearchState {
  /**
   * Parametros anteriores al catalogo (brand y "Marca:Modelo"). parseSearch los convierte a codigos (add-catalogo-
   * vehiculos), asi los enlaces viejos siguen funcionando; quedan vacios en el estado.
   */
  brands: string[];
  models: string[];
  /** Codigos de marca del catalogo (parametro make). */
  makes: string[];
  /** Codigos de modelo MARCA.MODELO (parametro modelCode). */
  catalogModels: string[];
  /** Codigos de version (parametro version). */
  versions: string[];
  provinces: Province[];
  fuels: Fuel[];
  transmissions: Transmission[];
  drivetrains: Drivetrain[];
  bodyTypes: BodyType[];
  usages: VehicleUsage[];
  cargoBodyTypes: CargoBodyType[];
  exteriorColors: ExteriorColor[];
  conditions: VehicleCondition[];
  plateDigits: number[];
  features: VehicleFeature[];
  currency: Currency;
  minPrice: number | null;
  maxPrice: number | null;
  yearFrom: number | null;
  yearTo: number | null;
  minMileage: number | null;
  maxMileage: number | null;
  minDisplacement: number | null;
  maxDisplacement: number | null;
  minSeats: number | null;
  minCargoCapacityKg: number | null;
  taxPaid: boolean;
  inspectionCurrent: boolean;
  singleOwner: boolean;
  acceptsTradeIn: boolean;
  negotiable: boolean;
  certified: boolean;
  notarialTransfer: boolean;
  /**
   * Nivel minimo de un certificado de inspeccion vigente (add-inspeccion-ia-certificacion); null = cualquiera. No es la
   * bandera certified (registro verificado).
   */
  certification: CertificationLevel | null;
  /**
   * Seccion del catalogo: carros (CAR, TRUCK y VAN), motos, cuadraciclos (add-motos-cuadraciclos) o casas rodantes
   * (add-casas-rodantes); null = todo.
   * Es una pestaña, no un filtro: no cuenta en «Filtros (n)» y la limpieza de filtros la conserva.
   */
  category: VehicleFamily | null;
  /** Atajos (add-atajos-agencia-premium): marcas de gama alta, quién vende y nuevo / usado. */
  premium: boolean;
  sellerKind: SellerKind | null;
  stock: VehicleStock | null;
  q: string;
  /**
   * add-ubicacion-cercania: codigo del canton o distrito de referencia (parametro near) para «Más cercanos» y «A menos
   * de N km». La URL lleva el codigo, nunca coordenadas; la API recibe el punto de referencia de ese lugar.
   */
  near: string | null;
  /** «A menos de N km» (10, 25, 50 o 100); solo con near. */
  radiusKm: number | null;
  sort: ListingSort;
  page: number;
}

/** Radios del filtro de distancia (SearchOrigin.RADII_KM del backend). */
export const RADII_KM = [10, 25, 50, 100] as const;

export type ListKey =
  | 'brands'
  | 'models'
  | 'makes'
  | 'catalogModels'
  | 'versions'
  | 'provinces'
  | 'fuels'
  | 'transmissions'
  | 'drivetrains'
  | 'bodyTypes'
  | 'usages'
  | 'cargoBodyTypes'
  | 'exteriorColors'
  | 'conditions'
  | 'plateDigits'
  | 'features';

export type FlagKey =
  | 'taxPaid'
  | 'inspectionCurrent'
  | 'singleOwner'
  | 'acceptsTradeIn'
  | 'negotiable'
  | 'certified'
  | 'notarialTransfer';
export const FLAG_KEYS: readonly FlagKey[] = [
  'taxPaid',
  'inspectionCurrent',
  'singleOwner',
  'acceptsTradeIn',
  'negotiable',
  'certified',
  'notarialTransfer',
];

export type NumberKey =
  | 'minPrice'
  | 'maxPrice'
  | 'yearFrom'
  | 'yearTo'
  | 'minMileage'
  | 'maxMileage'
  | 'minDisplacement'
  | 'maxDisplacement'
  | 'minSeats'
  | 'minCargoCapacityKg';
const NUMBER_KEYS: readonly NumberKey[] = [
  'minPrice',
  'maxPrice',
  'yearFrom',
  'yearTo',
  'minMileage',
  'maxMileage',
  'minDisplacement',
  'maxDisplacement',
  'minSeats',
  'minCargoCapacityKg',
];

/** Parametro de la URL y de la API de cada lista. */
export const LIST_PARAMS: Record<ListKey, string> = {
  brands: 'brand',
  models: 'model',
  makes: 'make',
  catalogModels: 'modelCode',
  versions: 'version',
  provinces: 'province',
  fuels: 'fuel',
  transmissions: 'transmission',
  drivetrains: 'drivetrain',
  bodyTypes: 'bodyType',
  usages: 'usage',
  cargoBodyTypes: 'cargoBodyType',
  exteriorColors: 'exteriorColor',
  conditions: 'condition',
  plateDigits: 'plateLastDigit',
  features: 'feature',
};

/**
 * Nombres de parametro que entiende parseSearch: las listas, los rangos, los indicadores y el resto de campos. Sirve
 * para reconocer los enlaces antiguos de la busqueda (cuando vivia en «/») sin confundirlos con parametros de campana
 * (utm_*, fbclid, gclid, ref...).
 */
export const SEARCH_PARAM_NAMES: ReadonlySet<string> = new Set<string>([
  ...Object.values(LIST_PARAMS),
  ...NUMBER_KEYS,
  ...FLAG_KEYS,
  'currency',
  'certification',
  'category',
  'premium',
  'sellerKind',
  'stock',
  'q',
  'near',
  'radiusKm',
  'sort',
  'page',
]);

/** Verdadero si la URL trae al menos un parametro de busqueda con valor; los demas parametros se ignoran. */
export function hasSearchParams(params: URLSearchParams): boolean {
  for (const [name, value] of params) {
    if (SEARCH_PARAM_NAMES.has(name) && value.trim() !== '') return true;
  }
  return false;
}

export function emptySearch(currency: Currency): SearchState {
  return {
    brands: [],
    models: [],
    makes: [],
    catalogModels: [],
    versions: [],
    provinces: [],
    fuels: [],
    transmissions: [],
    drivetrains: [],
    bodyTypes: [],
    usages: [],
    cargoBodyTypes: [],
    exteriorColors: [],
    conditions: [],
    plateDigits: [],
    features: [],
    currency,
    minPrice: null,
    maxPrice: null,
    yearFrom: null,
    yearTo: null,
    minMileage: null,
    maxMileage: null,
    minDisplacement: null,
    maxDisplacement: null,
    minSeats: null,
    minCargoCapacityKg: null,
    taxPaid: false,
    inspectionCurrent: false,
    singleOwner: false,
    acceptsTradeIn: false,
    negotiable: false,
    certified: false,
    notarialTransfer: false,
    certification: null,
    category: null,
    premium: false,
    sellerKind: null,
    stock: null,
    q: '',
    near: null,
    radiusKm: null,
    sort: 'RELEVANCE',
    page: 0,
  };
}

function unique<T>(values: readonly T[]): T[] {
  return Array.from(new Set(values));
}

function catalogValues<T extends string>(params: URLSearchParams, name: string, catalog: readonly T[]): T[] {
  const allowed = catalog as readonly string[];
  return unique(params.getAll(name).filter((value) => allowed.includes(value)) as T[]).slice(0, SEARCH_LIMITS.catalog);
}

function names(params: URLSearchParams, name: string, max: number): string[] {
  const seen = new Set<string>();
  const result: string[] = [];
  for (const raw of params.getAll(name)) {
    const value = raw.trim();
    const key = value.toLowerCase();
    if (value === '' || value.length > SEARCH_LIMITS.text || seen.has(key)) continue;
    seen.add(key);
    result.push(value);
  }
  return result.slice(0, max);
}

function wholeNumber(value: string | null): number | null {
  if (value === null || value === '' || value.length > 11) return null;
  for (const char of value) {
    if (char < '0' || char > '9') return null;
  }
  return Number(value);
}

/** Codigo bien formado: mayusculas, digitos y guiones por parte, partes separadas por punto (como el backend). */
export function isCatalogCode(value: string, minDots: number): boolean {
  if (value === '' || value.length > 160) return false;
  const parts = value.split('.');
  if (minDots === 0 ? parts.length !== 1 : parts.length < minDots + 1) return false;
  return parts.every((part) => catalogSlug(part) === part);
}

function codes(params: URLSearchParams, name: string, minDots: number, max: number): string[] {
  return unique(params.getAll(name).filter((value) => isCatalogCode(value, minDots))).slice(0, max);
}

/**
 * Marcas y modelos del catalogo, con los parametros anteriores convertidos a codigo (el slug del texto): el backend
 * compara ese slug con el texto de los anuncios que aun no tienen codigo, asi un enlace viejo da los mismos resultados.
 */
function catalogSelection(params: URLSearchParams): Pick<SearchState, 'makes' | 'catalogModels' | 'versions'> {
  const makes = codes(params, 'make', 0, SEARCH_LIMITS.brands);
  const models = codes(params, 'modelCode', 1, SEARCH_LIMITS.models);
  for (const brand of names(params, 'brand', SEARCH_LIMITS.brands)) {
    const code = catalogSlug(brand);
    if (code !== null && !makes.includes(code)) makes.push(code);
  }
  for (const pair of names(params, 'model', SEARCH_LIMITS.models)) {
    const separator = pair.indexOf(':');
    if (separator <= 0) continue;
    const make = catalogSlug(pair.slice(0, separator));
    const model = catalogSlug(pair.slice(separator + 1));
    if (make !== null && model !== null && !models.includes(make + '.' + model)) models.push(make + '.' + model);
  }
  // Una marca elegida por medio de uno de sus modelos solo coincide con esos modelos (misma regla del backend).
  const modelMakes = new Set(models.map(makeOfCode));
  return {
    makes: makes.filter((make) => !modelMakes.has(make)).slice(0, SEARCH_LIMITS.brands),
    catalogModels: models.slice(0, SEARCH_LIMITS.models),
    versions: codes(params, 'version', 2, SEARCH_LIMITS.models),
  };
}

export function parseSearch(params: URLSearchParams, defaultCurrency: Currency): SearchState {
  const state = emptySearch(defaultCurrency);
  Object.assign(state, catalogSelection(params));
  state.provinces = catalogValues(params, 'province', PROVINCES);
  state.fuels = catalogValues(params, 'fuel', FUELS);
  state.transmissions = catalogValues(params, 'transmission', TRANSMISSIONS);
  state.drivetrains = catalogValues(params, 'drivetrain', DRIVETRAINS);
  state.bodyTypes = catalogValues(params, 'bodyType', BODY_TYPES);
  state.usages = catalogValues(params, 'usage', VEHICLE_USAGES);
  state.cargoBodyTypes = catalogValues(params, 'cargoBodyType', CARGO_BODY_TYPES);
  state.exteriorColors = catalogValues(params, 'exteriorColor', EXTERIOR_COLORS);
  state.conditions = catalogValues(params, 'condition', VEHICLE_CONDITIONS);
  state.plateDigits = unique(
    params
      .getAll('plateLastDigit')
      .map((value) => wholeNumber(value))
      .filter((value): value is number => value !== null && value <= 9),
  ).sort((a, b) => a - b);
  state.features = unique(params.getAll('feature').filter(isVehicleFeature)).slice(0, SEARCH_LIMITS.features);
  const currency = params.get('currency');
  state.currency = currency !== null && (CURRENCIES as readonly string[]).includes(currency) ? (currency as Currency) : defaultCurrency;
  for (const key of NUMBER_KEYS) {
    state[key] = wholeNumber(params.get(key));
  }
  for (const key of FLAG_KEYS) {
    state[key] = params.get(key) === 'true';
  }
  const certification = params.get('certification');
  state.certification =
    certification !== null && (CERTIFICATION_LEVELS as readonly string[]).includes(certification)
      ? (certification as CertificationLevel)
      : null;
  const category = params.get('category');
  state.category =
    category !== null && (VEHICLE_FAMILIES as readonly string[]).includes(category)
      ? (category as VehicleFamily)
      : null;
  state.premium = params.get('premium') === 'true';
  state.sellerKind = oneOf(params.get('sellerKind'), SELLER_KINDS);
  state.stock = oneOf(params.get('stock'), VEHICLE_STOCKS);
  state.q = (params.get('q') ?? '').slice(0, SEARCH_LIMITS.text);
  const near = params.get('near');
  state.near = near !== null && /^[1-7]\d{2}(\d{2})?$/.test(near) ? near : null;
  const radius = wholeNumber(params.get('radiusKm'));
  state.radiusKm = state.near !== null && radius !== null && (RADII_KM as readonly number[]).includes(radius) ? radius : null;
  const sort = params.get('sort');
  state.sort = sort !== null && (LISTING_SORTS as readonly string[]).includes(sort) ? (sort as ListingSort) : 'RELEVANCE';
  state.page = wholeNumber(params.get('page')) ?? 0;
  return fixRanges(state);
}

/** Un rango invertido en una URL escrita a mano se corrige en vez de responder 400. */
function fixRanges(state: SearchState): SearchState {
  const next = { ...state };
  const pairs: [NumberKey, NumberKey][] = [
    ['minPrice', 'maxPrice'],
    ['yearFrom', 'yearTo'],
    ['minMileage', 'maxMileage'],
    ['minDisplacement', 'maxDisplacement'],
  ];
  for (const [low, high] of pairs) {
    const a = next[low];
    const b = next[high];
    if (a !== null && b !== null && a > b) {
      next[low] = b;
      next[high] = a;
    }
  }
  return next;
}

/** URL con los mismos parametros que la API; se omiten los valores por defecto para que el enlace sea corto. */
export function serializeSearch(state: SearchState, defaultCurrency: Currency): URLSearchParams {
  const params = new URLSearchParams();
  if (state.category !== null) params.set('category', state.category);
  if (state.q.trim() !== '') params.set('q', state.q.trim());
  for (const key of Object.keys(LIST_PARAMS) as ListKey[]) {
    for (const value of state[key]) {
      params.append(LIST_PARAMS[key], String(value));
    }
  }
  const hasPrice = state.minPrice !== null || state.maxPrice !== null;
  if (state.currency !== defaultCurrency || hasPrice) params.set('currency', state.currency);
  for (const key of NUMBER_KEYS) {
    const value = state[key];
    if (value !== null) params.set(key, String(value));
  }
  for (const key of FLAG_KEYS) {
    if (state[key]) params.set(key, 'true');
  }
  if (state.certification !== null) params.set('certification', state.certification);
  if (state.premium) params.set('premium', 'true');
  if (state.sellerKind !== null) params.set('sellerKind', state.sellerKind);
  if (state.stock !== null) params.set('stock', state.stock);
  if (state.near !== null && (state.sort === 'DISTANCE' || state.radiusKm !== null)) {
    params.set('near', state.near);
    if (state.radiusKm !== null) params.set('radiusKm', String(state.radiusKm));
  }
  if (state.sort !== 'RELEVANCE') params.set('sort', state.sort);
  if (state.page > 0) params.set('page', String(state.page));
  return params;
}

/** Un valor de la lista o null (un valor escrito a mano que no existe se ignora). */
function oneOf<T extends string>(value: string | null, values: readonly T[]): T | null {
  return value !== null && (values as readonly string[]).includes(value) ? (value as T) : null;
}

function list<T>(values: readonly T[]): T[] | undefined {
  return values.length > 0 ? [...values] : undefined;
}

function numberOrUndefined(value: number | null): number | undefined {
  return value === null ? undefined : value;
}

function flagOrUndefined(value: boolean): boolean | undefined {
  return value ? true : undefined;
}

/** Punto de referencia del lugar near (add-ubicacion-cercania). */
export interface SearchOriginPoint {
  latitude: number;
  longitude: number;
}

/** Redondeo a ~1 km (2 decimales) antes de enviar el punto a la API. */
function coarse(value: number): number {
  return Math.round(value * 100) / 100;
}

/**
 * Parametros de GET /listings y GET /listings/facets. {@code origin} es el punto de referencia del lugar near: solo se
 * envia (redondeado a ~1 km) cuando el orden es «Más cercanos» o hay radio.
 */
export function toQuery(state: SearchState, pageSize: number, origin?: SearchOriginPoint | null): ListingSearchParams {
  const nearby = Boolean(origin) && state.near !== null && (state.sort === 'DISTANCE' || state.radiusKm !== null);
  return {
    brand: list(state.brands),
    model: list(state.models),
    make: list(state.makes),
    modelCode: list(state.catalogModels),
    version: list(state.versions),
    province: list(state.provinces),
    fuel: list(state.fuels),
    transmission: list(state.transmissions),
    drivetrain: list(state.drivetrains),
    bodyType: list(state.bodyTypes),
    usage: list(state.usages),
    cargoBodyType: list(state.cargoBodyTypes),
    exteriorColor: list(state.exteriorColors),
    condition: list(state.conditions),
    plateLastDigit: list(state.plateDigits),
    feature: list(state.features),
    currency: state.currency,
    minPrice: numberOrUndefined(state.minPrice),
    maxPrice: numberOrUndefined(state.maxPrice),
    yearFrom: numberOrUndefined(state.yearFrom),
    yearTo: numberOrUndefined(state.yearTo),
    minMileage: numberOrUndefined(state.minMileage),
    maxMileage: numberOrUndefined(state.maxMileage),
    minDisplacement: numberOrUndefined(state.minDisplacement),
    maxDisplacement: numberOrUndefined(state.maxDisplacement),
    minSeats: numberOrUndefined(state.minSeats),
    minCargoCapacityKg: numberOrUndefined(state.minCargoCapacityKg),
    taxPaid: flagOrUndefined(state.taxPaid),
    inspectionCurrent: flagOrUndefined(state.inspectionCurrent),
    singleOwner: flagOrUndefined(state.singleOwner),
    acceptsTradeIn: flagOrUndefined(state.acceptsTradeIn),
    negotiable: flagOrUndefined(state.negotiable),
    certified: flagOrUndefined(state.certified),
    notarialTransfer: flagOrUndefined(state.notarialTransfer),
    certification: state.certification ?? undefined,
    category: state.category === null ? undefined : [state.category],
    premium: state.premium ? true : undefined,
    sellerKind: state.sellerKind ?? undefined,
    stock: state.stock ?? undefined,
    q: state.q.trim() === '' ? undefined : state.q.trim(),
    nearLat: nearby && origin ? coarse(origin.latitude) : undefined,
    nearLng: nearby && origin ? coarse(origin.longitude) : undefined,
    radiusKm: nearby && state.radiusKm !== null ? state.radiusKm : undefined,
    // Sin punto no hay distancia: el backend usaria la relevancia; se pide igual para no duplicar la cache.
    sort: state.sort === 'DISTANCE' && !nearby ? 'RELEVANCE' : state.sort,
    page: state.page,
    size: pageSize,
  };
}

/** Quita o agrega un valor de una lista (sin repetir). */
export function toggle<T>(values: readonly T[], value: T): T[] {
  return values.includes(value) ? values.filter((item) => item !== value) : [...values, value];
}

/** Marca elegida, sin importar mayusculas (el backend compara en minusculas). */
export function sameName(a: string, b: string): boolean {
  return a.toLowerCase() === b.toLowerCase();
}

/** Marca de un valor "Marca:Modelo". */
export function brandOfModel(value: string): string {
  const separator = value.indexOf(':');
  return separator > 0 ? value.slice(0, separator) : '';
}

/** Cantidad de filtros activos, para el boton «Filtros (n)» del movil (el texto libre y el orden no cuentan). */
export function activeFilterCount(state: SearchState): number {
  let count = 0;
  for (const key of Object.keys(LIST_PARAMS) as ListKey[]) {
    count += state[key].length;
  }
  if (state.minPrice !== null || state.maxPrice !== null) count += 1;
  if (state.yearFrom !== null || state.yearTo !== null) count += 1;
  if (state.minMileage !== null || state.maxMileage !== null) count += 1;
  if (state.minDisplacement !== null || state.maxDisplacement !== null) count += 1;
  if (state.minSeats !== null) count += 1;
  if (state.minCargoCapacityKg !== null) count += 1;
  for (const key of FLAG_KEYS) {
    if (state[key]) count += 1;
  }
  if (state.certification !== null) count += 1;
  if (state.premium) count += 1;
  if (state.sellerKind !== null) count += 1;
  if (state.stock !== null) count += 1;
  if (state.radiusKm !== null) count += 1;
  return count;
}

/** Busqueda limpia que conserva el texto libre, la moneda y el orden. */
export function clearFilters(state: SearchState): SearchState {
  return {
    ...emptySearch(state.currency),
    q: state.q,
    sort: state.sort,
    category: state.category,
    near: state.near,
  };
}
