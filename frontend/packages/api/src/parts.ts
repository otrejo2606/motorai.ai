import { useSyncExternalStore } from 'react';
import { useMutation, useQueries, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import type { Page, Uuid } from './types';

// «Accesorios y repuestos» (add-marketplace-accesorios): tiendas aliadas publican productos de categorías
// administrables (llantas, aros, baterías, aceites, frenos, luces, audio, seguridad, exterior, interior, limpieza). El
// comprador busca por categoría, por la medida de su llanta o por compatibilidad con su carro de Mi Garaje, arma un
// carrito por tienda y paga en línea (un pedido y un pago por tienda). Montos en colones (CRC) sin decimales.

export const PRODUCT_CONDITIONS = ['NEW', 'REFURBISHED', 'USED'] as const;
export type ProductCondition = (typeof PRODUCT_CONDITIONS)[number];
export const TIRE_USAGES = ['HT', 'AT', 'MT'] as const;
export type TireUsage = (typeof TIRE_USAGES)[number];
export const DELIVERY_FILTERS = ['INSTALL', 'PICKUP', 'SHIPPING'] as const;
export type DeliveryFilter = (typeof DELIVERY_FILTERS)[number];
export const DELIVERY_OPTIONS = ['STORE_INSTALL', 'PICKUP', 'SHIPPING', 'PARTNER_WORKSHOP'] as const;
export type DeliveryOption = (typeof DELIVERY_OPTIONS)[number];
export const OFFER_STATUSES = ['ACTIVE', 'PAUSED', 'BLOCKED'] as const;
export type OfferStatus = (typeof OFFER_STATUSES)[number];
export const STORE_STATUSES = ['PENDING', 'ACTIVE', 'SUSPENDED'] as const;
export type StoreStatus = (typeof STORE_STATUSES)[number];
export const STORE_KINDS = ['TIRES', 'PARTS', 'ACCESSORIES', 'AUDIO', 'MIXED'] as const;
export type StoreKind = (typeof STORE_KINDS)[number];
export const ORDER_STATUSES = [
  'PENDING_PAYMENT',
  'PAID',
  'RESERVED',
  'CONFIRMED',
  'DELIVERED',
  'COMPLETED',
  'EXPIRED',
  'REJECTED',
  'CANCELLED',
  'RETURNED',
  'REFUNDED',
] as const;
export type OrderStatus = (typeof ORDER_STATUSES)[number];
export const PRODUCT_SORTS = ['RELEVANCE', 'SET_PRICE', 'PRICE', 'PRICE_DESC', 'DOT_YEAR', 'NEWEST'] as const;
export type ProductSort = (typeof PRODUCT_SORTS)[number];
export const ATTRIBUTE_TYPES = ['TEXT', 'NUMBER', 'INTEGER', 'ENUM', 'BOOLEAN'] as const;
export type AttributeType = (typeof ATTRIBUTE_TYPES)[number];
/** add-accesorios-compatibles: tracción que exige una oferta o a la que apunta un kit. */
export const DRIVE_REQUIREMENTS = ['FOUR_BY_FOUR', 'LOW_RANGE', 'AWD_OR_4X4'] as const;
export type DriveRequirement = (typeof DRIVE_REQUIREMENTS)[number];
/** Carrocerías del anuncio que tienen sentido para accesorios. */
export const FIT_BODY_TYPES = ['SEDAN', 'HATCHBACK', 'SUV', 'CROSSOVER', 'PICKUP', 'COUPE', 'WAGON', 'VAN', 'MINIVAN', 'MICROBUS', 'TRUCK'] as const;
export const LEDGER_KINDS = ['SALE', 'COMMISSION', 'REFUND', 'COMMISSION_REVERSAL'] as const;
export type LedgerKind = (typeof LEDGER_KINDS)[number];
export const SPEED_INDEXES = ['L', 'M', 'N', 'P', 'Q', 'R', 'S', 'T', 'U', 'H', 'V', 'W', 'Y', 'Z'] as const;
/** Íconos de categoría que el portal sabe dibujar. */
export const CATEGORY_ICONS = ['tire', 'wheel', 'battery', 'oil', 'brake', 'bulb', 'audio', 'shield', 'car', 'seat', 'spray', 'box'] as const;

export interface AttributeDef {
  key: string;
  labelEs: string;
  labelEn: string;
  type: AttributeType;
  required: boolean;
  options: string[];
  min: number | null;
  max: number | null;
  unit: string | null;
  filterable: boolean;
}

export interface PartsCategory {
  id: Uuid;
  code: string;
  parentCode: string | null;
  nameEs: string;
  nameEn: string;
  icon: string;
  sortOrder: number;
  active: boolean;
  installable: boolean;
  tireSizing: boolean;
  conditions: ProductCondition[];
  /** Solo en el backoffice y el portal de tiendas; las vistas publicas no la traen. */
  commissionPct: number | null;
  effectiveCommissionPct: number | null;
  attributes: AttributeDef[];
  tiveMatch: string | null;
  activeOffers: number;
}

export interface PartsBrand {
  id: Uuid;
  name: string;
  slug: string;
  /** URL pública del logo cuando se muestra; sin logo el portal muestra el nombre. */
  logoUrl: string | null;
  hasLogo: boolean;
  logoEnabled: boolean;
  active: boolean;
  sortOrder: number;
}

export interface VehicleFitView {
  make: string;
  makeName: string;
  model: string | null;
  modelName: string | null;
  from: number | null;
  to: number | null;
}

export interface PartsOffer {
  id: Uuid;
  category: string;
  categoryName: string;
  status: OfferStatus;
  condition: ProductCondition;
  brandId: Uuid | null;
  brandName: string | null;
  brandSlug: string | null;
  brandLogoUrl: string | null;
  line: string;
  title: string;
  sku: string | null;
  tireSize: string | null;
  tireSizeLabel: string | null;
  loadIndex: number | null;
  speedIndex: string | null;
  usage: TireUsage | null;
  dotYear: number | null;
  attributes: Record<string, string>;
  universal: boolean;
  compat: VehicleFitView[];
  /** null sin carro elegido; true si le sirve al carro elegido (o es universal). */
  compatible: boolean | null;
  photos: string[];
  warrantyMonths: number | null;
  price: number;
  currency: string;
  stock: number;
  installAtStore: boolean;
  installable: boolean;
  pickup: boolean;
  shipping: boolean;
  installPrice: number;
  alignmentPrice: number;
  shippingPrice: number | null;
  /** Solo llantas: «Precio por 4 instaladas». */
  setPrice: number | null;
  setPriceMode: 'STORE' | 'PARTNER_ESTIMATE' | null;
  storeId: Uuid;
  storeName: string | null;
  storePayInStore: boolean;
  province: string;
  canton: string;
  description: string | null;
  sponsored: boolean;
  bestSeller: boolean;
  moderationNote: string | null;
  sponsoredFrom: string | null;
  sponsoredUntil: string | null;
  updatedAt: string;
  /** add-accesorios-compatibles: tracción que exige, carrocerías para las que es (vacío: todas) y nota de ajuste. */
  requiredDrive: DriveRequirement | null;
  bodyTypes: string[];
  fitNote: string | null;
}

export interface PartsFacet {
  value: string;
  count: number;
}

export interface PartsFacets {
  category: PartsFacet[];
  brand: PartsFacet[];
  condition: PartsFacet[];
  usage: PartsFacet[];
  delivery: PartsFacet[];
  province: PartsFacet[];
  warranty: PartsFacet[];
  compat: PartsFacet[];
  attributes: Record<string, PartsFacet[]>;
}

export interface PartsSearchResult {
  category: string | null;
  tireSize: string | null;
  tireSizeLabel: string | null;
  carTitle: string | null;
  total: number;
  page: number;
  size: number;
  /** A lo sumo uno, arriba y rotulado «Patrocinado»; no se repite en items. */
  sponsored: PartsOffer | null;
  items: PartsOffer[];
  facets: PartsFacets;
  priceMin: number | null;
  priceMax: number | null;
  partnerInstallEstimate: number;
}

export interface TireSizeOptions {
  widths: number[];
  profiles: number[];
  rims: number[];
  sizes: string[];
}

export interface PartsDefect {
  code: string | null;
  group: string | null;
  description: string | null;
  rating: string | null;
}

/** Aviso TIVE: los defectos de la tarjeta que corresponden a una categoría del marketplace. */
export interface PartsAlert {
  category: string;
  categoryName: string;
  listingId: Uuid;
  inspectionDate: string | null;
  defects: PartsDefect[];
}

export interface PartsGarageCar {
  id: Uuid;
  title: string;
  makeCode: string | null;
  modelCode: string | null;
  modelYear: number | null;
  tireSize: string | null;
  suggestedSize: string | null;
  alerts: PartsAlert[];
}

export interface PartsListingFit {
  listingId: Uuid;
  title: string;
  makeCode: string | null;
  modelCode: string | null;
  modelYear: number | null;
  suggestedSize: string | null;
  alerts: PartsAlert[];
}

export interface PartsContext {
  cars: PartsGarageCar[];
  listing: PartsListingFit | null;
}

export interface PartsHome {
  categories: PartsCategory[];
  featured: PartsOffer[];
  brands: PartsBrand[];
  totalOffers: number;
}

export interface PartsStore {
  id: Uuid;
  name: string;
  legalName: string;
  legalId: string;
  kind: StoreKind;
  province: string;
  canton: string;
  address: string;
  phone: string;
  email: string;
  bankAccount: string | null;
  status: StoreStatus;
  commissionPct: number | null;
  categoryCommissions: Record<string, number>;
  payInStore: boolean;
  approvedAt: string | null;
  suspensionReason: string | null;
  createdAt: string;
  operators: string[];
  activeOffers: number;
  /** Pedidos que la tienda canceló después de confirmarlos, en los últimos 90 días. */
  cancelledAfterConfirm90d: number;
}

export interface StoreProfileRequest {
  name: string;
  legalName: string;
  legalId: string;
  kind: StoreKind;
  province: string;
  canton: string;
  address: string;
  phone: string;
  email: string;
  bankAccount?: string | null;
}

export interface PartsOrderItem {
  id: Uuid;
  offerId: Uuid;
  category: string;
  title: string;
  condition: ProductCondition;
  quantity: number;
  unitPrice: number;
  install: boolean;
  installPrice: number;
  alignment: boolean;
  alignmentPrice: number;
  lineProducts: number;
  lineServices: number;
  /** add-accesorios-compatibles: kit de Motoria con que se compró y su descuento. */
  kitId: Uuid | null;
  discount: number;
}

export interface PartsOrder {
  id: Uuid;
  code: string;
  status: OrderStatus;
  storeId: Uuid;
  storeName: string | null;
  storePhone: string | null;
  storeAddress: string | null;
  paymentMode: 'ONLINE' | 'IN_STORE';
  chargeId: Uuid | null;
  chargeStatus: string | null;
  checkoutUrl: string | null;
  delivery: DeliveryOption;
  workshopId: Uuid | null;
  workshopName: string | null;
  preferredDate: string;
  items: PartsOrderItem[];
  productsTotal: number;
  servicesTotal: number;
  shippingTotal: number;
  total: number;
  currency: string;
  buyerName: string | null;
  buyerPhone: string | null;
  buyerEmail: string | null;
  buyerNote: string | null;
  storeNote: string | null;
  reason: string | null;
  returnReason: string | null;
  refundRequested: boolean;
  returnable: boolean;
  createdAt: string;
  paidAt: string | null;
  confirmBy: string | null;
  confirmedAt: string | null;
  deliveredAt: string | null;
  returnUntil: string | null;
  returnRequestedAt: string | null;
  completedAt: string | null;
  closedAt: string | null;
  commissionAmount: number | null;
  /** Cuándo la tienda canceló el pedido ya confirmado (null si no lo hizo). */
  storeCancelledAt: string | null;
  /** Descuento de kits de Motoria (lo asume Motoria de su comisión). */
  discountTotal: number;
  /** Lo que se devuelve por un pedido pagado que se cerró; null si no hubo devolución de dinero. */
  refundAmount?: number | null;
  /** Parte que no se devuelve porque el resto de la compra perdió el descuento del kit (refundAmount = total − esto). */
  packDiscountLost?: number | null;
}

export interface CartItemRequest {
  offerId: Uuid;
  quantity: number;
  install: boolean;
  alignment: boolean;
  /** Kit de Motoria del que viene la línea (el backend aplica el descuento si el kit está completo). */
  kitId?: Uuid | null;
}

export interface PlaceOrderRequest {
  items: CartItemRequest[];
  delivery: DeliveryOption;
  paymentMode: 'ONLINE' | 'IN_STORE';
  workshopId?: Uuid | null;
  preferredDate: string;
  garageCarId?: Uuid | null;
  note?: string | null;
}

/** add-accesorios-compatibles: varias tiendas a la vez (un pedido por tienda y UN cobro), para un kit completo. */
export interface PlacePurchaseRequest {
  orders: PlaceOrderRequest[];
}

export interface PartsPurchase {
  /** null si fue un solo pedido. */
  id: Uuid | null;
  orders: PartsOrder[];
  total: number;
  discountTotal: number;
  checkoutUrl: string | null;
}

/**
 * Tiendas del carrito que se pagan juntas: las de cada kit de Motoria completo que abarca varias tiendas. El descuento
 * del kit solo vale si todo el kit va en la misma compra (un cobro); si no, todo va a precio lleno.
 */
export function kitPurchaseStores(entries: CartEntry[]): Set<Uuid> {
  const storesByKit = new Map<string, Set<Uuid>>();
  for (const entry of entries) {
    if (!entry.kitId) continue;
    storesByKit.set(entry.kitId, (storesByKit.get(entry.kitId) ?? new Set<Uuid>()).add(entry.storeId));
  }
  const together = new Set<Uuid>();
  for (const stores of storesByKit.values()) {
    if (stores.size > 1) stores.forEach((store) => together.add(store));
  }
  return together;
}

export interface FitRequest {
  make: string;
  model?: string | null;
  from?: number | null;
  to?: number | null;
}

export interface SaveOfferRequest {
  category: string;
  condition: ProductCondition;
  brandId: Uuid;
  line: string;
  sku?: string | null;
  width?: number | null;
  profile?: number | null;
  rim?: number | null;
  loadIndex?: number | null;
  speedIndex?: string | null;
  usage?: TireUsage | null;
  dotYear?: number | null;
  attributes: Record<string, string>;
  universal: boolean;
  compat: FitRequest[];
  photos: string[];
  warrantyMonths?: number | null;
  price: number;
  stock: number;
  installAtStore: boolean;
  pickup: boolean;
  shipping: boolean;
  installPrice?: number | null;
  alignmentPrice?: number | null;
  shippingPrice?: number | null;
  province: string;
  canton: string;
  description?: string | null;
  requiredDrive?: DriveRequirement | null;
  bodyTypes?: string[];
  fitNote?: string | null;
}

export interface SaveCategoryRequest {
  code?: string;
  parentCode: string | null;
  nameEs: string;
  nameEn: string;
  icon: string;
  sortOrder: number;
  active: boolean;
  installable: boolean;
  tireSizing: boolean;
  conditions: ProductCondition[];
  commissionPct: number | null;
  attributes: AttributeDef[];
  tiveMatch: string | null;
}

export interface OfferImportRow {
  line: number;
  sku: string;
  action: 'CREATE' | 'UPDATE' | 'REJECT';
  errors: string[];
}

export interface OfferImportResult {
  applied: boolean;
  created: number;
  updated: number;
  rejected: number;
  rows: OfferImportRow[];
}

export interface LedgerLine {
  id: Uuid;
  orderId: Uuid;
  orderCode: string | null;
  kind: LedgerKind;
  accruedAt: string;
  baseAmount: number;
  ratePct: number | null;
  amount: number;
}

export interface StoreSettlement {
  id: Uuid;
  storeId: Uuid;
  storeName: string | null;
  bankAccount: string | null;
  period: string;
  from: string;
  to: string;
  /** RECEIVABLE: neto negativo, la tienda le debe a Motoria (nunca se marca pagada); COLLECTED: cobrado. */
  status: 'ISSUED' | 'PAID' | 'RECEIVABLE' | 'COLLECTED';
  currency: string;
  salesTotal: number;
  commissionTotal: number;
  refundsTotal: number;
  netAmount: number;
  lineCount: number;
  generatedAt: string;
  paidAt: string | null;
  paidBy: string | null;
  transferReference: string | null;
  transferDate: string | null;
  note: string | null;
  lines: LedgerLine[];
}

export interface PendingAccount {
  netAmount: number;
  commission: number;
  lines: LedgerLine[];
}

export interface PartsSummary {
  pendingStores: number;
  activeStores: number;
  activeOffers: number;
  openOrders: number;
  completedOrders: number;
  pendingCommission: number;
  lastClosedPeriod: string;
}

// ---------- Reglas puras ----------

export interface TireSizeParts {
  width: number;
  profile: number;
  rim: number;
}

const SIZE_TEXT = /^\s*(?:P|LT)?\s*(\d{3})\s*[/-]\s*(\d{2})\s*Z?R?\s*-?\s*(\d{2})\s*$/i;

/** Misma regla que el backend (TireSize): ancho 125-355 de 5 en 5, perfil 25-85 de 5 en 5, rin 12-24. */
export function isValidTireSize(size: TireSizeParts): boolean {
  const { width, profile, rim } = size;
  return (
    Number.isInteger(width) && width >= 125 && width <= 355 && width % 5 === 0 &&
    Number.isInteger(profile) && profile >= 25 && profile <= 85 && profile % 5 === 0 &&
    Number.isInteger(rim) && rim >= 12 && rim <= 24
  );
}

/** Lee «225/55R18», «225/55 R18» o «225-55-18»; null si no es una medida válida. */
export function parseTireSize(value: string | null | undefined): TireSizeParts | null {
  if (!value) return null;
  const match = SIZE_TEXT.exec(value);
  if (!match) return null;
  const size = { width: Number(match[1]), profile: Number(match[2]), rim: Number(match[3]) };
  return isValidTireSize(size) ? size : null;
}

/** Forma canónica (en la URL y en Mi Garaje): 225/55R18. */
export function tireSizeCode(size: TireSizeParts): string {
  return size.width + '/' + size.profile + 'R' + size.rim;
}

/** Como se imprime en el costado de la llanta: 225/55 R18. */
export function tireSizeLabel(size: TireSizeParts | string | null | undefined): string {
  const parts = typeof size === 'string' ? parseTireSize(size) : size;
  return parts ? parts.width + '/' + parts.profile + ' R' + parts.rim : '';
}

/** Medida de un carro: la que escribió el propietario o, si no, la de referencia. */
export function carTireSize(car: { tireSize: string | null; suggestedSize: string | null }): string | null {
  return car.tireSize ?? car.suggestedSize ?? null;
}

/** Filtros de una categoría en la URL (la medida y el carro van siempre en la URL para compartirla). */
export interface PartsFilters {
  q: string;
  size: string | null;
  car: string | null;
  listing: string | null;
  compatible: boolean;
  brands: string[];
  conditions: ProductCondition[];
  usages: TireUsage[];
  deliveries: DeliveryFilter[];
  provinces: string[];
  warranty: boolean;
  /** Atributos filtrables, como «clave:valor». */
  attrs: string[];
  priceMin: number | null;
  priceMax: number | null;
  sort: ProductSort;
  page: number;
}

function list(params: URLSearchParams, key: string): string[] {
  return params
    .getAll(key)
    .flatMap((value) => value.split(','))
    .map((value) => value.trim())
    .filter((value) => value !== '');
}

function positive(value: string | null): number | null {
  if (!value) return null;
  const parsed = Number(value);
  return Number.isFinite(parsed) && parsed > 0 ? Math.round(parsed) : null;
}

function oneOf<T extends string>(values: readonly T[], items: string[]): T[] {
  return items.filter((value): value is T => (values as readonly string[]).includes(value));
}

export function readPartsFilters(params: URLSearchParams): PartsFilters {
  const size = parseTireSize(params.get('medida'));
  const sort = params.get('orden') ?? '';
  const page = Number(params.get('pagina'));
  return {
    q: (params.get('q') ?? '').slice(0, 100),
    size: size ? tireSizeCode(size) : null,
    car: params.get('carro'),
    listing: params.get('anuncio'),
    compatible: params.get('compatible') === '1',
    brands: list(params, 'marca'),
    conditions: oneOf(PRODUCT_CONDITIONS, list(params, 'condicion')),
    usages: oneOf(TIRE_USAGES, list(params, 'uso')),
    deliveries: oneOf(DELIVERY_FILTERS, list(params, 'entrega')),
    provinces: list(params, 'provincia'),
    warranty: params.get('garantia') === '1',
    attrs: list(params, 'attr').filter((value) => /^[a-zA-Z0-9]+:.+/.test(value)),
    priceMin: positive(params.get('desde')),
    priceMax: positive(params.get('hasta')),
    sort: (PRODUCT_SORTS as readonly string[]).includes(sort) ? (sort as ProductSort) : 'RELEVANCE',
    page: Number.isInteger(page) && page > 0 ? page : 0,
  };
}

export function writePartsFilters(filters: PartsFilters): URLSearchParams {
  const params = new URLSearchParams();
  if (filters.q) params.set('q', filters.q);
  if (filters.size) params.set('medida', filters.size);
  if (filters.car) params.set('carro', filters.car);
  if (filters.listing) params.set('anuncio', filters.listing);
  if (filters.compatible) params.set('compatible', '1');
  if (filters.brands.length) params.set('marca', filters.brands.join(','));
  if (filters.conditions.length) params.set('condicion', filters.conditions.join(','));
  if (filters.usages.length) params.set('uso', filters.usages.join(','));
  if (filters.deliveries.length) params.set('entrega', filters.deliveries.join(','));
  if (filters.provinces.length) params.set('provincia', filters.provinces.join(','));
  if (filters.warranty) params.set('garantia', '1');
  if (filters.attrs.length) params.set('attr', filters.attrs.join(','));
  if (filters.priceMin) params.set('desde', String(filters.priceMin));
  if (filters.priceMax) params.set('hasta', String(filters.priceMax));
  if (filters.sort !== 'RELEVANCE') params.set('orden', filters.sort);
  if (filters.page > 0) params.set('pagina', String(filters.page));
  return params;
}

/** Agrega o quita un valor de una lista de filtros. */
export function toggleValue<T extends string>(values: readonly T[], value: T): T[] {
  return values.includes(value) ? values.filter((item) => item !== value) : [...values, value];
}

/** Cuenta de un valor en una faceta (0 si no aparece). */
export function facetCount(facets: readonly PartsFacet[] | undefined, value: string): number {
  return facets?.find((facet) => facet.value === value)?.count ?? 0;
}

/** Ruta de una categoría del marketplace con la medida, el carro de Mi Garaje o el anuncio. */
export function partsHref(
  category: string | null,
  options: { size?: string | null; car?: string | null; listing?: string | null; compatible?: boolean } = {},
): string {
  const params = new URLSearchParams();
  const size = parseTireSize(options.size ?? null);
  if (size) params.set('medida', tireSizeCode(size));
  if (options.car) params.set('carro', options.car);
  if (options.listing) params.set('anuncio', options.listing);
  if (options.compatible) params.set('compatible', '1');
  const text = params.toString();
  return '/accesorios' + (category ? '/' + encodeURIComponent(category) : '') + (text ? '?' + text : '');
}

/** Defecto TIVE del grupo 8 «Llantas» (como lo reconoce la categoría llantas por defecto). */
export function isTireDefect(defect: { code: string | null; group?: string | null }): boolean {
  const code = (defect.code ?? '').trim();
  if (code === '8' || code.startsWith('8.')) return true;
  const group = (defect.group ?? '').trim().toLowerCase();
  return group.startsWith('llanta') || group.startsWith('neum');
}

/** Opciones de entrega de un producto (el taller aliado recibe lo retirado o enviado, si la categoría se instala). */
export function deliveryOptionsOf(
  offer: Pick<PartsOffer, 'installAtStore' | 'pickup' | 'shipping' | 'installable'>,
): DeliveryOption[] {
  const options: DeliveryOption[] = [];
  if (offer.installAtStore) options.push('STORE_INSTALL');
  if (offer.pickup || offer.installAtStore) options.push('PICKUP');
  if (offer.shipping) options.push('SHIPPING');
  if (offer.installable && (offer.pickup || offer.shipping)) options.push('PARTNER_WORKSHOP');
  return options;
}

/** Entregas que sirven para todos los productos de un pedido (un pedido por tienda). */
export function commonDeliveries(offers: Pick<PartsOffer, 'installAtStore' | 'pickup' | 'shipping' | 'installable'>[]): DeliveryOption[] {
  if (offers.length === 0) return [];
  return DELIVERY_OPTIONS.filter((option) => {
    if (option === 'STORE_INSTALL') return offers.some((offer) => offer.installAtStore) && offers.every((offer) => offer.pickup || offer.installAtStore);
    return offers.every((offer) => deliveryOptionsOf(offer).includes(option));
  });
}

export interface CartLine {
  offer: PartsOffer;
  quantity: number;
  install: boolean;
  alignment: boolean;
  /** Unidades del kit y su descuento % (solo líneas de un kit de Motoria). */
  kitId?: Uuid;
  kitQuantity?: number;
  kitDiscountPct?: number;
}

/** Descuento de un kit sobre una línea: el % del kit sobre el precio de sus unidades (las de más van a precio lleno). */
export function kitLineDiscount(price: number, quantity: number, kitQuantity: number | undefined, pct: number | undefined): number {
  if (!kitQuantity || !pct || quantity < kitQuantity) return 0;
  return Math.round((price * kitQuantity * pct) / 100);
}

/** Totales de un pedido como los calcula el backend (para mostrarlos antes de pagar). */
export function orderTotals(lines: CartLine[], delivery: DeliveryOption): {
  products: number;
  services: number;
  shipping: number;
  discount: number;
  total: number;
} {
  let products = 0;
  let services = 0;
  let shipping = 0;
  let discount = 0;
  for (const line of lines) {
    products += line.offer.price * line.quantity;
    discount += kitLineDiscount(line.offer.price, line.quantity, line.kitQuantity, line.kitDiscountPct);
    const install = delivery === 'STORE_INSTALL' && line.install && line.offer.installAtStore;
    if (install) {
      services += line.offer.installPrice * line.quantity;
      if (line.alignment && line.offer.tireSize) services += line.offer.alignmentPrice;
    }
    if (delivery === 'SHIPPING') shipping = Math.max(shipping, line.offer.shippingPrice ?? 0);
  }
  return { products, services, shipping, discount, total: products + services + shipping - discount };
}

// ---------- Carrito (un carrito por tienda, guardado en el navegador) ----------

export interface CartEntry {
  offerId: Uuid;
  storeId: Uuid;
  storeName: string | null;
  title: string;
  price: number;
  quantity: number;
  install: boolean;
  alignment: boolean;
  /** add-accesorios-compatibles: línea de un kit de Motoria («Armar mi kit»). */
  kitId?: Uuid;
  kitName?: string;
  kitQuantity?: number;
  kitDiscountPct?: number;
  /** Cuántos productos lleva el kit (de todas las tiendas). */
  kitSize?: number;
}

const CART_KEY = 'motoria.parts.cart';
const listeners = new Set<() => void>();
let cartCache: CartEntry[] | null = null;

function storage(): Storage | null {
  try {
    return typeof window !== 'undefined' ? window.localStorage : null;
  } catch {
    return null;
  }
}

export function readCart(): CartEntry[] {
  if (cartCache) return cartCache;
  try {
    const raw = storage()?.getItem(CART_KEY);
    const parsed: unknown = raw ? JSON.parse(raw) : [];
    cartCache = Array.isArray(parsed)
      ? parsed.filter((entry): entry is CartEntry => !!entry && typeof entry === 'object' && typeof (entry as CartEntry).offerId === 'string')
      : [];
  } catch {
    cartCache = [];
  }
  return cartCache;
}

/**
 * Un kit solo conserva su descuento completo: si el comprador quita un producto del kit (`removed`) o deja menos
 * unidades que el kit, sus líneas quedan como compras sueltas (el backend rechazaría el pedido con el kit incompleto).
 * Los productos de un kit que ya se pidieron en otra tienda no rompen el kit de las demás.
 */
export function keepCompleteKits(entries: CartEntry[], removed: CartEntry[] = []): CartEntry[] {
  const broken = new Set<string>(removed.flatMap((entry) => (entry.kitId ? [entry.kitId] : [])));
  for (const entry of entries) {
    if (entry.kitId && entry.quantity < (entry.kitQuantity ?? 1)) broken.add(entry.kitId);
  }
  if (broken.size === 0) return entries;
  return entries.map((entry) => {
    if (!entry.kitId || !broken.has(entry.kitId)) return entry;
    const loose: CartEntry = { ...entry };
    delete loose.kitId;
    delete loose.kitName;
    delete loose.kitQuantity;
    delete loose.kitDiscountPct;
    delete loose.kitSize;
    return loose;
  });
}

function writeCart(entries: CartEntry[], removed: CartEntry[] = []): void {
  entries = keepCompleteKits(entries, removed);
  cartCache = entries;
  try {
    storage()?.setItem(CART_KEY, JSON.stringify(entries));
  } catch {
    // Sin almacenamiento (modo privado): el carrito vive solo en memoria.
  }
  listeners.forEach((listener) => listener());
}

/** «Armar mi kit»: agrega los productos del kit (reemplaza los que ya estaban) con el kit marcado. */
export function addKitToCart(entries: CartEntry[]): void {
  const ids = new Set(entries.map((entry) => entry.offerId));
  const rest = readCart().filter((item) => !ids.has(item.offerId));
  writeCart([...rest, ...entries.map((entry) => ({ ...entry, quantity: Math.min(20, Math.max(1, Math.round(entry.quantity))) }))]);
}

/** Agrega (o reemplaza) un producto; la cantidad entre 1 y 20. */
export function addToCart(entry: CartEntry): void {
  const quantity = Math.min(20, Math.max(1, Math.round(entry.quantity)));
  const rest = readCart().filter((item) => item.offerId !== entry.offerId);
  writeCart([...rest, { ...entry, quantity }]);
}

export function updateCartEntry(offerId: Uuid, change: Partial<Pick<CartEntry, 'quantity' | 'install' | 'alignment'>>): void {
  writeCart(
    readCart().map((item) =>
      item.offerId === offerId
        ? { ...item, ...change, quantity: Math.min(20, Math.max(1, Math.round(change.quantity ?? item.quantity))) }
        : item,
    ),
  );
}

/** Quita productos; `placed` cuando ya se pidieron (no rompe el kit en las otras tiendas). */
export function removeFromCart(offerIds: Uuid[], placed = false): void {
  const cart = readCart();
  const removed = cart.filter((item) => offerIds.includes(item.offerId));
  writeCart(
    cart.filter((item) => !offerIds.includes(item.offerId)),
    placed ? [] : removed,
  );
}

/** Carrito agrupado por tienda: cada grupo es un pedido y un pago. */
export function cartByStore(entries: CartEntry[]): { storeId: Uuid; storeName: string | null; entries: CartEntry[] }[] {
  const groups = new Map<string, { storeId: Uuid; storeName: string | null; entries: CartEntry[] }>();
  for (const entry of entries) {
    const group = groups.get(entry.storeId) ?? { storeId: entry.storeId, storeName: entry.storeName, entries: [] };
    group.entries.push(entry);
    groups.set(entry.storeId, group);
  }
  return [...groups.values()];
}

function subscribe(listener: () => void): () => void {
  listeners.add(listener);
  const onStorage = (event: StorageEvent) => {
    if (event.key === CART_KEY) {
      cartCache = null;
      listener();
    }
  };
  if (typeof window !== 'undefined') window.addEventListener('storage', onStorage);
  return () => {
    listeners.delete(listener);
    if (typeof window !== 'undefined') window.removeEventListener('storage', onStorage);
  };
}

const EMPTY: CartEntry[] = [];

export function useCart(): CartEntry[] {
  return useSyncExternalStore(subscribe, readCart, () => EMPTY);
}

export const OFFER_CSV_TEMPLATE =
  'sku,categoria,condicion,marca,linea,medida,indice_carga,indice_velocidad,uso,anio_dot,garantia_meses,precio,existencias,instalacion,retiro,envio,precio_instalacion,precio_alineacion,precio_envio,provincia,canton,descripcion,atributos,universal,compatible,traccion,carrocerias,nota_ajuste\n' +
  'MI-PSUV-2255518,llantas,nuevo,Michelin,Primacy SUV+,225/55R18,98,V,HT,2026,60,98500,12,si,si,no,2500,5000,,SAN_JOSE,Escazú,,,,,,,\n' +
  'BO-S4-24F,baterias,nuevo,Bosch,S4 Libre mantenimiento,,,,,,18,68500,6,si,si,no,0,,,SAN_JOSE,Escazú,,bciGroup=24F;cca=600,no,MITSUBISHI.OUTLANDER:2013-2021|TOYOTA.RAV4,,,\n' +
  'AR-17-6139,aros,nuevo,Enkei,Aro 17x8 negro,,,,,,12,96000,8,si,si,no,15000,,,CARTAGO,Cartago,,rimDiameter=17;rimWidth=8;boltPattern=6x139.7;offset=10;centerBore=106.1,no,,4x4,SUV|PICKUP,Uso fuera de carretera\n';

// ---------- Hooks del comprador ----------

export function usePartsHome() {
  const client = useApiClient();
  return useQuery({ queryKey: ['parts', 'home'], queryFn: () => client.get<PartsHome>('/parts/home') });
}

export function usePartsCategories() {
  const client = useApiClient();
  return useQuery({ queryKey: ['parts', 'categories'], queryFn: () => client.get<PartsCategory[]>('/parts/categories') });
}

export function usePartsBrands() {
  const client = useApiClient();
  return useQuery({ queryKey: ['parts', 'brands'], queryFn: () => client.get<PartsBrand[]>('/parts/brands') });
}

export function useTireSizes() {
  const client = useApiClient();
  return useQuery({ queryKey: ['parts', 'sizes'], queryFn: () => client.get<TireSizeOptions>('/parts/tires/sizes') });
}

/** Parámetros de la búsqueda; el carro de un anuncio llega como marca, modelo y año. */
export function partsSearchQuery(
  category: string | null,
  filters: PartsFilters,
  listingCar: { make: string | null; model: string | null; year: number | null } | null,
  pageSize = 24,
) {
  return {
    category,
    q: filters.q || undefined,
    size: filters.size,
    car: filters.car,
    make: filters.car ? undefined : listingCar?.make ?? undefined,
    model: filters.car ? undefined : listingCar?.model ?? undefined,
    year: filters.car ? undefined : listingCar?.year ?? undefined,
    compatible: filters.compatible || undefined,
    brand: filters.brands,
    condition: filters.conditions,
    usage: filters.usages,
    delivery: filters.deliveries,
    province: filters.provinces,
    warranty: filters.warranty || undefined,
    attr: filters.attrs,
    priceMin: filters.priceMin,
    priceMax: filters.priceMax,
    sort: filters.sort === 'RELEVANCE' ? undefined : filters.sort,
    page: filters.page,
    pageSize,
  };
}

export function usePartsSearch(
  category: string | null,
  filters: PartsFilters,
  listingCar: { make: string | null; model: string | null; year: number | null } | null,
  enabled = true,
) {
  const client = useApiClient();
  const query = partsSearchQuery(category, filters, listingCar);
  return useQuery({
    queryKey: ['parts', 'search', query],
    queryFn: () => client.get<PartsSearchResult>('/parts/products', query),
    enabled,
    placeholderData: (previous) => previous,
  });
}

export function usePartsProduct(id: string | null, car: string | null) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['parts', 'product', id, car],
    queryFn: () => client.get<PartsOffer>('/parts/products/' + seg(id ?? ''), { car }),
    enabled: Boolean(id),
  });
}

