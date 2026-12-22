import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import { DEFAULT_PAGE_SIZE, queryKeys } from './hooks';
import type { ListingDetail, Page, Uuid } from './types';

// Catalogo de marcas, modelos y versiones (add-catalogo-vehiculos). Los mismos codigos que OMNIA: el nombre de una
// marca o modelo nunca se traduce; los tipos, estados, niveles y fuentes si (catalog.* en i18n).

export const CATALOG_VEHICLE_TYPES = ['AUTOMOVIL', 'MOTOCICLETA', 'CAMION', 'AUTOBUS', 'ESPECIAL'] as const;
export type CatalogVehicleType = (typeof CATALOG_VEHICLE_TYPES)[number];

export const CATALOG_SOURCES = ['NHTSA_VPIC', 'MOTORIA'] as const;
export type CatalogSource = (typeof CATALOG_SOURCES)[number];

export const CATALOG_PENDING_LEVELS = ['MAKE', 'MODEL', 'VERSION'] as const;
export type CatalogPendingLevel = (typeof CATALOG_PENDING_LEVELS)[number];

export const CATALOG_PENDING_STATUSES = ['PENDING', 'APPROVED', 'MAPPED', 'REJECTED'] as const;
export type CatalogPendingStatus = (typeof CATALOG_PENDING_STATUSES)[number];

export const CATALOG_PENDING_ORIGINS = ['REGISTRY', 'SELLER'] as const;
export type CatalogPendingOrigin = (typeof CATALOG_PENDING_ORIGINS)[number];

/** Decisiones del ADMIN sobre un nombre pendiente. */
export const CATALOG_DECISIONS = ['APPROVED', 'MAPPED', 'REJECTED'] as const;
export type CatalogDecision = (typeof CATALOG_DECISIONS)[number];

export const CATALOG_FUEL_TYPES = [
  'GASOLINA',
  'DIESEL',
  'ELECTRICO',
  'HIBRIDO',
  'HIBRIDO_PHEV',
  'GLP',
  'GNC',
  'HIDROGENO',
  'OTRO',
] as const;
export type CatalogFuelType = (typeof CATALOG_FUEL_TYPES)[number];

export const CATALOG_DRIVE_TYPES = ['4X2', '4X4', 'AWD', 'FWD', 'RWD'] as const;
export type CatalogDriveType = (typeof CATALOG_DRIVE_TYPES)[number];

export const CATALOG_TRANSMISSIONS = ['MANUAL', 'AUTOMATICA', 'CVT', 'DCT'] as const;
export type CatalogTransmission = (typeof CATALOG_TRANSMISSIONS)[number];

/** Codigos del informe de importacion CSV (CatalogCsvImportService). */
export const CATALOG_IMPORT_ERROR_CODES = ['FORMAT', 'INVALID', 'MODEL_NOT_FOUND', 'DUPLICATE_IN_FILE'] as const;
export type CatalogImportErrorCode = (typeof CATALOG_IMPORT_ERROR_CODES)[number];

/** Encabezado del CSV de versiones (CatalogCsvImportService.HEADER). */
export const CATALOG_CSV_HEADER =
  'model_code,name,year_from,year_to,body_type,fuel_type,displacement_cc,drive_type,transmission,doors';

export interface CatalogMake {
  code: string;
  name: string;
  manufacturerCode: string | null;
  vehicleTypes: CatalogVehicleType[];
  source: CatalogSource;
  active: boolean;
  /**
   * add-logos-marcas: URL publica del logo. Las lecturas publicas la traen solo si el logo esta activo; la lista del
   * ADMIN la trae siempre que haya archivo.
   */
  logoUrl?: string | null;
  logoType?: CatalogLogoType | null;
  /** Solo en la lista del ADMIN: si el portal muestra el logo. */
  logoEnabled?: boolean | null;
}

/** add-logos-marcas: formatos aceptados para el logo de una marca (CatalogMakeLogoService). */
export const CATALOG_LOGO_TYPES = ['SVG', 'PNG', 'WEBP'] as const;
export type CatalogLogoType = (typeof CATALOG_LOGO_TYPES)[number];
/** Tamano maximo del archivo del logo (MakeLogoFiles.MAX_BYTES). */
export const CATALOG_LOGO_MAX_BYTES = 200 * 1024;
export const CATALOG_LOGO_ACCEPT = 'image/svg+xml,image/png,image/webp,.svg,.png,.webp';

