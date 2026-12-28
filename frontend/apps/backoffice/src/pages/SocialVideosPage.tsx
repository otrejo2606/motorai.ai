import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  useListings,
  SOCIAL_VIDEO_AVATARS,
  SOCIAL_VIDEO_KINDS,
  SOCIAL_VIDEO_STATUSES,
  SOCIAL_VIDEO_VOICES,
  useCreateSocialVideo,
  useSocialVideos,
  type SocialVideoAvatar,
  type SocialVideoKind,
  type SocialVideoStatus,
  type SocialVideoVoice,
} from '@motoria/api';
import {
  Badge,
  Button,
  Card,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  TextField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../config';
import { pageFrom } from './params';
import './social-videos.css';

export const VIDEO_STATUS_TONE: Record<SocialVideoStatus, 'success' | 'warning' | 'error' | 'info' | 'neutral'> = {
  DRAFT: 'warning',
  QUEUED: 'info',
  RENDERING: 'info',
  READY: 'success',
  FAILED: 'error',
};

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/**
 * Elegir el anuncio del video buscándolo por título, marca o modelo (búsqueda pública de anuncios publicados), en
 * lugar de pegar su identificador. Quien ya tenga el identificador (UUID) puede pegarlo igual.
 */
/** Resultados de la búsqueda; solo se monta (y consulta) con al menos dos letras escritas. */
function ListingResults({ query, onPick }: { query: string; onPick: (id: string, name: string) => void }) {
  const { t } = useTranslation();
  const search = useListings({ q: query, size: 8 });
  const results = search.data?.items ?? [];
  if (search.data && results.length === 0) {
    return (
      <p className="m-field__hint" role="status">
        {t('socialVideos.listingNoResults')}
      </p>
    );
  }
  return (
    <ul className="m-video-picker__results" aria-label={t('socialVideos.listingResults')}>
      {results.map((item) => {
        const name =
          (item.publicCode ? item.publicCode + ' · ' : '') +
          (item.title || [item.brand, item.model, item.modelYear].filter(Boolean).join(' '));
        return (
          <li key={item.id}>
            <button type="button" className="m-btn m-btn--secondary" onClick={() => onPick(item.id, name)}>
              {name}
            </button>
          </li>
        );
      })}
    </ul>
  );
}

function ListingPicker({ listingId, error, onChange }: { listingId: string; error?: string; onChange: (id: string) => void }) {
  const { t } = useTranslation();
  const [text, setText] = useState('');
  const [picked, setPicked] = useState<string | null>(null);
  const query = text.trim();
  const isId = UUID.test(query);
  const searching = query.length >= 2 && !isId;
  return (
    <div className="m-video-picker">
      <TextField
        label={t('socialVideos.listingSearch')}
        hint={t('socialVideos.listingSearchHint')}
        required
        maxLength={80}
        autoComplete="off"
        spellCheck={false}
        value={text}
        error={error}
        onChange={(event) => {
          const value = event.target.value;
          setText(value);
          setPicked(null);
          onChange(UUID.test(value.trim()) ? value.trim() : '');
        }}
      />
      {picked ? (
        <p className="m-field__hint" role="status">
          {t('socialVideos.listingPicked', { name: picked })}
        </p>
      ) : null}
      {!picked && searching ? (
        <ListingResults
          query={query}
          onPick={(id, name) => {
            setPicked(name);
            setText(name);
            onChange(id);
          }}
        />
      ) : null}
      {listingId && !picked && isId ? <p className="m-field__hint">{t('socialVideos.listingIdPasted')}</p> : null}
    </div>
  );
}

function oneOf<T extends string>(value: string | null, values: readonly T[]): T | '' {
  return value !== null && (values as readonly string[]).includes(value) ? (value as T) : '';
}

/** Crear un video: el backend arma el guion con los datos del anuncio (o los consejos) y queda en borrador. */
function CreateSocialVideoForm() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const create = useCreateSocialVideo();
  const kindOptions = useEnumOptions(SOCIAL_VIDEO_KINDS, 'socialVideoKind');
  const avatarOptions = useEnumOptions(SOCIAL_VIDEO_AVATARS, 'socialVideoAvatar');
  const voiceOptions = useEnumOptions(SOCIAL_VIDEO_VOICES, 'socialVideoVoice');
  const [kind, setKind] = useState<SocialVideoKind>('LISTING');
  const [listingId, setListingId] = useState('');
  const [avatar, setAvatar] = useState<SocialVideoAvatar>('FOUNDER');
  const [voice, setVoice] = useState<SocialVideoVoice>('RECORDED');
  const [touched, setTouched] = useState(false);
  const needsListing = kind === 'LISTING';
  const valid = !needsListing || UUID.test(listingId.trim());

  return (
    <Card title={t('socialVideos.createTitle')}>
      <p className="m-text-muted">{t('socialVideos.createHint')}</p>
      <form
        className="m-form m-video-create"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          setTouched(true);
          if (!valid) return;
          create.mutate(
            { kind, listingId: needsListing ? listingId.trim() : null, avatar, voice },
            { onSuccess: (video) => navigate('/social-videos/' + encodeURIComponent(video.id)) },
          );
        }}
      >
        <SelectField
          label={t('socialVideos.kind')}
          options={kindOptions}
          value={kind}
          onChange={(event) => setKind(event.target.value as SocialVideoKind)}
        />
        {needsListing ? (
          <ListingPicker
            listingId={listingId}
            error={touched && !valid ? t('socialVideos.listingIdInvalid') : undefined}
            onChange={setListingId}
          />
        ) : null}
        <SelectField
          label={t('socialVideos.avatar')}
          options={avatarOptions}
          value={avatar}
          onChange={(event) => setAvatar(event.target.value as SocialVideoAvatar)}
        />
        <SelectField
          label={t('socialVideos.voice')}
          options={voiceOptions}
          value={voice}
          onChange={(event) => setVoice(event.target.value as SocialVideoVoice)}
        />
        <div className="m-actions">
          <Button type="submit" loading={create.isPending}>
            {t('socialVideos.create')}
          </Button>
        </div>
        <ErrorAlert error={create.error} />
      </form>
    </Card>
  );
}

