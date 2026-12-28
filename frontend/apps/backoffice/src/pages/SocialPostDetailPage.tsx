import { useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  SOCIAL_CAPTION_MAX,
  httpsUrl,
  socialPostActions,
  useApproveSocialPost,
  useMarkSocialPostPublished,
  usePublishSocialPost,
  useRejectSocialPost,
  useRenderSocialPost,
  useListing,
  useSocialPost,
  useUpdateSocialPostCaption,
  type SocialPost,
} from '@motoria/api';
import { Alert, Badge, Button, Card, ErrorAlert, Loading, PageTitle, TextAreaField, TextField, useFormat } from '@motoria/ui';
import { appConfig } from '../config';
import { RejectForm } from '../components/RejectForm';
import { SOCIAL_STATUS_TONE, useSocialPostLabel } from './SocialPostsPage';
import './social-posts.css';

/** Vista previa de las imagenes con la proporcion de la red: 4:5 (PORTRAIT) o 9:16 (VERTICAL). */
function ImageCarousel({ post }: { post: SocialPost }) {
  const { t } = useTranslation();
  const images = post.imageUrls.map((url) => httpsUrl(url)).filter((url): url is string => Boolean(url));
  const [index, setIndex] = useState(0);
  const current = Math.min(index, Math.max(images.length - 1, 0));
  if (images.length === 0) return <p className="m-text-muted">{t('socialPosts.noImages')}</p>;
  const aspect = 'm-social-frame--' + post.aspect.toLowerCase();
  return (
    <div className="m-social-carousel">
      <figure className={'m-social-frame ' + aspect}>
        <img src={images[current]} alt={t('socialPosts.imageAlt', { index: current + 1, total: images.length })} />
      </figure>
      {images.length > 1 ? (
        <div className="m-social-carousel__nav">
          <Button
            variant="secondary"
            aria-label={t('socialPosts.previousImage')}
            disabled={current === 0}
            onClick={() => setIndex(current - 1)}
          >
            <span aria-hidden="true">←</span>
          </Button>
          <span aria-live="polite">
            {current + 1} / {images.length}
          </span>
          <Button
            variant="secondary"
            aria-label={t('socialPosts.nextImage')}
            disabled={current === images.length - 1}
            onClick={() => setIndex(current + 1)}
          >
            <span aria-hidden="true">→</span>
          </Button>
        </div>
      ) : null}
      <ul className="m-social-strip">
        {images.map((url, position) => (
          <li key={url}>
            <button
              type="button"
              className={'m-social-strip__item ' + aspect + (position === current ? ' m-social-strip__item--active' : '')}
              aria-label={t('socialPosts.imageAlt', { index: position + 1, total: images.length })}
              aria-current={position === current ? 'true' : undefined}
              onClick={() => setIndex(position)}
            >
              <img src={url} alt="" loading="lazy" />
            </button>
          </li>
        ))}
      </ul>
    </div>
  );
}

function CaptionEditor({
  post,
  editable,
  onDirtyChange,
}: {
  post: SocialPost;
  editable: boolean;
  /** Avisa si hay texto sin guardar: aprobar o publicar usan siempre el texto guardado. */
  onDirtyChange: (dirty: boolean) => void;
}) {
  const { t } = useTranslation();
  const save = useUpdateSocialPostCaption();
  const [caption, setCaption] = useState(post.caption);
  // Si la pieza cambia (otra persona la edito o se regenero), se toma el texto nuevo.
  useEffect(() => setCaption(post.caption), [post.caption]);
  const dirty = editable && caption !== post.caption;
  useEffect(() => onDirtyChange(dirty), [dirty, onDirtyChange]);
  if (!editable) {
    return (
      <>
        <p className="m-social-caption">{post.caption}</p>
        <p className="m-text-muted">{t('socialPosts.captionReadOnly')}</p>
      </>
    );
  }
  return (
    <form
      className="m-form"
      onSubmit={(event) => {
        event.preventDefault();
        save.mutate({ id: post.id, caption });
      }}
    >
      <TextAreaField
        label={t('socialPosts.caption')}
        rows={10}
        maxLength={SOCIAL_CAPTION_MAX}
        value={caption}
        hint={t('socialPosts.captionCount', { count: caption.length, max: SOCIAL_CAPTION_MAX })}
        onChange={(event) => setCaption(event.target.value)}
      />
      <div className="m-actions">
        <Button type="submit" disabled={!dirty || caption.trim() === ''} loading={save.isPending}>
          {t('socialPosts.saveCaption')}
        </Button>
        {dirty ? (
          <Button type="button" variant="secondary" disabled={save.isPending} onClick={() => setCaption(post.caption)}>
            {t('socialPosts.discardCaption')}
          </Button>
        ) : null}
        {save.isSuccess && !dirty ? <Badge tone="success">{t('socialPosts.captionSaved')}</Badge> : null}
      </div>
      <ErrorAlert error={save.error} />
    </form>
  );
}