/** Productos del carrito al día (precio, existencias y entregas de la tienda). */
export function usePartsProducts(ids: Uuid[]) {
  const client = useApiClient();
  return useQueries({
    queries: ids.map((id) => ({
      queryKey: ['parts', 'product', id, null],
      queryFn: () => client.get<PartsOffer>('/parts/products/' + seg(id), { car: null }),
      retry: false,
    })),
  });
}

export function usePartsContext(listingId: string | null, signedIn: boolean) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['parts', 'context', listingId, signedIn],
    queryFn: () => client.get<PartsContext>('/parts/context', { listingId }),
  });
}

export function useMyPartsOrders(enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['parts', 'my-orders'],
    queryFn: () => client.get<PartsOrder[]>('/me/parts/orders'),
    enabled,
  });
}

function usePartsMutation<A, R>(fn: (args: A) => Promise<R>) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: fn,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['parts'] }),
  });
}

export function usePlacePartsOrder() {
  const client = useApiClient();
  return usePartsMutation((body: PlaceOrderRequest) => client.post<PartsOrder>('/me/parts/orders', body));
}

export function usePlacePartsPurchase() {
  const client = useApiClient();
  return usePartsMutation((body: PlacePurchaseRequest) => client.post<PartsPurchase>('/me/parts/orders/purchase', body));
}

