import { useMutation, useQuery, useQueryClient, type QueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import { DEFAULT_PAGE_SIZE, queryKeys } from './hooks';
import { promotionKeys } from './promotion';
import type {
  AvailabilityLink,
  AvailabilityResult,
  ImportReport,
  ListingDetail,
  ListingStats,
  ListingSummary,
  Notification,
  NotificationPreferences,
  Page,
  ParsedListing,
  Promotion,
  PromotionCredit,
  Referral,
  RoundupTheme,
  SavedSearch,
  SocialNetwork,
  SocialPost,
  SoldVia,
  Uuid,
} from './types';

// Captacion de mercado (add-captacion-mercado): vigencia hasta la venta, notificaciones, favoritos, alertas de
// busqueda, estadisticas del vendedor, traer inventario, referidos y destacados gratis.

export const marketKeys = {
  notifications: (page: number, unreadOnly: boolean) => ['me', 'notifications', 'list', page, unreadOnly] as const,
  unreadCount: () => ['me', 'notifications', 'unread-count'] as const,
  notificationPreferences: () => ['me', 'notification-preferences'] as const,
  stats: (listingId: Uuid) => ['me', 'listing-stats', listingId] as const,
  favorites: (page: number) => ['me', 'favorites', 'list', page] as const,
  favoriteIds: () => ['me', 'favorites', 'ids'] as const,
  savedSearches: () => ['me', 'saved-searches'] as const,
  referral: () => ['me', 'referral'] as const,
  promotionCredits: () => ['me', 'promotion-credits'] as const,
  availability: (token: string) => ['listing-availability', token] as const,
};

/** La campana consulta el contador cada 60 s. */
export const NOTIFICATION_POLL_MS = 60_000;
/** Pregunta «¿sigue disponible?» en Mis anuncios cuando la ultima confirmacion tiene mas de 25 dias. */
export const AVAILABILITY_PROMPT_DAYS = 25;
/** El rotulo «Bajó de precio» se muestra 14 dias. */
export const PRICE_DROP_BADGE_DAYS = 14;
/** Por encima de este porcentaje sobre el centro del rango se sugiere bajar el precio. */
export const PRICE_NUDGE_THRESHOLD = 5;

const DAY_MS = 24 * 60 * 60 * 1000;

// ---------- Logica pura (probada con Vitest) ----------

/** Solo rutas internas del portal: empiezan con '/' y no con '//' (ni '/\'), para no abrir otro sitio. */
export function safeNotificationLink(link: string | null | undefined): string | null {
  if (typeof link !== 'string') return null;
  const value = link.trim();
  if (!value.startsWith('/') || value.startsWith('//') || value.startsWith('/\\')) return null;
  // Sin caracteres de control (un salto de linea podria esconder otra ruta).
  // eslint-disable-next-line no-control-regex
  if (/[\u0000-\u001f\u007f]/.test(value)) return null;
  return value;
}

function daysSince(iso: string | null | undefined, now: Date): number | null {
  if (!iso) return null;
  const time = Date.parse(iso);
  if (Number.isNaN(time)) return null;
  return (now.getTime() - time) / DAY_MS;
}

/** true si el rotulo «Bajó de precio» aplica: hay precio anterior mayor y la baja tiene menos de 14 dias. */
export function hasRecentPriceDrop(
  listing: Pick<ListingSummary, 'price' | 'previousPrice' | 'priceDroppedAt'>,
  now: Date = new Date(),
): boolean {
  const days = daysSince(listing.priceDroppedAt, now);
  if (days === null || days < 0 || days > PRICE_DROP_BADGE_DAYS) return false;
  return typeof listing.previousPrice === 'number' && listing.previousPrice > listing.price;
}

/** Fecha de referencia de la vigencia: la ultima confirmacion o, si no hay, la publicacion. */
export function availabilityReference(
  listing: Pick<ListingSummary, 'availabilityConfirmedAt' | 'publishedAt'>,
): string | null {
  return listing.availabilityConfirmedAt ?? listing.publishedAt ?? null;
}

/** Mostrar «¿Sigue disponible?» en un anuncio publicado cuya referencia tiene mas de 25 dias. */
export function needsAvailabilityCheck(
  listing: Pick<ListingSummary, 'status' | 'availabilityConfirmedAt' | 'publishedAt'>,
  now: Date = new Date(),
): boolean {
  if (listing.status !== 'PUBLISHED') return false;
  const days = daysSince(availabilityReference(listing), now);
  return days !== null && days > AVAILABILITY_PROMPT_DAYS;
}

export interface PriceNudge {
  /** Porcentaje redondeado sobre el centro del rango. */
  percent: number;
  /** Personas que lo guardaron (se les avisa si baja). */
  favorites: number;
  /** Precio del centro del rango, como referencia. */
  target: number | null;
}

/** Sugerencia de rebaja: solo si el precio esta mas de 5 % arriba del centro del rango recomendado. */
export function priceNudge(
  stats: Pick<ListingStats, 'pricePosition' | 'favorites' | 'priceMin' | 'priceMax'>,
): PriceNudge | null {
  const position = stats.pricePosition;
  if (typeof position !== 'number' || !Number.isFinite(position) || position <= PRICE_NUDGE_THRESHOLD) return null;
  const target =
    typeof stats.priceMin === 'number' && typeof stats.priceMax === 'number'
      ? Math.round((stats.priceMin + stats.priceMax) / 2)
      : null;
  return { percent: Math.round(position), favorites: Math.max(0, stats.favorites), target };
}

/** Parametros de /search que no forman parte de una alerta. */
const NOT_SAVED = new Set(['page', 'size', 'sort']);

/** URL de la busqueda → params de la alerta (claves ordenadas, valores sin vacios). */
export function searchParamsToSaved(params: URLSearchParams): Record<string, string[]> {
  const result: Record<string, string[]> = {};
  for (const key of Array.from(new Set(params.keys())).sort()) {
    if (NOT_SAVED.has(key)) continue;
    const values = params.getAll(key).filter((value) => value.trim() !== '');
    if (values.length > 0) result[key] = values;
  }
  return result;
}

/** params de la alerta → URL de la busqueda («Ver resultados»). Ignora valores que no son texto. */
export function savedToSearchParams(saved: Record<string, unknown> | null | undefined): URLSearchParams {
  const params = new URLSearchParams();
  if (!saved || typeof saved !== 'object') return params;
  for (const key of Object.keys(saved).sort()) {
    if (NOT_SAVED.has(key)) continue;
    const raw = saved[key];
    const values = Array.isArray(raw) ? raw : [raw];
    for (const value of values) {
      if (typeof value === 'string' && value.trim() !== '') params.append(key, value);
      else if (typeof value === 'number' || typeof value === 'boolean') params.append(key, String(value));
    }
  }
  return params;
}

/** Columnas del CSV de carga masiva de agencias (design D6). */
export const DEALER_CSV_COLUMNS = [
  'placa',
  'precio',
  'moneda',
  'km',
  'provincia',
  'canton',
  'transmision',
  'titulo',
  'descripcion',
  'negociable',
] as const;

/** Limites de la carga masiva. */
export const DEALER_CSV_MAX_BYTES = 1024 * 1024;
export const DEALER_CSV_MAX_ROWS = 200;

function csvCell(value: string): string {
  return /[",\r\n]/.test(value) ? '"' + value.replace(/"/g, '""') + '"' : value;
}

/** Plantilla: encabezado y una fila de ejemplo. Fin de linea CRLF para que Excel la abra bien. */
export function dealerCsvTemplate(): string {
  const example = [
    'BCD123',
    '8500000',
    'CRC',
    '85000',
    'San José',
    'Escazú',
    'Automática',
    'Toyota Corolla 2018',
    'Único dueño, mantenimientos en agencia',
    'true',
  ];
  return [DEALER_CSV_COLUMNS.join(','), example.map(csvCell).join(',')].join('\r\n') + '\r\n';
}

/** Blob descargable de la plantilla (con BOM para que Excel lea las tildes). */
export function dealerCsvTemplateBlob(): Blob {
  return new Blob(['﻿' + dealerCsvTemplate()], { type: 'text/csv;charset=utf-8' });
}

/** Lineas de datos (sin encabezado ni lineas vacias), para avisar antes de enviar. */
export function csvDataRowCount(text: string): number {
  const lines = text.split(/\r?\n/).filter((line) => line.trim() !== '');
  return Math.max(0, lines.length - 1);
}

/** Nombre sugerido de una alerta con los filtros principales. */
export function defaultSavedSearchName(params: URLSearchParams, fallback: string): string {
  const parts: string[] = [];
  const q = params.get('q');
  if (q) parts.push(q.trim());
  parts.push(...params.getAll('brand'));
  for (const model of params.getAll('model')) parts.push(model.includes(':') ? model.split(':')[1] : model);
  const yearFrom = params.get('yearFrom');
  const yearTo = params.get('yearTo');
  if (yearFrom || yearTo) parts.push([yearFrom ?? '', yearTo ?? ''].join('–'));
  const name = parts.filter(Boolean).join(' ').trim();
  return (name || fallback).slice(0, 80);
}

// ---------- Notificaciones ----------

export function useUnreadNotificationCount(enabled: boolean) {
  const client = useApiClient();
  return useQuery({
    queryKey: marketKeys.unreadCount(),
    queryFn: () => client.get<{ count: number }>('/me/notifications/unread-count'),
    enabled,
    refetchInterval: enabled ? NOTIFICATION_POLL_MS : false,
    retry: false,
  });
}

export function useNotifications(page: number, options: { unreadOnly?: boolean; size?: number; enabled?: boolean } = {}) {
  const client = useApiClient();
  const unreadOnly = options.unreadOnly ?? false;
  return useQuery({
    queryKey: [...marketKeys.notifications(page, unreadOnly), options.size ?? DEFAULT_PAGE_SIZE],
    queryFn: () =>
      client.get<Page<Notification>>('/me/notifications', {
        unreadOnly: unreadOnly || undefined,
        page,
        size: options.size ?? DEFAULT_PAGE_SIZE,
      }),
    enabled: options.enabled ?? true,
    placeholderData: (previous) => previous,
  });
}

function invalidateNotifications(queryClient: QueryClient) {
  void queryClient.invalidateQueries({ queryKey: ['me', 'notifications'] });
}

export function useMarkNotificationRead() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: Uuid) => client.post<void>('/me/notifications/' + seg(id) + '/read'),
    onSuccess: () => invalidateNotifications(queryClient),
  });
}