export interface CatalogModel {
  code: string;
  makeCode: string;
  name: string;
  vehicleType: CatalogVehicleType | null;
  source: CatalogSource;
  active: boolean;
}

export interface CatalogVersion {
  code: string;
  modelCode: string;
  name: string;
  yearFrom: number;
  yearTo: number | null;
  bodyType: string | null;
  fuelType: string | null;
  displacementCc: number | null;
  driveType: string | null;
  transmission: string | null;
  doors: number | null;
  source: CatalogSource;
  active: boolean;
}

/** Lo que dice el VIN (o sus 3 primeros caracteres) de la marca; nunca bloquea. */
export interface VinSuggestion {
  vin: string;
  valid: boolean;
  checkDigitOk: boolean | null;
  region: string | null;
  wmi: string | null;
  manufacturerCode: string | null;
  manufacturerName: string | null;
  /** País del fabricante tal como lo publica vPIC (texto en inglés). */
  countryName: string | null;
  /** País del WMI según ISO 3780, en código ISO 3166-1 alfa-2; null si el rango no está asignado con certeza. */
  countryCode: string | null;
  vehicleType: CatalogVehicleType | null;
  makes: CatalogMake[];
  /** null cuando no hay con que comparar. */
  makeConsistent: boolean | null;
}

export interface CatalogPending {
  id: Uuid;
  level: CatalogPendingLevel;
  proposedCode: string;
  parentCode: string | null;
  rawText: string;
  modelYear: number | null;
  origin: CatalogPendingOrigin;
  suggestedCode: string | null;
  status: CatalogPendingStatus;
  resolvedCode: string | null;
  decidedBy: string | null;
  decidedAt: string | null;
  decisionNote: string | null;
  /** Anuncios que usan el nombre. */
  listingCount: number;
  createdAt: string;
}

export interface CatalogImportError {
  line: number;
  field: string | null;
  code: CatalogImportErrorCode;
  message: string;
}

export interface CatalogImportReport {
  dryRun: boolean;
  rows: number;
  created: number;
  skipped: number;
  errors: CatalogImportError[];
}

export interface CreateCatalogMakeRequest {
  name: string;
  vehicleTypes: CatalogVehicleType[];
}

export interface CreateCatalogModelRequest {
  makeCode: string;
  name: string;
  vehicleType: CatalogVehicleType;
}

export interface CreateCatalogVersionRequest {
  modelCode: string;
  name: string;
  yearFrom: number;
  yearTo?: number;
  bodyType?: string;
  fuelType?: string;
  displacementCc?: number;
  driveType?: string;
  transmission?: string;
  doors?: number;
}

export interface DecideCatalogPendingRequest {
  decision: CatalogDecision;
  /** MAPPED: codigo existente; APPROVED: codigo opcional (se calcula del nombre). */
  code?: string;
  name?: string;
  vehicleType?: CatalogVehicleType;
  yearFrom?: number;
  note?: string;
}

/** Eleccion del vendedor en el portal de venta (PUT /listings/{id}/catalog). */
export interface ListingCatalogRequest {
  makeCode?: string;
  modelCode?: string;
  versionCode?: string;
  makeText?: string;
  modelText?: string;
  versionText?: string;
}

export type CatalogLevel = 'makes' | 'models' | 'versions';

// ---------- Codigos (identicos a VehicleCatalogCodes de OMNIA y Motoria) ----------

const SPECIAL_LETTERS: Record<string, string> = {
  [String.fromCharCode(0xdf)]: 'SS',
  [String.fromCharCode(0xc6)]: 'AE',
  [String.fromCharCode(0xe6)]: 'AE',
  [String.fromCharCode(0x141)]: 'L',
  [String.fromCharCode(0x142)]: 'L',
  [String.fromCharCode(0xd8)]: 'O',
  [String.fromCharCode(0xf8)]: 'O',
};

function isCombiningMark(code: number): boolean {
  return (code >= 0x300 && code <= 0x36f) || (code >= 0x1ab0 && code <= 0x1aff) || (code >= 0x1dc0 && code <= 0x1dff);
}

