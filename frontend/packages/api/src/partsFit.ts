import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import type { Uuid } from './types';
import type { Drivetrain } from './equipment';
import type { CartEntry, DriveRequirement, PartsOffer } from './parts';

// «Accesorios para su carro» (add-accesorios-compatibles): el perfil de ajuste del vehículo (Mi Garaje, un anuncio
// publicado o marca/modelo/año a mano), las secciones con lo que calza (verde), calza con nota (ámbar), no calza
// (rojo, solo aros que enseñan el patrón) o hay que confirmar con la tienda (gris), y los kits que arma Motoria.

export const FIT_STATUSES = ['FITS', 'FITS_WITH_NOTE', 'NO_FIT', 'UNKNOWN'] as const;
export type FitStatus = (typeof FIT_STATUSES)[number];
/** Secciones de la página en orden; «otros» agrupa categorías nuevas del backoffice. */
export const FIT_SECTIONS = ['offroad', 'llantas', 'aros', 'iluminacion', 'proteccion', 'interior', 'mantenimiento', 'otros'] as const;
export type FitSection = (typeof FIT_SECTIONS)[number];

export interface FitReason {
  /** SAME_TIRE_SIZE, TIRE_SIZE_DIFF, BOLT_PATTERN, CENTER_RING, REQUIRES_FOUR_BY_FOUR, STORE_NOTE… */
  code: string;
  values: string[];
}

export interface FitSources {
  model: 'GARAGE' | 'LISTING' | 'MANUAL';
  drivetrain: 'LISTING' | 'SPEC' | 'MANUAL' | null;
  body: 'LISTING' | 'SPEC' | 'MANUAL' | null;
  tire: 'GARAGE' | 'FITMENT' | 'SPEC' | 'MANUAL' | null;
  wheel: 'SPEC' | null;
}

/** El vehículo como lo ve el motor de compatibilidad (nunca la placa ni ids registrales). */
export interface FitProfile {
  source: 'GARAGE' | 'LISTING' | 'MANUAL';
  title: string;
  makeCode: string | null;
  makeName: string | null;
  modelCode: string | null;
  modelName: string | null;
  year: number | null;
  drivetrain: Drivetrain | null;
  bodyType: string | null;
  tireSize: string | null;
  tireSizeLabel: string | null;
  /** «6x139.7» */
  boltPattern: string | null;
  centerBoreMm: number | null;
  photoUrl: string | null;
  sources: FitSources;
}

export interface FitOffer {
  offer: PartsOffer;
  status: FitStatus;
  reasons: FitReason[];
}

export interface FitSectionView {
  code: FitSection;
  /** Productos que calzan (verde o ámbar). */
  count: number;
  /** Productos listados (incluye los de confirmar con la tienda), para paginar. */
  total: number;
  page: number;
  size: number;
  items: FitOffer[];
  /** Solo aros: algunos que no calzan, marcados, para aprender el patrón de pernos. */
  noFit: FitOffer[];
}

export interface FitKitLine {
  offer: PartsOffer;
  quantity: number;
  status: FitStatus;
  reasons: FitReason[];
  lineTotal: number;
  discount: number;
}

export interface FitKit {
  id: Uuid;
  name: string;
  description: string | null;
  discountPct: number;
  items: FitKitLine[];
  listTotal: number;
  discount: number;
  total: number;
  stores: number;
}

export interface ForVehicle {
  profile: FitProfile;
  total: number;
  sections: FitSectionView[];
  kits: FitKit[];
}

/** Qué vehículo: un carro de Mi Garaje (con sesión), un anuncio publicado o marca/modelo/año a mano. */
export type FitVehicle =
  | { kind: 'garage'; carId: Uuid; drivetrain?: Drivetrain | null }
  | { kind: 'listing'; listingId: Uuid }
  | { kind: 'manual'; make: string; model?: string | null; year?: number | null; drivetrain?: Drivetrain | null; tireSize?: string | null };

export function fitVehicleQuery(vehicle: FitVehicle, section: string | null, page: number, size: number) {
  const paging = { section: section ?? undefined, page: page || undefined, size };
  if (vehicle.kind === 'garage') {
    return { path: '/me/parts/for-vehicle/' + seg(vehicle.carId), query: { drivetrain: vehicle.drivetrain ?? undefined, ...paging } };
  }
  if (vehicle.kind === 'listing') {
    return { path: '/parts/for-vehicle', query: { listingId: vehicle.listingId, ...paging } };
  }
  return {
    path: '/parts/for-vehicle',
    query: {
      make: vehicle.make,
      model: vehicle.model ?? undefined,
      year: vehicle.year ?? undefined,
      drivetrain: vehicle.drivetrain ?? undefined,
      tireSize: vehicle.tireSize ?? undefined,
      ...paging,
    },
  };
}

export function useForVehicle(vehicle: FitVehicle | null, section: string | null = null, page = 0, size = 4) {
  const client = useApiClient();
  const request = vehicle ? fitVehicleQuery(vehicle, section, page, size) : null;
  return useQuery({
    queryKey: ['parts', 'for-vehicle', request],
    queryFn: () => client.get<ForVehicle>(request!.path, request!.query),
    enabled: request !== null,
    placeholderData: (previous) => previous,
    retry: false,
  });
}