export function useMarkAllNotificationsRead() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: () => client.post<void>('/me/notifications/read-all'),
    onSuccess: () => invalidateNotifications(queryClient),
  });
}

export function useNotificationPreferences() {
  const client = useApiClient();
  return useQuery({
    queryKey: marketKeys.notificationPreferences(),
    queryFn: () => client.get<NotificationPreferences>('/me/notification-preferences'),
  });
}

export function useUpdateNotificationPreferences() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: NotificationPreferences) =>
      client.put<NotificationPreferences>('/me/notification-preferences', body),
    onSuccess: (data) => queryClient.setQueryData(marketKeys.notificationPreferences(), data),
  });
}

// ---------- Vigencia, venta y precio (dueno) ----------

function useStoreOwnedListing() {
  const queryClient = useQueryClient();
  return (listing: ListingDetail | undefined) => {
    if (listing && listing.id) {
      queryClient.setQueryData(queryKeys.listing(listing.id), listing);
      void queryClient.invalidateQueries({ queryKey: marketKeys.stats(listing.id) });
    }
    void queryClient.invalidateQueries({ queryKey: ['me', 'listings'] });
  };
}

export function useConfirmAvailability() {
  const client = useApiClient();
  const store = useStoreOwnedListing();
  return useMutation({
    mutationFn: (listingId: Uuid) =>
      client.post<ListingDetail>('/listings/' + seg(listingId) + '/availability/confirm'),
    onSuccess: store,
  });
}

