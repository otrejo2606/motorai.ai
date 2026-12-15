import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  ROUNDUP_THEMES,
  SOCIAL_NETWORKS,
  SOCIAL_POST_STATUSES,
  httpsUrl,
  useCreateRoundup,
  useCreateSocialPost,
  useSocialPosts,
  type RoundupTheme,
  type SocialNetwork,
  type SocialPost,
  type SocialPostStatus,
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
import './social-posts.css';

export const SOCIAL_STATUS_TONE: Record<SocialPostStatus, 'success' | 'warning' | 'error' | 'info' | 'neutral'> = {
  PENDING_RENDER: 'info',
  DRAFT: 'warning',
  APPROVED: 'info',
  PUBLISHED: 'success',
  REJECTED: 'neutral',
  FAILED: 'error',
};

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

function oneOf<T extends string>(value: string | null, values: readonly T[]): T | '' {
  return value !== null && (values as readonly string[]).includes(value) ? (value as T) : '';
}

/** Preparar una pieza para cualquier anuncio publicado; las imagenes se generan en segundo plano. */
function CreateSocialPostForm() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const create = useCreateSocialPost();
  const networkOptions = useEnumOptions(SOCIAL_NETWORKS, 'socialNetwork');
  const [listingId, setListingId] = useState('');
  const [network, setNetwork] = useState<SocialNetwork>('INSTAGRAM');
  const [touched, setTouched] = useState(false);
  const valid = UUID.test(listingId.trim());

  return (
    <Card title={t('socialPosts.createTitle')}>
      <p className="m-text-muted">{t('socialPosts.createHint')}</p>
      <form
        className="m-form m-social-create"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          setTouched(true);
          if (!valid) return;
          create.mutate(
            { listingId: listingId.trim(), network },
            { onSuccess: (post) => navigate('/social-posts/' + encodeURIComponent(post.id)) },
          );
        }}
      >
        <TextField
          label={t('socialPosts.listingId')}
          required
          maxLength={36}
          autoComplete="off"
          spellCheck={false}
          value={listingId}
          error={touched && !valid ? t('socialPosts.listingIdInvalid') : undefined}
          onChange={(event) => setListingId(event.target.value)}
        />
        <SelectField
          label={t('socialPosts.network')}
          options={networkOptions}
          value={network}
          onChange={(event) => setNetwork(event.target.value as SocialNetwork)}
        />
        <div className="m-actions">
          <Button type="submit" loading={create.isPending}>
            {t('socialPosts.create')}
          </Button>
        </div>
        <ErrorAlert error={create.error} />
      </form>
    </Card>
  );
}

/** Titulo de una pieza en la bandeja: el anuncio, o el tema del resumen (add-captacion-mercado). */
export function useSocialPostLabel() {
  const { t } = useTranslation();
  return (post: Pick<SocialPost, 'kind' | 'theme' | 'listingTitle' | 'listingIds'>) => {
    if (post.kind === 'ROUNDUP') {
      const theme = post.theme ? t('roundupTheme.' + post.theme) : t('socialPostKind.ROUNDUP');
      return t('socialPosts.roundup.label', { theme, count: post.listingIds?.length ?? 0 });
    }
    return post.listingTitle ?? t('socialPosts.roundup.noListing');
  };
}

/** Resumen semanal con anuncios reales (design D9): el backend elige hasta 5 y genera las imagenes. */
function CreateRoundupForm() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const create = useCreateRoundup();
  const networkOptions = useEnumOptions(SOCIAL_NETWORKS, 'socialNetwork');
  const themeOptions = useEnumOptions(ROUNDUP_THEMES, 'roundupTheme');
  const [theme, setTheme] = useState<RoundupTheme>('NEW_THIS_WEEK');
  const [network, setNetwork] = useState<SocialNetwork>('INSTAGRAM');

  return (
    <Card title={t('socialPosts.roundup.createTitle')}>
      <p className="m-text-muted">{t('socialPosts.roundup.createHint')}</p>
      <form
        className="m-form m-social-create"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          create.mutate({ theme, network }, { onSuccess: (post) => navigate('/social-posts/' + encodeURIComponent(post.id)) });
        }}
      >
        <SelectField
          label={t('socialPosts.roundup.theme')}
          options={themeOptions}
          value={theme}
          onChange={(event) => setTheme(event.target.value as RoundupTheme)}
        />
        <SelectField
          label={t('socialPosts.network')}
          options={networkOptions}
          value={network}
          onChange={(event) => setNetwork(event.target.value as SocialNetwork)}
        />
        <div className="m-actions">
          <Button type="submit" loading={create.isPending}>
            {t('socialPosts.roundup.create')}
          </Button>
        </div>
        <ErrorAlert error={create.error} />
      </form>
    </Card>
  );
}

