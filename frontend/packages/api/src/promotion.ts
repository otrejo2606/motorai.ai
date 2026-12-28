import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import { DEFAULT_PAGE_SIZE } from './hooks';
import type {
  CreatePromotionRequest,
  ListingSummary,
  Page,
  Promotion,
  PromotionOptions,
  SocialPost,
  SocialPostFilters,
  SocialPostStatus,
  Uuid,
} from './types';

// Destacados pagados y piezas para redes sociales (add-promocion-redes). El destacado se cobra con el flujo de cobros
// de Motoria; las piezas solo salen a la red con la aprobacion de una persona del backoffice.

export const promotionKeys = {
  options: () => ['promotions', 'options'] as const,
  listing: (listingId: Uuid) => ['promotions', 'listing', listingId] as const,
  featured: (limit: number) => ['listings', 'featured', limit] as const,
  socialPosts: (filters: SocialPostFilters) => ['backoffice', 'social-posts', filters] as const,
  socialPost: (id: Uuid) => ['backoffice', 'social-post', id] as const,
};

/** Largo maximo del texto de una pieza (limite de Instagram). */
export const SOCIAL_CAPTION_MAX = 2200;

/** Mientras se generan las imagenes, el detalle se consulta cada 5 s. */
export const SOCIAL_POST_POLL_MS = 5000;

/**
 * Solo URL https absolutas (imagenes publicas y enlace de la publicacion), o http en localhost para el demo local.
 * Cualquier otro esquema (javascript:, data:, http: externo) se descarta aunque llegara de la API.
 */
export function httpsUrl(url: string | null | undefined): string | null {
  if (!url) return null;
  try {
    const parsed = new URL(url);
    if (parsed.protocol === 'https:') return parsed.href;
    // Solo el demo local sirve imágenes por http (MinIO en localhost).
    const loopback = parsed.hostname === 'localhost' || parsed.hostname === '127.0.0.1';
    return parsed.protocol === 'http:' && loopback ? parsed.href : null;
  } catch {
    return null;
  }
}

/** Acciones que admite una pieza en su estado (las mismas reglas que el backend). */
export function socialPostActions(post: Pick<SocialPost, 'status' | 'publisher'>) {
  const { status, publisher } = post;
  const publishable = status === 'APPROVED' || status === 'FAILED';
  return {
    editCaption: status === 'DRAFT',
    render: status === 'DRAFT' || status === 'PENDING_RENDER' || status === 'FAILED',
    approve: status === 'DRAFT',
    reject: status === 'DRAFT' || status === 'APPROVED',
    publish: publishable && publisher !== 'manual',
    markPublished: publishable,
  };
}

// ---------- Publico y vendedor ----------

export function usePromotionOptions() {
  const client = useApiClient();
  return useQuery({
    queryKey: promotionKeys.options(),
    queryFn: () => client.get<PromotionOptions>('/promotions/options'),
    staleTime: 60_000,
  });
}

/** Franja de destacados: orden aleatorio del backend (maximo 12). No altera el orden de la busqueda. */
export function useFeaturedListings(limit = 8) {
  const client = useApiClient();
  return useQuery({
    queryKey: promotionKeys.featured(limit),
    queryFn: () => client.get<ListingSummary[]>('/listings/featured', { limit }),
    staleTime: 60_000,
    retry: false,
    refetchOnWindowFocus: false,
  });
}

/** Historial de destacados de un anuncio del vendedor, el mas reciente primero. */
export function useListingPromotions(listingId: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: promotionKeys.listing(listingId ?? ''),
    queryFn: () => client.get<Promotion[]>('/listings/' + seg(listingId ?? '') + '/promotions'),
    enabled: Boolean(listingId),
  });
}

export function useCreatePromotion() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ listingId, body }: { listingId: Uuid; body: CreatePromotionRequest }) =>
      client.post<Promotion>('/listings/' + seg(listingId) + '/promotions', body),
    onSuccess: (_data, variables) =>
      queryClient.invalidateQueries({ queryKey: promotionKeys.listing(variables.listingId) }),
  });
}

// ---------- Backoffice: piezas para redes ----------

export function useSocialPosts(filters: SocialPostFilters) {
  const client = useApiClient();
  return useQuery({
    queryKey: promotionKeys.socialPosts(filters),
    queryFn: () =>
      client.get<Page<SocialPost>>('/backoffice/social-posts', {
        status: filters.status || undefined,
        network: filters.network || undefined,
        page: filters.page ?? 0,
        size: DEFAULT_PAGE_SIZE,
      }),
    placeholderData: (previous) => previous,
  });
}

const RENDERING: readonly SocialPostStatus[] = ['PENDING_RENDER'];

export function useSocialPost(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: promotionKeys.socialPost(id ?? ''),
    queryFn: () => client.get<SocialPost>('/backoffice/social-posts/' + seg(id ?? '')),
    enabled: Boolean(id),
    refetchInterval: (query) =>
      query.state.data && RENDERING.includes(query.state.data.status) ? SOCIAL_POST_POLL_MS : false,
  });
}

/** Guarda la pieza devuelta y refresca la bandeja. */
function useStoreSocialPost() {
  const queryClient = useQueryClient();
  return (post: SocialPost) => {
    if (post && post.id) queryClient.setQueryData(promotionKeys.socialPost(post.id), post);
    void queryClient.invalidateQueries({ queryKey: ['backoffice', 'social-posts'] });
  };
}

export function useCreateSocialPost() {
  const client = useApiClient();
  const store = useStoreSocialPost();
  return useMutation({
    mutationFn: (body: { listingId: Uuid; network: SocialPost['network'] }) =>
      client.post<SocialPost>('/backoffice/social-posts', body),
    onSuccess: store,
  });
}

export function useUpdateSocialPostCaption() {
  const client = useApiClient();
  const store = useStoreSocialPost();
  return useMutation({
    mutationFn: ({ id, caption }: { id: Uuid; caption: string }) =>
      client.put<SocialPost>('/backoffice/social-posts/' + seg(id) + '/caption', { caption }),
    onSuccess: store,
  });
}

function useSocialPostAction(action: 'render' | 'approve' | 'publish') {
  const client = useApiClient();
  const store = useStoreSocialPost();
  return useMutation({
    mutationFn: (id: Uuid) => client.post<SocialPost>('/backoffice/social-posts/' + seg(id) + '/' + action),
    onSuccess: store,
  });
}

/** Vuelve a generar las imagenes en el momento. */
export function useRenderSocialPost() {
  return useSocialPostAction('render');
}

export function useApproveSocialPost() {
  return useSocialPostAction('approve');
}

/** Publica con la API de la red (solo si el publicador no es manual); queda PUBLISHED o FAILED. */
export function usePublishSocialPost() {
  return useSocialPostAction('publish');
}

export function useRejectSocialPost() {
  const client = useApiClient();
  const store = useStoreSocialPost();
  return useMutation({
    mutationFn: ({ id, reason }: { id: Uuid; reason: string }) =>
      client.post<SocialPost>('/backoffice/social-posts/' + seg(id) + '/reject', { reason }),
    onSuccess: store,
  });
}

/** Publicacion manual: se registra la URL (https) de la publicacion en la red. */
export function useMarkSocialPostPublished() {
  const client = useApiClient();
  const store = useStoreSocialPost();
  return useMutation({
    mutationFn: ({ id, externalUrl }: { id: Uuid; externalUrl: string }) =>
      client.post<SocialPost>('/backoffice/social-posts/' + seg(id) + '/mark-published', { externalUrl }),
    onSuccess: store,
  });
}