export function useReactivateListing() {
  const client = useApiClient();
  const store = useStoreOwnedListing();
  return useMutation({
    mutationFn: (listingId: Uuid) => client.post<ListingDetail>('/listings/' + seg(listingId) + '/reactivate'),
    onSuccess: store,
  });
}

/** Marcar vendido con la respuesta «¿Lo vendió por Motoria?» (opcional). */
export function useSellListing() {
  const client = useApiClient();
  const store = useStoreOwnedListing();
  return useMutation({
    mutationFn: ({ listingId, soldVia }: { listingId: Uuid; soldVia?: SoldVia }) =>
      client.post<ListingDetail>('/listings/' + seg(listingId) + '/sold', soldVia ? { soldVia } : {}),
    onSuccess: store,
  });
}

export function useChangeListingPrice() {
  const client = useApiClient();
  const store = useStoreOwnedListing();
  return useMutation({
    mutationFn: ({ listingId, price }: { listingId: Uuid; price: number }) =>
      client.put<ListingDetail>('/listings/' + seg(listingId) + '/price', { price }),
    onSuccess: store,
  });
}

export function useListingStats(listingId: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: marketKeys.stats(listingId ?? ''),
    queryFn: () => client.get<ListingStats>('/listings/' + seg(listingId ?? '') + '/stats'),
    enabled: Boolean(listingId),
  });
}

// ---------- Enlace de un clic (publico) ----------

/** Solo lee el enlace: un GET nunca cambia nada (los antivirus de correo abren los enlaces). */
export function useAvailabilityLink(token: string | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: marketKeys.availability(token ?? ''),
    queryFn: () => client.get<AvailabilityLink>('/listing-availability/' + seg(token ?? '')),
    enabled: Boolean(token),
    retry: false,
    staleTime: Infinity,
  });
}

export function useAnswerAvailability() {
  const client = useApiClient();
  return useMutation({
    mutationFn: ({ token, soldVia }: { token: string; soldVia?: SoldVia }) =>
      client.post<AvailabilityResult>('/listing-availability/' + seg(token), soldVia ? { soldVia } : {}),
  });
}