export function useMyPartsOrderAction() {
  const client = useApiClient();
  return usePartsMutation(({ id, action, reason }: { id: Uuid; action: 'cancel' | 'return'; reason?: string }) =>
    client.post<PartsOrder>('/me/parts/orders/' + seg(id) + '/' + action, { reason: reason || null }),
  );
}

export function useApplyStore() {
  const client = useApiClient();
  return usePartsMutation((body: StoreProfileRequest) => client.post<PartsStore>('/parts/stores', body));
}

export function useMyStoreApplications(enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['parts', 'applications'],
    queryFn: () => client.get<PartsStore[]>('/parts/stores/mine'),
    enabled,
  });
}

// ---------- Panel de la tienda (rol STORE) ----------

const STORE = '/store-portal';

export function useMyPartsStore() {
  const client = useApiClient();
  return useQuery({ queryKey: ['parts', 'store', 'me'], queryFn: () => client.get<PartsStore>(STORE + '/me') });
}

export function useSaveMyPartsStore() {
  const client = useApiClient();
  return usePartsMutation((body: { profile: StoreProfileRequest; payInStore: boolean }) =>
    client.put<PartsStore>(STORE + '/me', body),
  );
}

export function useStoreCategories() {
  const client = useApiClient();
  return useQuery({ queryKey: ['parts', 'store', 'categories'], queryFn: () => client.get<PartsCategory[]>(STORE + '/categories') });
}

