import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient, useSignedIn } from './context';
import type { Page, Uuid } from './types';

// «Servicios para su carro» (add-servicios-carro): detailing, latonería y pintura, wrap y polarizado/PPF de aliados
// verificados, con precio según el tamaño del vehículo, reserva en la agenda del aliado y pago en línea; cotizaciones
// con fotos (latonería) o color y acabado (wrap); packs mixtos de productos y servicios en un solo cobro.

/** Pestañas públicas de /servicios, en orden. INSTALLATION y PHOTO_SESSION se reservan desde productos y packs. */
export const SERVICE_TABS = ['DETAILING', 'BODY_PAINT', 'WRAP', 'TINT_PPF', 'MAINTENANCE'] as const;
export const SERVICE_CATEGORIES = [...SERVICE_TABS, 'INSTALLATION', 'PHOTO_SESSION'] as const;
export type ServiceCategory = (typeof SERVICE_CATEGORIES)[number];
export type ServiceTab = (typeof SERVICE_TABS)[number];

/** Tamaños de precio; LARGE es «SUV grande o pickup». */
export const VEHICLE_SIZES = ['COMPACT', 'SEDAN', 'SUV', 'LARGE', 'VAN'] as const;
export type VehicleSize = (typeof VEHICLE_SIZES)[number];

export const WRAP_FINISHES = ['GLOSS', 'SATIN', 'MATTE'] as const;
export type WrapFinish = (typeof WRAP_FINISHES)[number];

/** Slug de la dirección de cada pestaña (/servicios/latoneria-y-pintura). */
export const SERVICE_TAB_SLUGS: Record<ServiceTab, string> = {
  DETAILING: 'detailing',
  BODY_PAINT: 'latoneria-y-pintura',
  WRAP: 'wrap-y-vinil',
  TINT_PPF: 'polarizado-y-ppf',
  // add-costo-de-uso: mantenimiento mecánico de talleres aliados (cambio de aceite, frenos, afinamiento...).
  MAINTENANCE: 'mantenimiento',
};

export function serviceTabFromSlug(slug: string | undefined | null): ServiceTab | null {
  const found = (Object.entries(SERVICE_TAB_SLUGS) as [ServiceTab, string][]).find(([, value]) => value === slug);
  return found ? found[0] : null;
}

/** Las de latonería y wrap se cotizan antes; las demás se reservan directo. */
export function isQuoted(category: string): boolean {
  return category === 'BODY_PAINT' || category === 'WRAP';
}

export interface ServiceVehicle {
  source: 'GARAGE' | 'LISTING' | 'MANUAL' | 'NONE';
  garageCarId: Uuid | null;
  listingId: Uuid | null;
  title: string | null;
  size: VehicleSize | null;
  /** true si el aliado ya confirmó el tamaño al recibir el carro: el cliente no lo puede cambiar. Opcional: backends anteriores no lo envían. */
  sizeVerified?: boolean;
  bodyType: string | null;
  photoUrl: string | null;
  color: string | null;
  drivetrain: string | null;
}

export interface ServicePartner {
  id: Uuid;
  name: string;
  kind: string;
  province: string;
  address: string;
  distanceKm: number | null;
  rating: number | null;
  ratingCount: number;
}

export interface ServicePrice {
  size: VehicleSize;
  amount: number;
}

export interface ServiceColor {
  hex: string;
  name: string;
}

export interface ServiceCard {
  id: Uuid;
  category: ServiceCategory;
  mode: 'BOOK' | 'QUOTE';
  status: 'ACTIVE' | 'PAUSED';
  title: string;
  summary: string | null;
  includes: string[];
  warranty: string | null;
  durationMinutes: number;
  partner: ServicePartner | null;
  prices: ServicePrice[];
  priceForSize: number | null;
  fromPrice: number | null;
  mobileAvailable: boolean;
  mobileSurcharge: number | null;
  colors: ServiceColor[];
  finishes: WrapFinish[];
  installCategories: string[];
  nextSlot: string | null;
  /** Precio con el descuento de vendedor (detailing con anuncio publicado), si aplica. */
  sellerPrice: number | null;
  /** Qué mantenimiento es; solo en la categoría MAINTENANCE. Opcional: backends anteriores no lo envían. */
  maintenanceKind?: string | null;
}