// ---------- Traer inventario ----------

export function useParseListingText() {
  const client = useApiClient();
  return useMutation({
    mutationFn: (text: string) => client.post<ParsedListing>('/listings/import/parse', { text }),
  });
}

/** Sube el CSV como texto con Content-Type text/csv. */
export function useDealerImport() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (csv: string) => client.sendText<ImportReport>('POST', '/dealer/listings/import', csv, 'text/csv'),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['me', 'listings'] }),
  });
}

// ---------- Favoritos ----------

export function useFavoriteIds(enabled: boolean) {
  const client = useApiClient();
  return useQuery({
    queryKey: marketKeys.favoriteIds(),
    queryFn: () => client.get<Uuid[]>('/me/favorites/ids'),
    enabled,
    staleTime: 60_000,
  });
}

export function useFavorites(page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: marketKeys.favorites(page),
    queryFn: () => client.get<Page<ListingSummary>>('/me/favorites', { page, size: DEFAULT_PAGE_SIZE }),
    placeholderData: (previous) => previous,
  });
}

/** Agrega o quita un favorito; actualiza la lista de ids al instante y la revierte si falla. */
export function useToggleFavorite() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ listingId, favorite }: { listingId: Uuid; favorite: boolean }) =>
      favorite
        ? client.put<void>('/me/favorites/' + seg(listingId))
        : client.delete<void>('/me/favorites/' + seg(listingId)),
    onMutate: async ({ listingId, favorite }) => {
      await queryClient.cancelQueries({ queryKey: marketKeys.favoriteIds() });
      const previous = queryClient.getQueryData<Uuid[]>(marketKeys.favoriteIds());
      const base = (previous ?? []).filter((id) => id !== listingId);
      queryClient.setQueryData<Uuid[]>(marketKeys.favoriteIds(), favorite ? [...base, listingId] : base);
      return { previous };
    },
    onError: (_error, _variables, context) => {
      if (context) queryClient.setQueryData(marketKeys.favoriteIds(), context.previous);
    },
    onSettled: () => void queryClient.invalidateQueries({ queryKey: ['me', 'favorites'] }),
  });
}

// ---------- Alertas de busqueda ----------

export function useSavedSearches(enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: marketKeys.savedSearches(),
    queryFn: () => client.get<SavedSearch[]>('/me/saved-searches'),
    enabled,
  });
}

export function useCreateSavedSearch() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: { name: string; params: Record<string, string[]> }) =>
      client.post<SavedSearch>('/me/saved-searches', body),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: marketKeys.savedSearches() }),
  });
}

export function useUpdateSavedSearch() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, ...body }: { id: Uuid; name?: string; active?: boolean }) =>
      client.put<SavedSearch>('/me/saved-searches/' + seg(id), body),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: marketKeys.savedSearches() }),
  });
}

export function useDeleteSavedSearch() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: Uuid) => client.delete<void>('/me/saved-searches/' + seg(id)),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: marketKeys.savedSearches() }),
  });
}

// ---------- Referidos y destacados gratis ----------

export function useReferral() {
  const client = useApiClient();
  return useQuery({
    queryKey: marketKeys.referral(),
    queryFn: () => client.get<Referral>('/me/referral'),
  });
}

export function useSetReferrer() {
  const client = useApiClient();
  return useMutation({
    mutationFn: (code: string) => client.post<void>('/me/referral', { code }),
  });
}

export function usePromotionCredits(enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: marketKeys.promotionCredits(),
    queryFn: () => client.get<PromotionCredit[]>('/me/promotion-credits'),
    enabled,
  });
}

export function useRedeemPromotionCredit() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ listingId, creditId }: { listingId: Uuid; creditId: Uuid }) =>
      client.post<Promotion>('/listings/' + seg(listingId) + '/promotions/redeem', { creditId }),
    onSuccess: (_data, variables) => {
      void queryClient.invalidateQueries({ queryKey: marketKeys.promotionCredits() });
      void queryClient.invalidateQueries({ queryKey: promotionKeys.listing(variables.listingId) });
      void queryClient.invalidateQueries({ queryKey: queryKeys.listing(variables.listingId) });
      void queryClient.invalidateQueries({ queryKey: ['me', 'listings'] });
    },
  });
}

// ---------- Backoffice: resumenes para redes ----------

export function useCreateRoundup() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: { theme: RoundupTheme; network: SocialNetwork }) =>
      client.post<SocialPost>('/backoffice/social-posts/roundups', body),
    onSuccess: (post) => {
      if (post && post.id) queryClient.setQueryData(promotionKeys.socialPost(post.id), post);
      void queryClient.invalidateQueries({ queryKey: ['backoffice', 'social-posts'] });
    },
  });
}