export function useStoreBrands() {
  const client = useApiClient();
  return useQuery({ queryKey: ['parts', 'store', 'brands'], queryFn: () => client.get<PartsBrand[]>(STORE + '/brands') });
}

export function useStoreOffers() {
  const client = useApiClient();
  return useQuery({ queryKey: ['parts', 'store', 'offers'], queryFn: () => client.get<PartsOffer[]>(STORE + '/offers') });
}

export function useSaveStoreOffer() {
  const client = useApiClient();
  return usePartsMutation(({ id, body }: { id?: Uuid; body: SaveOfferRequest }) =>
    id ? client.put<PartsOffer>(STORE + '/offers/' + seg(id), body) : client.post<PartsOffer>(STORE + '/offers', body),
  );
}

export function usePauseStoreOffer() {
  const client = useApiClient();
  return usePartsMutation(({ id, paused }: { id: Uuid; paused: boolean }) =>
    client.post<PartsOffer>(STORE + '/offers/' + seg(id) + (paused ? '/pause' : '/activate')),
  );
}

export function useUploadStorePhoto() {
  const client = useApiClient();
  return useMutation({
    mutationFn: (body: { fileName: string; contentBase64: string }) => client.post<{ url: string }>(STORE + '/photos', body),
  });
}

export function useImportStoreOffers() {
  const client = useApiClient();
  return usePartsMutation((body: { csv: string; apply: boolean }) =>
    client.post<OfferImportResult>(STORE + '/offers/import', body),
  );
}