export interface ServiceInfo {
  /** Texto informativo del polarizado que carga el ADMIN con su fuente; vacío por defecto. */
  tintInfoText: string | null;
  tintInfoSource: string | null;
  quoteResponseHours: number;
  sellerDiscountPct: number;
}

export interface SellerOffer {
  pct: number;
  service: ServiceCard;
  price: number;
  discountedPrice: number;
}

export interface ServiceListing {
  category: ServiceTab;
  vehicle: ServiceVehicle;
  categories: { category: ServiceTab; count: number }[];
  services: ServiceCard[];
  info: ServiceInfo;
  sellerOffer: SellerOffer | null;
}

export interface ServiceSlot {
  startsAt: string;
  endsAt: string;
  remaining: number;
}

export interface ServiceAvailability {
  serviceId: Uuid;
  date: string;
  slots: ServiceSlot[];
}

export interface PackProduct {
  offerId: Uuid;
  title: string;
  storeName: string;
  photoUrl: string | null;
  quantity: number;
  unitPrice: number;
  lineTotal: number;
  discount: number;
  available: boolean;
}

export interface PackService {
  service: ServiceCard | null;
  price: number | null;
  discount: number;
  available: boolean;
}

export interface ServicePack {
  id: Uuid;
  name: string;
  description: string | null;
  discountPct: number;
  size: VehicleSize | null;
  targetBodyTypes: string[];
  products: PackProduct[];
  services: PackService[];
  listTotal: number;
  discount: number;
  total: number;
  available: boolean;
}

export interface Installation {
  service: ServiceCard;
  price: number | null;
  offerId: Uuid;
  productTitle: string;
}

export interface ServiceContact {
  name: string | null;
  phone: string | null;
  email: string | null;
}

export const BOOKING_STATUSES = ['PENDING_PAYMENT', 'CONFIRMED', 'COMPLETED', 'CANCELLED', 'EXPIRED', 'NO_SHOW'] as const;
export type BookingStatus = (typeof BOOKING_STATUSES)[number];

export interface ServiceBooking {
  id: Uuid;
  code: string;
  status: BookingStatus;
  category: ServiceCategory;
  serviceId: Uuid;
  serviceTitle: string;
  partner: ServicePartner | null;
  vehicleTitle: string | null;
  size: VehicleSize;
  /** El tamaño lo declaró el cliente y nadie lo ha confirmado. Opcional: backends anteriores no lo envían. */
  sizeDeclaredByCustomer?: boolean;
  /** Tras cancelar: monto que se devuelve y descuento de paquete que se pierde. Opcionales. */
  refundAmount?: number | null;
  packDiscountLost?: number | null;
  startsAt: string;
  endsAt: string;
  mobile: boolean;
  address: string | null;
  wrapColor: string | null;
  wrapFinish: string | null;
  price: number;
  surcharge: number;
  discount: number;
  discountReason: 'PACK' | 'SELLER' | null;
  total: number;
  currency: string;
  purchaseId: Uuid | null;
  kitId: Uuid | null;
  quoteId: Uuid | null;
  chargeStatus: string | null;
  checkoutUrl: string | null;
  cancellable: boolean;
  rating: number | null;
  ratingComment: string | null;
  createdAt: string;
  /** Solo para el aliado y el backoffice. */
  commission: number | null;
  partnerPayout: number | null;
  customer: ServiceContact | null;
}

export interface ServicePurchase {
  purchaseId: Uuid;
  bookings: ServiceBooking[];
  servicesTotal: number;
  productsTotal: number;
  discount: number;
  total: number;
  checkoutUrl: string | null;
}

export interface ServicePhoto {
  mediaId: Uuid;
  url: string | null;
}

export interface PartnerQuoteView {
  id: Uuid;
  status: 'PENDING' | 'ANSWERED' | 'DECLINED' | 'EXPIRED' | 'ACCEPTED' | 'NOT_CHOSEN';
  partner: ServicePartner | null;
  price: number | null;
  workDays: number | null;
  warranty: string | null;
  note: string | null;
  answeredAt: string | null;
  /** Servicio del aliado cuya agenda se ofrece al aceptar. */
  serviceId: Uuid | null;
}

export type QuoteRequestStatus = 'OPEN' | 'BOOKED' | 'CLOSED' | 'CANCELLED';