/** Publicacion a mano: descargar imagenes, copiar el texto y registrar la URL de la publicacion. */
function ManualPublish({ post }: { post: SocialPost }) {
  const { t } = useTranslation();
  const mark = useMarkSocialPostPublished();
  const [url, setUrl] = useState('');
  const [touched, setTouched] = useState(false);
  const [copy, setCopy] = useState<'idle' | 'copied' | 'failed'>('idle');
  const timer = useRef<number | undefined>(undefined);
  useEffect(() => () => window.clearTimeout(timer.current), []);
  const images = post.imageUrls.map((item) => httpsUrl(item)).filter((item): item is string => Boolean(item));
  const valid = httpsUrl(url.trim()) !== null;

  const copyCaption = async () => {
    try {
      await navigator.clipboard.writeText(post.caption);
      setCopy('copied');
    } catch {
      setCopy('failed');
    }
    window.clearTimeout(timer.current);
    timer.current = window.setTimeout(() => setCopy('idle'), 2500);
  };

  return (
    <Card title={t('socialPosts.manualTitle')}>
      <p>{t('socialPosts.manualSteps')}</p>
      <h3 className="m-social-subtitle">{t('socialPosts.download')}</h3>
      <ul className="m-social-downloads">
        {images.map((image, position) => (
          <li key={image}>
            <a className="m-btn m-btn--secondary" href={image} download target="_blank" rel="noopener noreferrer">
              {t('socialPosts.downloadImage', { index: position + 1 })}
            </a>
          </li>
        ))}
      </ul>
      <div className="m-actions">
        <Button variant="secondary" onClick={() => void copyCaption()}>
          {t('socialPosts.copyCaption')}
        </Button>
        <span role="status" aria-live="polite">
          {copy === 'copied' ? t('socialPosts.copied') : copy === 'failed' ? t('socialPosts.copyFailed') : ''}
        </span>
      </div>
      <form
        className="m-form"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          setTouched(true);
          if (valid) mark.mutate({ id: post.id, externalUrl: url.trim() });
        }}
      >
        <TextField
          label={t('socialPosts.externalUrl')}
          hint={t('socialPosts.externalUrlHint')}
          type="url"
          inputMode="url"
          required
          maxLength={500}
          placeholder="https://"
          value={url}
          error={touched && !valid ? t('socialPosts.externalUrlInvalid') : undefined}
          onChange={(event) => setUrl(event.target.value)}
        />
        <div className="m-actions">
          <Button type="submit" loading={mark.isPending}>
            {t('socialPosts.markPublished')}
          </Button>
        </div>
        <ErrorAlert error={mark.error} />
      </form>
    </Card>
  );
}

/** Un anuncio del resumen: el titulo si el anuncio sigue publicado; si no, el id. */
function RoundupListing({ listingId }: { listingId: string }) {
  const { t } = useTranslation();
  const listing = useListing(listingId);
  const data = listing.data;
  const name = data ? data.title || [data.brand, data.model, data.modelYear].filter(Boolean).join(' ') : null;
  return (
    <li>
      {name || t('listing.untitled')} <code className="m-code">{listingId}</code>
      {data ? <span className="m-text-muted"> · {t('listingStatus.' + data.status)}</span> : null}
    </li>
  );
}