export function useStoreOrders(status: OrderStatus | '') {
  const client = useApiClient();
  return useQuery({
    queryKey: ['parts', 'store', 'orders', status],
    queryFn: () => client.get<PartsOrder[]>(STORE + '/orders', { status: status || undefined }),
  });
}

export type StoreOrderAction = 'confirm' | 'reject' | 'deliver' | 'cancel' | 'return';

export function useStoreOrderAction() {
  const client = useApiClient();
  return usePartsMutation(({ id, action, body }: { id: Uuid; action: StoreOrderAction; body?: unknown }) =>
    client.post<PartsOrder>(STORE + '/orders/' + seg(id) + '/' + action, body ?? {}),
  );
}

export function useStorePendingAccount() {
  const client = useApiClient();
  return useQuery({ queryKey: ['parts', 'store', 'pending'], queryFn: () => client.get<PendingAccount>(STORE + '/account/pending') });
}

export function useStoreSettlements() {
  const client = useApiClient();
  return useQuery({ queryKey: ['parts', 'store', 'settlements'], queryFn: () => client.get<StoreSettlement[]>(STORE + '/settlements') });
}

// ---------- Backoffice ----------

const BO = '/backoffice/parts';

export function usePartsSummary() {
  const client = useApiClient();
  return useQuery({ queryKey: ['parts', 'bo', 'summary'], queryFn: () => client.get<PartsSummary>(BO + '/summary') });
}