export interface QuoteRequestView {
  id: Uuid;
  code: string;
  status: QuoteRequestStatus;
  category: 'BODY_PAINT' | 'WRAP';
  serviceId: Uuid | null;
  serviceTitle: string | null;
  description: string;
  photos: ServicePhoto[];
  vehicleTitle: string | null;
  size: VehicleSize;
  placeName: string | null;
  wrapColor: string | null;
  wrapColorHex: string | null;
  wrapFinish: WrapFinish | null;
  damageLabel: string | null;
  inspectionId: Uuid | null;
  respondBy: string;
  createdAt: string;
  bookingId: Uuid | null;
  sent: number;
  answered: number;
  quotes: PartnerQuoteView[];
}

export interface InboxRequest {
  id: Uuid;
  code: string;
  category: 'BODY_PAINT' | 'WRAP';
  description: string;
  photos: ServicePhoto[];
  vehicleTitle: string | null;
  size: VehicleSize;
  placeName: string | null;
  wrapColor: string | null;
  wrapColorHex: string | null;
  wrapFinish: WrapFinish | null;
  damageLabel: string | null;
  respondBy: string;
  createdAt: string;
  open: boolean;
}

export interface InboxItem {
  quoteId: Uuid;
  status: PartnerQuoteView['status'];
  partnerId: Uuid;
  partnerName: string | null;
  distanceKm: number | null;
  price: number | null;
  workDays: number | null;
  warranty: string | null;
  note: string | null;
  request: InboxRequest;
}

export interface InspectionDamage {
  findingId: Uuid;
  panel: string;
  damageType: string;
  severity: string;
  costMin: number | null;
  costMax: number | null;
  photos: ServicePhoto[];
}

export interface PartnerServiceSummary {
  id: Uuid;
  name: string;
  kind: string;
  active: boolean;
  categories: ServiceCategory[];
}

export interface PartnerServiceCatalog {
  partners: PartnerServiceSummary[];
  services: ServiceCard[];
}

export interface ServiceSettings {
  commissionPct: Partial<Record<ServiceCategory, number>>;
  defaultCommissionPct: number;
  quoteResponseHours: number;
  quoteRadiusKm: number;
  quoteMaxPartners: number;
  sellerDiscountPct: number;
  tintInfoText: string | null;
  tintInfoSource: string | null;
}

export interface ServiceSuggestions {
  vehicle: ServiceVehicle;
  services: ServiceCard[];
}

/** El vehículo de los precios: un carro de Mi Garaje (solo su dueño), un anuncio publicado o un tamaño elegido. */
export interface VehicleRef {
  garageCarId?: Uuid | null;
  listingId?: Uuid | null;
  size?: VehicleSize | null;
}

export interface BookRequest {
  serviceId: Uuid;
  startsAt: string;
  vehicle: VehicleRef;
  mobile: boolean;
  address?: string | null;
}

export interface SlotChoice {
  serviceId: Uuid;
  startsAt: string;
  mobile?: boolean;
  address?: string | null;
}

export interface PurchaseRequest {
  kitId?: Uuid | null;
  offerId?: Uuid | null;
  quantity?: number | null;
  services: SlotChoice[];
  vehicle: VehicleRef;
  preferredDate?: string | null;
}

export interface CreateQuoteRequest {
  category: 'BODY_PAINT' | 'WRAP';
  serviceId?: Uuid | null;
  description: string;
  photos: Uuid[];
  vehicle: VehicleRef;
  placeCode?: string | null;
  wrapColorHex?: string | null;
  wrapFinish?: WrapFinish | null;
  inspectionId?: Uuid | null;
  findingId?: Uuid | null;
}

export interface SaveServiceRequest {
  partnerId?: Uuid | null;
  category: ServiceCategory;
  title: string;
  summary?: string | null;
  includes: string[];
  warranty?: string | null;
  durationMinutes: number;
  prices: Partial<Record<VehicleSize, number>>;
  mobileAvailable: boolean;
  mobileSurcharge?: number | null;
  colors: ServiceColor[];
  finishes: WrapFinish[];
  installCategories: string[];
  sortOrder: number;
  /** Obligatorio (y solo) en la categoría MAINTENANCE. */
  maintenanceKind?: string | null;
}

export type SaveServiceSettings = ServiceSettings;