/** Bandeja de piezas para redes (add-promocion-redes, design D3): nada sale a la red sin aprobacion. */
export function SocialPostsPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [searchParams, setSearchParams] = useSearchParams();
  const status = oneOf(searchParams.get('status'), SOCIAL_POST_STATUSES);
  const network = oneOf(searchParams.get('network'), SOCIAL_NETWORKS);
  const page = pageFrom(searchParams);
  const posts = useSocialPosts({ status, network, page });
  const statusOptions = useEnumOptions(SOCIAL_POST_STATUSES, 'socialPostStatus');
  const networkOptions = useEnumOptions(SOCIAL_NETWORKS, 'socialNetwork');
  const items = posts.data?.items ?? [];
  const label = useSocialPostLabel();

  const setFilters = (next: { status?: string; network?: string; page?: number }) => {
    const params: Record<string, string> = {};
    const nextStatus = next.status ?? status;
    const nextNetwork = next.network ?? network;
    if (nextStatus) params.status = nextStatus;
    if (nextNetwork) params.network = nextNetwork;
    if (next.page) params.page = String(next.page);
    setSearchParams(params);
  };

  return (
    <>
      <PageTitle subtitle={t('socialPosts.subtitle')}>{t('socialPosts.title')}</PageTitle>
      <div className="m-social-filters">
        <SelectField
          label={t('socialPosts.statusFilter')}
          placeholder={t('socialPosts.all')}
          options={statusOptions}
          value={status}
          onChange={(event) => setFilters({ status: event.target.value })}
        />
        <SelectField
          label={t('socialPosts.networkFilter')}
          placeholder={t('socialPosts.all')}
          options={networkOptions}
          value={network}
          onChange={(event) => setFilters({ network: event.target.value })}
        />
      </div>
      {posts.isLoading ? <Loading /> : null}
      <ErrorAlert error={posts.error} />
      {posts.data && items.length === 0 ? <EmptyState>{t('socialPosts.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table m-social-table">
            <caption className="m-visually-hidden">{t('socialPosts.title')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('socialPosts.columns.image')}</th>
                <th scope="col">{t('socialPosts.columns.network')}</th>
                <th scope="col">{t('socialPosts.columns.kind')}</th>
                <th scope="col">{t('socialPosts.columns.listing')}</th>
                <th scope="col">{t('socialPosts.columns.status')}</th>
                <th scope="col">{t('socialPosts.columns.createdAt')}</th>
                <th scope="col">{t('socialPosts.columns.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((post) => {
                const thumb = httpsUrl(post.imageUrls[0]);
                return (
                  <tr key={post.id}>
                    <td>
                      {thumb ? (
                        <img
                          className={'m-social-thumb m-social-thumb--' + post.aspect.toLowerCase()}
                          src={thumb}
                          alt=""
                          loading="lazy"
                        />
                      ) : (
                        <span className="m-social-thumb m-social-thumb--empty">{t('socialPosts.noImages')}</span>
                      )}
                    </td>
                    <td>{t('socialNetwork.' + post.network)}</td>
                    <td>{t('socialPostKind.' + (post.kind ?? 'LISTING'))}</td>
                    <td>{label(post)}</td>
                    <td>
                      <Badge tone={SOCIAL_STATUS_TONE[post.status]}>{t('socialPostStatus.' + post.status)}</Badge>
                    </td>
                    <td>{format.dateTime(post.createdAt)}</td>
                    <td>
                      <Link className="m-btn m-btn--secondary" to={'/social-posts/' + encodeURIComponent(post.id)}>
                        {t('socialPosts.open')}
                      </Link>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      ) : null}
      {posts.data && posts.data.total > posts.data.size ? (
        <Pagination
          page={posts.data.page}
          size={posts.data.size}
          total={posts.data.total}
          onChange={(next) => setFilters({ page: next })}
        />
      ) : null}
      <CreateSocialPostForm />
      <CreateRoundupForm />
    </>
  );
}