/**
 * Codigo de un nombre: mayusculas, sin acentos, cada tramo de otros caracteres se vuelve un guion, sin guiones en los
 * extremos; null si no queda ninguna letra ni digito. La misma regla que VehicleCatalogCodes.slug.
 */
export function catalogSlug(name: string | null | undefined): string | null {
  if (name === null || name === undefined) return null;
  let pre = '';
  for (const char of name) {
    pre += SPECIAL_LETTERS[char] ?? char;
  }
  const normalized = pre.normalize('NFD').toUpperCase();
  let result = '';
  let separator = false;
  for (const char of normalized) {
    const code = char.charCodeAt(0);
    if (isCombiningMark(code)) continue;
    const useful = (char >= 'A' && char <= 'Z') || (char >= '0' && char <= '9');
    if (useful) {
      if (separator && result.length > 0) result += '-';
      result += char;
      separator = false;
    } else {
      separator = true;
    }
  }
  return result.length === 0 ? null : result;
}

/** Codigo de un modelo: MARCA.MODELO. */
export function catalogModelCode(makeCode: string, modelName: string): string | null {
  const model = catalogSlug(modelName);
  return makeCode === '' || model === null ? null : makeCode + '.' + model;
}

/** Marca de un codigo de modelo o version (la parte antes del primer punto). */
export function makeOfCode(code: string): string {
  const dot = code.indexOf('.');
  return dot < 0 ? code : code.slice(0, dot);
}

/** Modelo de un codigo de version (MARCA.MODELO). */
export function modelOfVersionCode(code: string): string {
  const parts = code.split('.');
  return parts.length >= 2 ? parts[0] + '.' + parts[1] : code;
}

// ---------- Publico: listas dependientes (en cache del backend) ----------

const catalogKeys = {
  makes: () => ['catalog', 'makes'] as const,
  models: (makeCode: string) => ['catalog', 'models', makeCode] as const,
  versions: (modelCode: string, year: number | null) => ['catalog', 'versions', modelCode, year] as const,
  vin: (vin: string, make: string) => ['catalog', 'vin', vin, make] as const,
  admin: (level: CatalogLevel, parent: string, activeOnly: boolean) =>
    ['admin', 'catalog', level, parent, activeOnly] as const,
  pending: (status: string, page: number) => ['admin', 'catalog', 'pending', status, page] as const,
  pendingListings: (id: Uuid) => ['admin', 'catalog', 'pending-listings', id] as const,
};

const CATALOG_STALE_TIME = 10 * 60_000;

export function useCatalogMakes() {
  const client = useApiClient();
  return useQuery({
    queryKey: catalogKeys.makes(),
    queryFn: () => client.get<CatalogMake[]>('/catalog/makes'),
    staleTime: CATALOG_STALE_TIME,
  });
}

export function useCatalogModels(makeCode: string | null | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: catalogKeys.models(makeCode ?? ''),
    queryFn: () => client.get<CatalogModel[]>('/catalog/makes/' + seg(makeCode ?? '') + '/models'),
    enabled: Boolean(makeCode),
    staleTime: CATALOG_STALE_TIME,
  });
}

/** Versiones del modelo; con year, solo las vendidas ese anio. */
export function useCatalogVersions(modelCode: string | null | undefined, year: number | null | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: catalogKeys.versions(modelCode ?? '', year ?? null),
    queryFn: () =>
      client.get<CatalogVersion[]>('/catalog/models/' + seg(modelCode ?? '') + '/versions', {
        year: year ?? undefined,
      }),
    enabled: Boolean(modelCode),
    staleTime: CATALOG_STALE_TIME,
  });
}

/**
 * Clave WMI del VIN: posiciones 1 a 3, mas 12 a 14 cuando la tercera es 9 (fabricante de bajo volumen). Es lo unico
 * que se envia al servidor: el VIN completo no viaja en la URL ni queda en los logs del gateway (Ley 8968, ISO A.8.11).
 */
export function wmiKey(vin: string | null | undefined): string {
  const value = (vin ?? '').toUpperCase().replace(/[\s-]/g, '');
  if (value.length < 3) return '';
  const three = value.slice(0, 3);
  return value.length >= 14 && value[2] === '9' ? three + value.slice(11, 14) : three;
}