function vehicleQuery(vehicle: VehicleRef | null | undefined) {
  return {
    garageCarId: vehicle?.garageCarId ?? undefined,
    listingId: vehicle?.listingId ?? undefined,
    size: vehicle?.size ?? undefined,
  };
}

/** Clave estable del vehículo para la caché. */
function vehicleKey(vehicle: VehicleRef | null | undefined, signedIn = false) {
  // Un carro de Mi Garaje solo lo ve su dueño: la consulta se repite cuando llega el token de la sesión.
  return [vehicle?.garageCarId ?? null, vehicle?.listingId ?? null, vehicle?.size ?? null, vehicle?.garageCarId ? signedIn : null];
}

// ---------- Público ----------

export function useServiceListing(category: ServiceTab, vehicle: VehicleRef | null, near: string | null) {
  const client = useApiClient();
  const signedIn = useSignedIn();
  return useQuery({
    queryKey: ['services', 'list', category, ...vehicleKey(vehicle, signedIn), near],
    queryFn: () =>
      client.get<ServiceListing>('/services', { category, ...vehicleQuery(vehicle), near: near ?? undefined }),
    placeholderData: (previous) => previous,
    retry: false,
  });
}

export function useServiceDetail(id: Uuid | undefined, vehicle: VehicleRef | null, near: string | null) {
  const client = useApiClient();
  const signedIn = useSignedIn();
  return useQuery({
    queryKey: ['services', 'detail', id, ...vehicleKey(vehicle, signedIn), near],
    queryFn: () => client.get<ServiceCard>('/services/' + seg(id!), { ...vehicleQuery(vehicle), near: near ?? undefined }),
    enabled: Boolean(id),
    retry: false,
  });
}

export function useServiceAvailability(id: Uuid | null | undefined, date: string | null) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['services', 'availability', id, date],
    queryFn: () => client.get<ServiceAvailability>('/services/' + seg(id!) + '/availability', { date: date ?? undefined }),
    enabled: Boolean(id),
    retry: false,
  });
}

export function useServiceInfo() {
  const client = useApiClient();
  return useQuery({ queryKey: ['services', 'info'], queryFn: () => client.get<ServiceInfo>('/services/info') });
}

export function useServiceVehicle(vehicle: VehicleRef | null) {
  const client = useApiClient();
  const signedIn = useSignedIn();
  return useQuery({
    queryKey: ['services', 'vehicle', ...vehicleKey(vehicle, signedIn)],
    queryFn: () => client.get<ServiceVehicle>('/services/vehicle', vehicleQuery(vehicle)),
    enabled: Boolean(vehicle?.garageCarId || vehicle?.listingId || vehicle?.size),
    retry: false,
  });
}

export function useServicePacks(vehicle: VehicleRef | null) {
  const client = useApiClient();
  const signedIn = useSignedIn();
  return useQuery({
    queryKey: ['services', 'packs', ...vehicleKey(vehicle, signedIn)],
    queryFn: () => client.get<ServicePack[]>('/services/packs', vehicleQuery(vehicle)),
    retry: false,
  });
}

export function useServicePack(id: Uuid | undefined, vehicle: VehicleRef | null) {
  const client = useApiClient();
  const signedIn = useSignedIn();
  return useQuery({
    queryKey: ['services', 'pack', id, ...vehicleKey(vehicle, signedIn)],
    queryFn: () => client.get<ServicePack>('/services/packs/' + seg(id!), vehicleQuery(vehicle)),
    enabled: Boolean(id),
    retry: false,
  });
}

export function useInstallations(offerId: Uuid | null | undefined, vehicle: VehicleRef | null = null) {
  const client = useApiClient();
  const signedIn = useSignedIn();
  return useQuery({
    queryKey: ['services', 'installations', offerId, ...vehicleKey(vehicle, signedIn)],
    queryFn: () =>
      client.get<Installation[]>('/services/installations', {
        offerId: offerId!,
        garageCarId: vehicle?.garageCarId ?? undefined,
        size: vehicle?.size ?? undefined,
      }),
    enabled: Boolean(offerId),
    retry: false,
  });
}

export function useListingServices(listingId: Uuid | null | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['services', 'for-listing', listingId],
    queryFn: () => client.get<ServiceSuggestions>('/services/for-listing/' + seg(listingId!)),
    enabled: Boolean(listingId),
    retry: false,
  });
}