export function useAdminPartsCategories() {
  const client = useApiClient();
  return useQuery({ queryKey: ['parts', 'bo', 'categories'], queryFn: () => client.get<PartsCategory[]>(BO + '/categories') });
}

export function useSavePartsCategory() {
  const client = useApiClient();
  return usePartsMutation(({ id, body }: { id?: Uuid; body: SaveCategoryRequest }) =>
    id ? client.put<PartsCategory>(BO + '/categories/' + seg(id), body) : client.post<PartsCategory>(BO + '/categories', body),
  );
}

export function useAdminPartsStores(status: StoreStatus | '') {
  const client = useApiClient();
  return useQuery({
    queryKey: ['parts', 'bo', 'stores', status],
    queryFn: () => client.get<PartsStore[]>(BO + '/stores', { status: status || undefined }),
  });
}

export function useAdminStoreAction() {
  const client = useApiClient();
  return usePartsMutation(
    ({ id, action, body }: { id: Uuid; action: 'approve' | 'suspend' | 'reactivate' | 'commission' | 'operators'; body?: unknown }) =>
      action === 'commission'
        ? client.put<PartsStore>(BO + '/stores/' + seg(id) + '/commission', body)
        : client.post<PartsStore>(BO + '/stores/' + seg(id) + '/' + action, body ?? {}),
  );
}