/** Sugerencia de marca a partir del WMI del VIN; solo cuando hay al menos 3 caracteres. */
export function useVinSuggestion(vin: string | null | undefined, makeCode: string | null | undefined) {
  const client = useApiClient();
  const value = wmiKey(vin);
  return useQuery({
    queryKey: catalogKeys.vin(value, makeCode ?? ''),
    queryFn: () => client.get<VinSuggestion>('/catalog/vin/' + seg(value), { make: makeCode ?? undefined }),
    enabled: value.length >= 3,
    staleTime: CATALOG_STALE_TIME,
    retry: false,
  });
}

/** El vendedor elige marca, modelo y version, o deja el texto de lo que no esta en las listas. */
export function useSaveListingCatalog() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ listingId, body }: { listingId: Uuid; body: ListingCatalogRequest }) =>
      client.put<ListingDetail>('/listings/' + seg(listingId) + '/catalog', body),
    onSuccess: (listing) => {
      if (listing && listing.id) {
        queryClient.setQueryData(queryKeys.listing(listing.id), listing);
      }
    },
  });
}

// ---------- ADMIN: mantenimiento y bandeja de pendientes ----------

export function useAdminCatalogMakes(activeOnly: boolean) {
  const client = useApiClient();
  return useQuery({
    queryKey: catalogKeys.admin('makes', '', activeOnly),
    queryFn: () => client.get<CatalogMake[]>('/admin/catalog/makes', { activeOnly }),
  });
}

export function useAdminCatalogModels(makeCode: string | null, activeOnly: boolean) {
  const client = useApiClient();
  return useQuery({
    queryKey: catalogKeys.admin('models', makeCode ?? '', activeOnly),
    queryFn: () => client.get<CatalogModel[]>('/admin/catalog/makes/' + seg(makeCode ?? '') + '/models', { activeOnly }),
    enabled: Boolean(makeCode),
  });
}

export function useAdminCatalogVersions(modelCode: string | null, activeOnly: boolean) {
  const client = useApiClient();
  return useQuery({
    queryKey: catalogKeys.admin('versions', modelCode ?? '', activeOnly),
    queryFn: () =>
      client.get<CatalogVersion[]>('/admin/catalog/models/' + seg(modelCode ?? '') + '/versions', { activeOnly }),
    enabled: Boolean(modelCode),
  });
}

function useInvalidateCatalog() {
  const queryClient = useQueryClient();
  return () => {
    void queryClient.invalidateQueries({ queryKey: ['admin', 'catalog'] });
    void queryClient.invalidateQueries({ queryKey: ['catalog'] });
  };
}

export function useCreateCatalogMake() {
  const client = useApiClient();
  const invalidate = useInvalidateCatalog();
  return useMutation({
    mutationFn: (body: CreateCatalogMakeRequest) => client.post<CatalogMake>('/admin/catalog/makes', body),
    onSuccess: invalidate,
  });
}

export function useCreateCatalogModel() {
  const client = useApiClient();
  const invalidate = useInvalidateCatalog();
  return useMutation({
    mutationFn: (body: CreateCatalogModelRequest) => client.post<CatalogModel>('/admin/catalog/models', body),
    onSuccess: invalidate,
  });
}

export function useCreateCatalogVersion() {
  const client = useApiClient();
  const invalidate = useInvalidateCatalog();
  return useMutation({
    mutationFn: (body: CreateCatalogVersionRequest) => client.post<CatalogVersion>('/admin/catalog/versions', body),
    onSuccess: invalidate,
  });
}

/** Cambia el nombre sin cambiar el codigo. */
export function useRenameCatalogEntry() {
  const client = useApiClient();
  const invalidate = useInvalidateCatalog();
  return useMutation({
    mutationFn: ({ level, code, name }: { level: CatalogLevel; code: string; name: string }) =>
      client.put<unknown>('/admin/catalog/' + level + '/' + seg(code) + '/name', { name }),
    onSuccess: invalidate,
  });
}

/** Desactiva o reactiva: nada se borra del catalogo. */
export function useSetCatalogEntryActive() {
  const client = useApiClient();
  const invalidate = useInvalidateCatalog();
  return useMutation({
    mutationFn: ({ level, code, active }: { level: CatalogLevel; code: string; active: boolean }) =>
      client.put<unknown>('/admin/catalog/' + level + '/' + seg(code) + '/active', { active }),
    onSuccess: invalidate,
  });
}