// ---------- Cliente ----------

function useServicesMutation<A, R>(fn: (args: A) => Promise<R>) {
  const queryClient = useQueryClient();
  return useMutation({ mutationFn: fn, onSuccess: () => queryClient.invalidateQueries({ queryKey: ['services'] }) });
}

export function useBookService() {
  const client = useApiClient();
  return useServicesMutation((request: BookRequest) => client.post<ServiceBooking>('/me/services/bookings', request));
}

export function usePurchaseServices() {
  const client = useApiClient();
  return useServicesMutation((request: PurchaseRequest) => client.post<ServicePurchase>('/me/services/purchases', request));
}

export function useMyServiceBookings(enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['services', 'me', 'bookings'],
    queryFn: () => client.get<ServiceBooking[]>('/me/services/bookings'),
    enabled,
  });
}

export function useCancelServiceBooking() {
  const client = useApiClient();
  return useServicesMutation(({ id, reason }: { id: Uuid; reason?: string | null }) =>
    client.post<ServiceBooking>('/me/services/bookings/' + seg(id) + '/cancel', { reason: reason ?? null }),
  );
}

export function useRateServiceBooking() {
  const client = useApiClient();
  return useServicesMutation(({ id, rating, comment }: { id: Uuid; rating: number; comment?: string | null }) =>
    client.post<ServiceBooking>('/me/services/bookings/' + seg(id) + '/rate', { rating, comment: comment ?? null }),
  );
}

export function useRequestQuote() {
  const client = useApiClient();
  return useServicesMutation((request: CreateQuoteRequest) => client.post<QuoteRequestView>('/me/services/quotes', request));
}

export function useMyQuoteRequests(enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['services', 'me', 'quotes'],
    queryFn: () => client.get<QuoteRequestView[]>('/me/services/quotes'),
    enabled,
  });
}

export function useMyQuoteRequest(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['services', 'me', 'quote', id],
    queryFn: () => client.get<QuoteRequestView>('/me/services/quotes/' + seg(id!)),
    enabled: Boolean(id),
    retry: false,
  });
}

export function useCancelQuoteRequest() {
  const client = useApiClient();
  return useServicesMutation((id: Uuid) => client.post<QuoteRequestView>('/me/services/quotes/' + seg(id) + '/cancel'));
}

export function useAcceptQuote() {
  const client = useApiClient();
  return useServicesMutation(({ requestId, quoteId, startsAt }: { requestId: Uuid; quoteId: Uuid; startsAt: string }) =>
    client.post<ServiceBooking>('/me/services/quotes/' + seg(requestId) + '/accept', { quoteId, startsAt }),
  );
}

export function useInspectionDamages(inspectionId: Uuid | null | undefined, enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['services', 'me', 'damages', inspectionId],
    queryFn: () => client.get<InspectionDamage[]>('/me/services/inspection-damages/' + seg(inspectionId!)),
    enabled: Boolean(inspectionId) && enabled,
    retry: false,
  });
}

// ---------- Aliado ----------

const PP = '/partner-portal/services';

export function usePartnerServiceCatalog() {
  const client = useApiClient();
  return useQuery({ queryKey: ['services', 'partner', 'catalog'], queryFn: () => client.get<PartnerServiceCatalog>(PP + '/catalog') });
}

export function useSavePartnerService() {
  const client = useApiClient();
  return useServicesMutation(({ id, request }: { id?: Uuid | null; request: SaveServiceRequest }) =>
    id ? client.put<ServiceCard>(PP + '/catalog/' + seg(id), request) : client.post<ServiceCard>(PP + '/catalog', request),
  );
}

export function useTogglePartnerService() {
  const client = useApiClient();
  return useServicesMutation(({ id, active }: { id: Uuid; active: boolean }) =>
    client.post<ServiceCard>(PP + '/catalog/' + seg(id) + (active ? '/activate' : '/pause')),
  );
}

export function usePartnerServiceBookings(from: string | null = null) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['services', 'partner', 'bookings', from],
    queryFn: () => client.get<ServiceBooking[]>(PP + '/bookings', { from: from ?? undefined }),
  });
}