/** Videos verticales con avatar para TikTok, Reels y Shorts (add-videos-redes). */
export function SocialVideosPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [searchParams, setSearchParams] = useSearchParams();
  const status = oneOf(searchParams.get('status'), SOCIAL_VIDEO_STATUSES);
  const page = pageFrom(searchParams);
  const videos = useSocialVideos({ status, page });
  const statusOptions = useEnumOptions(SOCIAL_VIDEO_STATUSES, 'socialVideoStatus');
  const items = videos.data?.items ?? [];

  const setFilters = (next: { status?: string; page?: number }) => {
    const params: Record<string, string> = {};
    const nextStatus = next.status ?? status;
    if (nextStatus) params.status = nextStatus;
    if (next.page) params.page = String(next.page);
    setSearchParams(params);
  };

  return (
    <>
      <PageTitle subtitle={t('socialVideos.subtitle')}>{t('socialVideos.title')}</PageTitle>
      <div className="m-video-filters">
        <SelectField
          label={t('socialVideos.statusFilter')}
          placeholder={t('socialVideos.all')}
          options={statusOptions}
          value={status}
          onChange={(event) => setFilters({ status: event.target.value })}
        />
      </div>
      {videos.isLoading ? <Loading /> : null}
      <ErrorAlert error={videos.error} />
      {videos.data && items.length === 0 ? <EmptyState>{t('socialVideos.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table m-video-table">
            <caption className="m-visually-hidden">{t('socialVideos.title')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('socialVideos.columns.kind')}</th>
                <th scope="col">{t('socialVideos.columns.listing')}</th>
                <th scope="col">{t('socialVideos.columns.avatar')}</th>
                <th scope="col">{t('socialVideos.columns.voice')}</th>
                <th scope="col">{t('socialVideos.columns.status')}</th>
                <th scope="col">{t('socialVideos.columns.createdAt')}</th>
                <th scope="col">{t('socialVideos.columns.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((video) => (
                <tr key={video.id}>
                  <td>{t('socialVideoKind.' + video.kind)}</td>
                  <td>{video.kind === 'TIPS' ? t('socialVideos.tips') : (video.listingTitle ?? '—')}</td>
                  <td>{t('socialVideoAvatar.' + video.avatar)}</td>
                  <td>{t('socialVideoVoice.' + video.voice)}</td>
                  <td>
                    <Badge tone={VIDEO_STATUS_TONE[video.status]}>{t('socialVideoStatus.' + video.status)}</Badge>
                  </td>
                  <td>{format.dateTime(video.createdAt)}</td>
                  <td>
                    <Link className="m-btn m-btn--secondary" to={'/social-videos/' + encodeURIComponent(video.id)}>
                      {t('socialVideos.open')}
                    </Link>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {videos.data && videos.data.total > videos.data.size ? (
        <Pagination
          page={videos.data.page}
          size={videos.data.size}
          total={videos.data.total}
          onChange={(next) => setFilters({ page: next })}
        />
      ) : null}
      <CreateSocialVideoForm />
    </>
  );
}