export function useImportCatalogVersions() {
  const client = useApiClient();
  const invalidate = useInvalidateCatalog();
  return useMutation({
    mutationFn: (body: { csv: string; dryRun: boolean }) =>
      client.post<CatalogImportReport>('/admin/catalog/versions/import', body),
    onSuccess: (report) => {
      if (report && !report.dryRun) invalidate();
    },
  });
}

export function useCatalogPending(status: CatalogPendingStatus, page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: catalogKeys.pending(status, page),
    queryFn: () =>
      client.get<Page<CatalogPending>>('/admin/catalog/pending', { status, page, size: DEFAULT_PAGE_SIZE }),
    placeholderData: (previous) => previous,
  });
}

/** Anuncios que usan un nombre pendiente (uso). */
export function useCatalogPendingListings(id: Uuid | null) {
  const client = useApiClient();
  return useQuery({
    queryKey: catalogKeys.pendingListings(id ?? ''),
    queryFn: () => client.get<Uuid[]>('/admin/catalog/pending/' + seg(id ?? '') + '/listings'),
    enabled: Boolean(id),
  });
}

export function useDecideCatalogPending() {
  const client = useApiClient();
  const invalidate = useInvalidateCatalog();
  return useMutation({
    mutationFn: ({ id, body }: { id: Uuid; body: DecideCatalogPendingRequest }) =>
      client.post<CatalogPending>('/admin/catalog/pending/' + seg(id) + '/decision', body),
    onSuccess: invalidate,
  });
}

// ---------- add-logos-marcas: logo de cada marca (solo ADMIN) ----------

/** Sube o reemplaza el logo de una marca (base64, sin el prefijo data:) y lo deja visible en el portal. */
export function useUploadMakeLogo() {
  const client = useApiClient();
  const invalidate = useInvalidateCatalog();
  return useMutation({
    mutationFn: ({ code, fileName, contentBase64 }: { code: string; fileName: string; contentBase64: string }) =>
      client.put<CatalogMake>('/admin/catalog/makes/' + seg(code) + '/logo', { fileName, contentBase64 }),
    onSuccess: invalidate,
  });
}

/** Quita el logo: el portal muestra solo el nombre de la marca. */
export function useRemoveMakeLogo() {
  const client = useApiClient();
  const invalidate = useInvalidateCatalog();
  return useMutation({
    mutationFn: (code: string) => client.delete<CatalogMake>('/admin/catalog/makes/' + seg(code) + '/logo'),
    onSuccess: invalidate,
  });
}

/** Muestra o retira el logo del portal sin borrar el archivo. */
export function useSetMakeLogoEnabled() {
  const client = useApiClient();
  const invalidate = useInvalidateCatalog();
  return useMutation({
    mutationFn: ({ code, enabled }: { code: string; enabled: boolean }) =>
      client.put<CatalogMake>('/admin/catalog/makes/' + seg(code) + '/logo/enabled', { enabled }),
    onSuccess: invalidate,
  });
}

/** Mapa codigo de marca -> URL del logo activo (para la busqueda y el inicio). */
export function makeLogoMap(makes: readonly CatalogMake[] | undefined): Map<string, string> {
  const map = new Map<string, string>();
  for (const make of makes ?? []) {
    if (make.logoUrl) map.set(make.code, make.logoUrl);
  }
  return map;
}

/**
 * Revision en el navegador antes de subir un logo (el backend vuelve a revisar todo y sanea el SVG): null si se puede
 * enviar, o 'wrongType' / 'tooLarge' (claves de catalog.logo en i18n).
 */
export function logoFileProblem(file: { name: string; type: string; size: number }): 'wrongType' | 'tooLarge' | null {
  const name = file.name.toLowerCase();
  const typeOk =
    ['image/svg+xml', 'image/png', 'image/webp'].includes(file.type) || /\.(svg|png|webp)$/.test(name);
  if (!typeOk) return 'wrongType';
  if (file.size > CATALOG_LOGO_MAX_BYTES) return 'tooLarge';
  return null;
}