export function useAdminPartsOffers(filters: { storeId: string; status: OfferStatus | ''; sponsored: boolean; category: string; page: number }) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['parts', 'bo', 'offers', filters],
    queryFn: () =>
      client.get<Page<PartsOffer>>(BO + '/offers', {
        storeId: filters.storeId || undefined,
        status: filters.status || undefined,
        sponsored: filters.sponsored || undefined,
        category: filters.category || undefined,
        page: filters.page,
        size: 20,
      }),
    placeholderData: (previous) => previous,
  });
}

export function useAdminOfferAction() {
  const client = useApiClient();
  return usePartsMutation(({ id, action, body }: { id: Uuid; action: 'block' | 'unblock' | 'sponsor' | 'unsponsor'; body?: unknown }) => {
    const base = BO + '/offers/' + seg(id);
    if (action === 'sponsor') return client.put<PartsOffer>(base + '/sponsorship', body);
    if (action === 'unsponsor') return client.delete<PartsOffer>(base + '/sponsorship');
    return client.post<PartsOffer>(base + '/' + action, body ?? {});
  });
}

export function useAdminPartsBrands() {
  const client = useApiClient();
  return useQuery({ queryKey: ['parts', 'bo', 'brands'], queryFn: () => client.get<PartsBrand[]>(BO + '/brands') });
}