/** «6x139.7» → «6×139,7» (como se escribe en Costa Rica). */
export function boltPatternLabel(code: string | null | undefined, locale: 'es' | 'en' = 'es'): string {
  if (!code) return '';
  const [bolts, pcd] = code.split('x');
  if (!pcd) return code;
  return bolts + '×' + (locale === 'es' ? pcd.replace('.', ',') : pcd);
}

/** Líneas del carrito para «Armar mi kit»: cada producto con las unidades del kit y su descuento. */
export function kitCartEntries(kit: FitKit): CartEntry[] {
  return kit.items.map((line) => ({
    offerId: line.offer.id,
    storeId: line.offer.storeId,
    storeName: line.offer.storeName,
    title: line.offer.title,
    price: line.offer.price,
    quantity: line.quantity,
    install: line.offer.installAtStore,
    alignment: line.offer.installAtStore && line.offer.tireSize !== null,
    kitId: kit.id,
    kitName: kit.name,
    kitQuantity: line.quantity,
    kitDiscountPct: kit.discountPct,
    kitSize: kit.items.length,
  }));
}

/** Cuota mensual de un monto a una tasa anual y un plazo (sistema francés), redondeada a colones. */
export function monthlyPayment(amount: number, annualRatePct: number, months: number): number {
  if (amount <= 0 || months <= 0) return 0;
  const rate = annualRatePct / 100 / 12;
  if (rate <= 0) return Math.round(amount / months);
  return Math.round((amount * rate) / (1 - Math.pow(1 + rate, -months)));
}

// ---------- Backoffice ----------

const BO = '/backoffice/parts-fit';

export interface WheelSpecView {
  id: Uuid;
  make: string;
  makeName: string;
  model: string;
  modelName: string;
  yearFrom: number;
  yearTo: number;
  boltPattern: string;
  centerBoreMm: number | null;
  offsetMin: number | null;
  offsetMax: number | null;
  drivetrain: Drivetrain | null;
  bodyType: string | null;
  tireSize: string | null;
}

export interface SaveWheelSpecRequest {
  make: string;
  model: string;
  yearFrom: number;
  yearTo: number;
  boltPattern: string;
  centerBoreMm?: number | null;
  offsetMin?: number | null;
  offsetMax?: number | null;
  drivetrain?: string | null;
  bodyType?: string | null;
  tireSize?: string | null;
}

export interface KitAdminItem {
  offerId: Uuid;
  quantity: number;
  title: string | null;
  storeId: Uuid | null;
  storeName: string | null;
  price: number | null;
  status: string | null;
  stock: number;
  available: boolean;
}

export interface KitAdmin {
  id: Uuid;
  name: string;
  description: string | null;
  discountPct: number;
  active: boolean;
  targetDrive: DriveRequirement | null;
  targetBodyTypes: string[];
  targetMake: string | null;
  targetModel: string | null;
  yearFrom: number | null;
  yearTo: number | null;
  sortOrder: number;
  items: KitAdminItem[];
  listTotal: number;
  discount: number;
  available: boolean;
  /** add-servicios-carro: servicios del pack mixto (title null si el servicio ya no existe). */
  services: { serviceId: Uuid; title: string | null }[];
}

export interface SaveKitRequest {
  name: string;
  description?: string | null;
  discountPct: number;
  active: boolean;
  targetDrive?: DriveRequirement | null;
  targetBodyTypes: string[];
  targetMake?: string | null;
  targetModel?: string | null;
  yearFrom?: number | null;
  yearTo?: number | null;
  items: { offerId: Uuid; quantity: number }[];
  sortOrder: number;
  /** add-servicios-carro: con servicios el kit es un pack mixto (solo se vende completo en /servicios). */
  services?: Uuid[];
}

function useFitMutation<A, R>(fn: (args: A) => Promise<R>) {
  const queryClient = useQueryClient();
  return useMutation({ mutationFn: fn, onSuccess: () => queryClient.invalidateQueries({ queryKey: ['parts'] }) });
}

export function useWheelSpecs() {
  const client = useApiClient();
  return useQuery({ queryKey: ['parts', 'bo', 'wheel-specs'], queryFn: () => client.get<WheelSpecView[]>(BO + '/wheel-specs') });
}

export function useSaveWheelSpec() {
  const client = useApiClient();
  return useFitMutation(({ id, body }: { id?: Uuid; body: SaveWheelSpecRequest }) =>
    id ? client.put<WheelSpecView>(BO + '/wheel-specs/' + seg(id), body) : client.post<WheelSpecView>(BO + '/wheel-specs', body),
  );
}

export function useDeleteWheelSpec() {
  const client = useApiClient();
  return useFitMutation((id: Uuid) => client.delete<void>(BO + '/wheel-specs/' + seg(id)));
}

export function useAdminKits() {
  const client = useApiClient();
  return useQuery({ queryKey: ['parts', 'bo', 'kits'], queryFn: () => client.get<KitAdmin[]>(BO + '/kits') });
}

export function useSaveKit() {
  const client = useApiClient();
  return useFitMutation(({ id, body }: { id?: Uuid; body: SaveKitRequest }) =>
    id ? client.put<KitAdmin>(BO + '/kits/' + seg(id), body) : client.post<KitAdmin>(BO + '/kits', body),
  );
}

export function useDeleteKit() {
  const client = useApiClient();
  return useFitMutation((id: Uuid) => client.delete<void>(BO + '/kits/' + seg(id)));
}
