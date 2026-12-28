import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import { DEFAULT_PAGE_SIZE } from './hooks';
import type {
  CreateSocialVideoRequest,
  MediaUrl,
  Page,
  SocialVideo,
  SocialVideoAvatar,
  SocialVideoFilters,
  SocialVideoStatus,
  SocialVideoVoice,
  Uuid,
} from './types';

/** Videos para redes (add-videos-redes): guion por escena, voz grabada en el navegador y el MP4 del generador. */
export const videoKeys = {
  list: (filters: SocialVideoFilters) => ['backoffice', 'social-videos', filters] as const,
  one: (id: Uuid) => ['backoffice', 'social-video', id] as const,
  media: (id: Uuid, what: string) => ['backoffice', 'social-video', id, 'media', what] as const,
};

export const SOCIAL_VIDEO_POLL_MS = 4000;
export const VIDEO_SAY_MAX = 400;
export const VIDEO_CAPTION_MAX = 120;
/** Límite del backend para una grabación (5 MB). */
export const VIDEO_RECORDING_MAX_BYTES = 5 * 1024 * 1024;
/** Límite del backend para la voz encima del video (10 MB). */
export const VIDEO_OVERDUB_MAX_BYTES = 10 * 1024 * 1024;

/** Escena que se ve en el segundo `seconds` del video, según los tiempos del último video generado. */
export function sceneAt(timeline: readonly number[], seconds: number): number {
  let end = 0;
  for (let index = 0; index < timeline.length; index++) {
    end += timeline[index];
    if (seconds < end) return index;
  }
  return Math.max(0, timeline.length - 1);
}

const WORKING: readonly SocialVideoStatus[] = ['QUEUED', 'RENDERING'];

export function isVideoWorking(status: SocialVideoStatus): boolean {
  return WORKING.includes(status);
}

/** Qué se puede hacer con un video según su estado y sus grabaciones. */
export function socialVideoActions(video: Pick<SocialVideo, 'status' | 'voice' | 'scenes'> & { overdubbed?: boolean }) {
  const editable = video.status === 'DRAFT' || video.status === 'READY' || video.status === 'FAILED';
  // Con voz encima no hace falta la grabación de cada escena.
  const missing = video.voice === 'RECORDED' && !video.overdubbed ? video.scenes.filter((scene) => !scene.recorded).map((s) => s.index) : [];
  return {
    editable,
    missing,
    canRender: editable && missing.length === 0,
    hasVideo: video.status === 'READY',
  };
}

/** Tipo de audio que el navegador sabe grabar, en orden de preferencia (Chrome y Firefox: webm; Safari: mp4). */
export function pickRecordingType(isSupported: (type: string) => boolean): string | null {
  for (const type of ['audio/webm;codecs=opus', 'audio/webm', 'audio/ogg;codecs=opus', 'audio/mp4']) {
    if (isSupported(type)) return type;
  }
  return null;
}

export function useSocialVideos(filters: SocialVideoFilters) {
  const client = useApiClient();
  return useQuery({
    queryKey: videoKeys.list(filters),
    queryFn: () =>
      client.get<Page<SocialVideo>>('/backoffice/social-videos', {
        status: filters.status || undefined,
        page: filters.page ?? 0,
        size: DEFAULT_PAGE_SIZE,
      }),
    placeholderData: (previous) => previous,
    refetchInterval: (query) =>
      query.state.data?.items?.some((video) => isVideoWorking(video.status)) ? SOCIAL_VIDEO_POLL_MS : false,
  });
}

export function useSocialVideo(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: videoKeys.one(id ?? ''),
    queryFn: () => client.get<SocialVideo>('/backoffice/social-videos/' + seg(id ?? '')),
    enabled: Boolean(id),
    refetchInterval: (query) =>
      query.state.data && isVideoWorking(query.state.data.status) ? SOCIAL_VIDEO_POLL_MS : false,
  });
}

/** URL temporal del video, la portada o una grabación; se pide de nuevo cuando el video cambia. */
export function useSocialVideoMedia(id: Uuid | undefined,
                                    what: 'video' | 'cover' | 'overdub' | `recording-${number}` | null,
                                    version: string | undefined) {
  const client = useApiClient();
  const path = what === 'video' ? 'video-url' : what === 'cover' ? 'cover-url' : what === 'overdub' ? 'overdub-url'
    : what ? `scenes/${seg(what.slice('recording-'.length))}/recording-url` : '';
  return useQuery({
    queryKey: [...videoKeys.media(id ?? '', what ?? ''), version ?? ''],
    queryFn: () => client.get<MediaUrl>(`/backoffice/social-videos/${seg(id ?? '')}/${path}`),
    enabled: Boolean(id && what),
    staleTime: 60_000,
  });
}

function useStoreVideo() {
  const queryClient = useQueryClient();
  return (video: SocialVideo) => {
    if (video && video.id) queryClient.setQueryData(videoKeys.one(video.id), video);
    void queryClient.invalidateQueries({ queryKey: ['backoffice', 'social-videos'] });
  };
}

export function useCreateSocialVideo() {
  const client = useApiClient();
  const store = useStoreVideo();
  return useMutation({
    mutationFn: (request: CreateSocialVideoRequest) => client.post<SocialVideo>('/backoffice/social-videos', request),
    onSuccess: store,
  });
}

export function useEditVideoScene(id: Uuid) {
  const client = useApiClient();
  const store = useStoreVideo();
  return useMutation({
    mutationFn: (input: { index: number; say: string; caption: string }) =>
      client.put<SocialVideo>(`/backoffice/social-videos/${seg(id)}/scenes/${input.index}`,
        { say: input.say, caption: input.caption }),
    onSuccess: store,
  });
}

export function useChangeVideoVoice(id: Uuid) {
  const client = useApiClient();
  const store = useStoreVideo();
  return useMutation({
    mutationFn: (input: { avatar: SocialVideoAvatar; voice: SocialVideoVoice }) =>
      client.put<SocialVideo>(`/backoffice/social-videos/${seg(id)}/voice`, input),
    onSuccess: store,
  });
}

export function useRecordVideoScene(id: Uuid) {
  const client = useApiClient();
  const store = useStoreVideo();
  return useMutation({
    mutationFn: (input: { index: number; audio: Blob }) =>
      client.sendBlob<SocialVideo>('PUT', `/backoffice/social-videos/${seg(id)}/scenes/${input.index}/recording`,
        input.audio, (input.audio.type || 'audio/webm').split(';')[0]),
    onSuccess: store,
  });
}

/** Voz grabada en una sola toma mirando el video terminado; el backend lo vuelve a generar con ella. */
export function useOverdubSocialVideo(id: Uuid) {
  const client = useApiClient();
  const store = useStoreVideo();
  return useMutation({
    mutationFn: (audio: Blob) =>
      client.sendBlob<SocialVideo>('PUT', `/backoffice/social-videos/${seg(id)}/overdub`, audio,
        (audio.type || 'audio/webm').split(';')[0]),
    onSuccess: store,
  });
}

export function useRemoveOverdub(id: Uuid) {
  const client = useApiClient();
  const store = useStoreVideo();
  return useMutation({
    mutationFn: () => client.delete<SocialVideo>(`/backoffice/social-videos/${seg(id)}/overdub`),
    onSuccess: store,
  });
}

export function useRenderSocialVideo(id: Uuid) {
  const client = useApiClient();
  const store = useStoreVideo();
  return useMutation({
    mutationFn: () => client.post<SocialVideo>(`/backoffice/social-videos/${seg(id)}/render`),
    onSuccess: store,
  });
}