/** Detalle de una pieza: vista previa, texto, aprobacion y publicacion (add-promocion-redes, design D3 y D4). */
export function SocialPostDetailPage() {
  const { id } = useParams();
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const post = useSocialPost(id);
  const render = useRenderSocialPost();
  const approve = useApproveSocialPost();
  const publish = usePublishSocialPost();
  const reject = useRejectSocialPost();
  const [rejecting, setRejecting] = useState(false);
  const [captionDirty, setCaptionDirty] = useState(false);
  const label = useSocialPostLabel();

  if (post.isLoading) return <Loading />;
  if (!post.data) {
    return (
      <>
        <ErrorAlert error={post.error} />
        <Link to="/social-posts">{t('socialPosts.back')}</Link>
      </>
    );
  }
  const data = post.data;
  const actions = socialPostActions(data);
  const network = t('socialNetwork.' + data.network);
  const externalUrl = httpsUrl(data.externalUrl);
  const busy = render.isPending || approve.isPending || publish.isPending || reject.isPending;
  // Con texto sin guardar no se aprueba, publica ni genera la pieza: se haria con el texto guardado, no con el visible.
  const blocked = busy || captionDirty;

  return (
    <>
      <p>
        <Link to="/social-posts">{t('socialPosts.back')}</Link>
      </p>
      <PageTitle subtitle={t('socialPosts.publisher', { publisher: t('socialPosts.publisherKind.' + data.publisher) })}>
        {t('socialPosts.detailTitle', { network, title: label(data) })}
      </PageTitle>
      <p className="m-social-meta">
        <Badge tone={SOCIAL_STATUS_TONE[data.status]}>{t('socialPostStatus.' + data.status)}</Badge>
        <span>{t('socialPosts.createdBy', { user: data.createdBy })}</span>
        <span>{t('socialPosts.createdAt', { date: format.dateTime(data.createdAt) })}</span>
        <Badge tone="neutral">{t('socialPostKind.' + (data.kind ?? 'LISTING'))}</Badge>
        {data.theme ? <span>{t('socialPosts.roundup.themeValue', { theme: t('roundupTheme.' + data.theme) })}</span> : null}
        {data.promotionId ? <span>{t('socialPosts.fromPromotion')}</span> : null}
        {data.reviewedBy && data.reviewedAt ? (
          <span>{t('socialPosts.reviewedBy', { user: data.reviewedBy, date: format.dateTime(data.reviewedAt) })}</span>
        ) : null}
      </p>

      {data.status === 'PENDING_RENDER' ? (
        <div aria-live="polite">
          <Alert tone="info" title={t('socialPosts.rendering')} />
        </div>
      ) : null}
      {data.status === 'FAILED' && data.error ? (
        <Alert tone="error" title={t('socialPosts.failedTitle')}>
          <p>{data.error}</p>
        </Alert>
      ) : null}
      {data.status === 'REJECTED' ? (
        <Alert tone="warning" title={t('socialPosts.rejectedTitle')}>
          {data.rejectionReason ? <p>{data.rejectionReason}</p> : null}
        </Alert>
      ) : null}
      {data.status === 'PUBLISHED' ? (
        <Alert tone="success" title={data.publishedAt ? t('socialPosts.publishedAt', { date: format.dateTime(data.publishedAt) }) : t('socialPostStatus.PUBLISHED')}>
          {externalUrl ? (
            <p>
              <a href={externalUrl} target="_blank" rel="noopener noreferrer">
                {t('socialPosts.publishedLink')}
              </a>
            </p>
          ) : null}
        </Alert>
      ) : null}

      <div className="m-social-detail">
        <Card title={t('socialPosts.imagesTitle')}>
          <ImageCarousel post={data} />
        </Card>
        <div className="m-social-detail__side">
          {data.kind === 'ROUNDUP' ? (
            <Card title={t('socialPosts.roundup.listingsTitle')}>
              {(data.listingIds ?? []).length > 0 ? (
                <ol className="m-social-roundup">
                  {(data.listingIds ?? []).map((listingId) => (
                    <RoundupListing key={listingId} listingId={listingId} />
                  ))}
                </ol>
              ) : (
                <p className="m-text-muted">{t('socialPosts.roundup.noListings')}</p>
              )}
            </Card>
          ) : null}
          <Card title={t('socialPosts.captionTitle')}>
            <CaptionEditor post={data} editable={actions.editCaption} onDirtyChange={setCaptionDirty} />
          </Card>
          {actions.render || actions.approve || actions.publish || actions.reject ? (
            <Card title={t('socialPosts.actionsTitle')}>
              {captionDirty ? <Alert tone="warning" title={t('socialPosts.unsavedCaption')} /> : null}
              <div className="m-actions">
                {actions.approve ? (
                  <Button disabled={blocked} loading={approve.isPending} onClick={() => approve.mutate(data.id)}>
                    {t('socialPosts.approve')}
                  </Button>
                ) : null}
                {actions.publish ? (
                  <Button disabled={blocked} loading={publish.isPending} onClick={() => publish.mutate(data.id)}>
                    {t('socialPosts.publish', { network })}
                  </Button>
                ) : null}
                {actions.render ? (
                  <Button variant="secondary" disabled={blocked} loading={render.isPending} onClick={() => render.mutate(data.id)}>
                    {t('socialPosts.render')}
                  </Button>
                ) : null}
                {actions.reject && !rejecting ? (
                  <Button variant="danger" disabled={busy} onClick={() => setRejecting(true)}>
                    {t('socialPosts.reject')}
                  </Button>
                ) : null}
              </div>
              {actions.reject && rejecting ? (
                <>
                  <RejectForm
                    loading={reject.isPending}
                    onReject={(reason) =>
                      reject.mutate({ id: data.id, reason }, { onSuccess: () => setRejecting(false) })
                    }
                  />
                  <Button variant="link" onClick={() => setRejecting(false)}>
                    {t('socialPosts.cancel')}
                  </Button>
                </>
              ) : null}
              <ErrorAlert error={render.error ?? approve.error ?? publish.error ?? reject.error} />
            </Card>
          ) : null}
          {actions.markPublished ? <ManualPublish post={data} /> : null}
        </div>
      </div>
    </>
  );
}