export function useSavePartsBrand() {
  const client = useApiClient();
  return usePartsMutation(({ id, body }: { id?: Uuid; body: { name: string; active: boolean; sortOrder: number } }) =>
    id ? client.put<PartsBrand>(BO + '/brands/' + seg(id), body) : client.post<PartsBrand>(BO + '/brands', body),
  );
}

export function useUploadPartsBrandLogo() {
  const client = useApiClient();
  return usePartsMutation(({ id, fileName, contentBase64 }: { id: Uuid; fileName: string; contentBase64: string }) =>
    client.post<PartsBrand>(BO + '/brands/' + seg(id) + '/logo', { fileName, contentBase64 }),
  );
}

export function useSwitchPartsBrandLogo() {
  const client = useApiClient();
  return usePartsMutation(({ id, enabled }: { id: Uuid; enabled: boolean }) =>
    client.put<PartsBrand>(BO + '/brands/' + seg(id) + '/logo', { enabled }),
  );
}

export function useAdminPartsOrders(filters: { storeId: string; status: OrderStatus | ''; page: number }) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['parts', 'bo', 'orders', filters],
    queryFn: () =>
      client.get<Page<PartsOrder>>(BO + '/orders', {
        storeId: filters.storeId || undefined,
        status: filters.status || undefined,
        page: filters.page,
        size: 20,
      }),
    placeholderData: (previous) => previous,
  });
}

export function useAdminPartsOrderAction() {
  const client = useApiClient();
  return usePartsMutation(({ id, action, body }: { id: Uuid; action: 'return' | 'refund'; body: unknown }) =>
    client.post<PartsOrder>(BO + '/orders/' + seg(id) + '/' + action, body),
  );
}

export function useAdminStoreSettlements(period: string, storeId: string) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['parts', 'bo', 'settlements', period, storeId],
    queryFn: () => client.get<StoreSettlement[]>(BO + '/settlements', { period: period || undefined, storeId: storeId || undefined }),
  });
}

export function useAdminStoreSettlement(id: string | null) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['parts', 'bo', 'settlement', id],
    queryFn: () => client.get<StoreSettlement>(BO + '/settlements/' + seg(id ?? '')),
    enabled: Boolean(id),
  });
}

export function useGenerateStoreSettlements() {
  const client = useApiClient();
  return usePartsMutation((period: string) =>
    client.post<StoreSettlement[]>(BO + '/settlements?period=' + encodeURIComponent(period)),
  );
}

export function useMarkStoreSettlementPaid() {
  const client = useApiClient();
  return usePartsMutation(({ id, body }: { id: Uuid; body: { transferReference: string; transferDate: string; note?: string } }) =>
    client.post<StoreSettlement>(BO + '/settlements/' + seg(id) + '/paid', body),
  );
}

export function useStoreSettlementCsv(scope: 'store' | 'admin') {
  const client = useApiClient();
  return useMutation({
    mutationFn: (id: Uuid) => client.blob((scope === 'store' ? STORE : BO) + '/settlements/' + seg(id) + '/csv'),
  });
}

/** Periodos de liquidación cerrados más recientes (quincenas: 2026-12-1 = 1-15, 2026-12-2 = 16-fin). */
export function recentSettlementPeriods(today: Date, count = 6): string[] {
  const periods: string[] = [];
  let year = today.getFullYear();
  let month = today.getMonth() + 1;
  let half = today.getDate() <= 15 ? 1 : 2;
  for (let index = 0; index < count; index++) {
    if (half === 2) {
      half = 1;
    } else {
      half = 2;
      month -= 1;
      if (month === 0) {
        month = 12;
        year -= 1;
      }
    }
    periods.push(year + '-' + String(month).padStart(2, '0') + '-' + half);
  }
  return periods;
}