export function usePartnerBookingAction() {
  const client = useApiClient();
  return useServicesMutation(({ id, action }: { id: Uuid; action: 'complete' | 'no-show' }) =>
    client.post<ServiceBooking>(PP + '/bookings/' + seg(id) + '/' + action),
  );
}

export function usePartnerQuoteInbox(status: string | null = null) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['services', 'partner', 'quotes', status],
    queryFn: () => client.get<InboxItem[]>(PP + '/quotes', { status: status ?? undefined }),
  });
}

export function usePartnerQuote(quoteId: Uuid | null) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['services', 'partner', 'quote', quoteId],
    queryFn: () => client.get<InboxItem>(PP + '/quotes/' + seg(quoteId!)),
    enabled: Boolean(quoteId),
  });
}

export function useAnswerQuote() {
  const client = useApiClient();
  return useServicesMutation(
    ({ quoteId, price, workDays, warranty, note }: { quoteId: Uuid; price: number; workDays: number; warranty?: string | null; note?: string | null }) =>
      client.post<InboxItem>(PP + '/quotes/' + seg(quoteId) + '/answer', { price, workDays, warranty: warranty ?? null, note: note ?? null }),
  );
}

export function useDeclineQuote() {
  const client = useApiClient();
  return useServicesMutation(({ quoteId, note }: { quoteId: Uuid; note?: string | null }) =>
    client.post<InboxItem>(PP + '/quotes/' + seg(quoteId) + '/decline', { note: note ?? null }),
  );
}

// ---------- Backoffice ----------

const BO = '/backoffice/services';

export function useBoServiceBookings(status: string | null, page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['services', 'bo', 'bookings', status, page],
    queryFn: () => client.get<Page<ServiceBooking>>(BO + '/bookings', { status: status ?? undefined, page, size: 50 }),
  });
}

export function useBoQuoteRequests(status: string | null, page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['services', 'bo', 'quotes', status, page],
    queryFn: () => client.get<Page<QuoteRequestView>>(BO + '/quotes', { status: status ?? undefined, page, size: 50 }),
  });
}

export function useBoServiceCatalog() {
  const client = useApiClient();
  return useQuery({ queryKey: ['services', 'bo', 'catalog'], queryFn: () => client.get<ServiceCard[]>(BO + '/catalog') });
}

export function useBoToggleService() {
  const client = useApiClient();
  return useServicesMutation(({ id, active }: { id: Uuid; active: boolean }) =>
    client.post<ServiceCard>(BO + '/catalog/' + seg(id) + (active ? '/activate' : '/pause')),
  );
}

export function useBoServiceSettings() {
  const client = useApiClient();
  return useQuery({ queryKey: ['services', 'bo', 'settings'], queryFn: () => client.get<ServiceSettings>(BO + '/settings') });
}

export function useSaveServiceSettings() {
  const client = useApiClient();
  return useServicesMutation((request: SaveServiceSettings) => client.put<ServiceSettings>(BO + '/settings', request));
}

// ---------- Utilidades ----------

/** Tamaño elegido a mano en la dirección (?tamano=suv-grande). */
export const SIZE_SLUGS: Record<VehicleSize, string> = {
  COMPACT: 'compacto',
  SEDAN: 'sedan',
  SUV: 'suv',
  LARGE: 'suv-grande',
  VAN: 'van',
};

export function sizeFromSlug(slug: string | null | undefined): VehicleSize | null {
  const found = (Object.entries(SIZE_SLUGS) as [VehicleSize, string][]).find(([, value]) => value === slug);
  return found ? found[0] : null;
}

/** Duración legible: «3 h», «1 día de trabajo». */
export function durationParts(minutes: number): { days: number; hours: number; minutes: number } {
  if (minutes >= 1440) return { days: Math.round(minutes / 1440), hours: 0, minutes: 0 };
  return { days: 0, hours: Math.floor(minutes / 60), minutes: minutes % 60 };
}

/** La cotización más barata entre las respondidas (para resaltarla); null si no hay. */
export function bestQuote(quotes: PartnerQuoteView[]): PartnerQuoteView | null {
  return quotes
    .filter((quote) => quote.price !== null && (quote.status === 'ANSWERED' || quote.status === 'ACCEPTED'))
    .reduce<PartnerQuoteView | null>((best, quote) => (best === null || (quote.price ?? 0) < (best.price ?? 0) ? quote : best), null);
}
