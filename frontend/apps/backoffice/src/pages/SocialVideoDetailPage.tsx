import { useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  SOCIAL_VIDEO_AVATARS,
  SOCIAL_VIDEO_VOICES,
  VIDEO_CAPTION_MAX,
  VIDEO_NETWORKS,
  VIDEO_OVERDUB_MAX_BYTES,
  VIDEO_RECORDING_MAX_BYTES,
  VIDEO_SAY_MAX,
  isVideoWorking,
  pickRecordingType,
  sceneAt,
  socialVideoActions,
  useChangeVideoVoice,
  useEditVideoScene,
  useOverdubSocialVideo,
  useRemoveOverdub,
  useRecordVideoScene,
  useRenderSocialVideo,
  useSocialVideo,
  useSocialVideoMedia,
  type SocialVideo,
  type SocialVideoAvatar,
  type SocialVideoScene,
  type SocialVideoVoice,
  type VideoNetwork,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  ErrorAlert,
  Loading,
  PageTitle,
  SelectField,
  TextAreaField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../config';
import { VIDEO_STATUS_TONE } from './SocialVideosPage';
import './social-videos.css';

/** Solo se usan direcciones http(s) devueltas por la API (URLs firmadas del almacenamiento). */
function mediaUrl(url: string | undefined): string | undefined {
  if (!url) return undefined;
  try {
    const parsed = new URL(url);
    return parsed.protocol === 'https:' || parsed.protocol === 'http:' ? parsed.href : undefined;
  } catch {
    return undefined;
  }
}

const COUNTDOWN_SECONDS = 3;

type RecorderState =
  | { phase: 'idle' }
  | { phase: 'countdown'; left: number }
  | { phase: 'recording'; seconds: number };

/**
 * Grabador tipo teleprompter de una escena: muestra el texto, cuenta 3-2-1 y graba con el micrófono del navegador.
 * Las pausas de la persona se respetan; el generador solo recorta el silencio del principio y del final.
 */
function SceneRecorder({ video, scene, disabled }: { video: SocialVideo; scene: SocialVideoScene; disabled: boolean }) {
  const { t } = useTranslation();
  const upload = useRecordVideoScene(video.id);
  const [state, setState] = useState<RecorderState>({ phase: 'idle' });
  const [problem, setProblem] = useState<string | null>(null);
  const recorder = useRef<MediaRecorder | null>(null);
  const stream = useRef<MediaStream | null>(null);
  const timer = useRef<number | undefined>(undefined);
  const recording = useSocialVideoMedia(video.id, scene.recorded ? `recording-${scene.index}` : null, video.updatedAt);

  const release = () => {
    window.clearInterval(timer.current);
    stream.current?.getTracks().forEach((track) => track.stop());
    stream.current = null;
  };

  useEffect(
    () => () => {
      if (recorder.current && recorder.current.state !== 'inactive') {
        recorder.current.onstop = null;
        recorder.current.stop();
      }
      release();
    },
    [],
  );

  const begin = (media: MediaStream, mimeType: string) => {
    const chunks: Blob[] = [];
    const rec = new MediaRecorder(media, { mimeType });
    rec.ondataavailable = (event) => {
      if (event.data.size > 0) chunks.push(event.data);
    };
    rec.onstop = () => {
      release();
      setState({ phase: 'idle' });
      const audio = new Blob(chunks, { type: rec.mimeType || mimeType });
      if (audio.size > VIDEO_RECORDING_MAX_BYTES) {
        setProblem(t('socialVideos.recorder.tooLong'));
        return;
      }
      upload.mutate({ index: scene.index, audio });
    };
    recorder.current = rec;
    rec.start();
    const started = Date.now();
    setState({ phase: 'recording', seconds: 0 });
    timer.current = window.setInterval(
      () => setState({ phase: 'recording', seconds: Math.floor((Date.now() - started) / 1000) }),
      250,
    );
  };

  const start = async () => {
    setProblem(null);
    upload.reset();
    const mimeType =
      typeof MediaRecorder === 'undefined' || !navigator.mediaDevices?.getUserMedia
        ? null
        : pickRecordingType((type) => MediaRecorder.isTypeSupported(type));
    if (!mimeType) {
      setProblem(t('socialVideos.recorder.unsupported'));
      return;
    }
    try {
      stream.current = await navigator.mediaDevices.getUserMedia({
        audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true, channelCount: 1 },
      });
    } catch {
      setProblem(t('socialVideos.recorder.micDenied'));
      return;
    }
    let left = COUNTDOWN_SECONDS;
    setState({ phase: 'countdown', left });
    timer.current = window.setInterval(() => {
      left -= 1;
      if (left > 0) {
        setState({ phase: 'countdown', left });
        return;
      }
      window.clearInterval(timer.current);
      if (stream.current) begin(stream.current, mimeType);
    }, 1000);
  };

  const stop = () => {
    if (state.phase === 'countdown') {
      release();
      setState({ phase: 'idle' });
      return;
    }
    recorder.current?.stop();
  };

  const busy = state.phase !== 'idle';
  return (
    <div className="m-video-recorder">
      <p className="m-video-recorder__label">{t('socialVideos.recorder.read')}</p>
      <blockquote className={'m-video-prompter' + (busy ? ' m-video-prompter--live' : '')}>{scene.say}</blockquote>
      <div className="m-video-recorder__bar">
        {busy ? (
          <>
            <span className="m-video-recorder__live" role="status" aria-live="polite">
              {state.phase === 'countdown'
                ? t('socialVideos.recorder.countdown', { n: state.left })
                : t('socialVideos.recorder.recording', { seconds: state.seconds })}
            </span>
            <Button variant="secondary" onClick={stop}>
              {t('socialVideos.recorder.stop')}
            </Button>
          </>
        ) : (
          <Button
            variant={scene.recorded ? 'secondary' : 'primary'}
            disabled={disabled || upload.isPending}
            loading={upload.isPending}
            onClick={() => void start()}
          >
            {scene.recorded ? t('socialVideos.recorder.redo') : t('socialVideos.recorder.record')}
          </Button>
        )}
        {scene.recorded && !busy && mediaUrl(recording.data?.url) ? (
          <audio className="m-video-recorder__audio" controls preload="none" src={mediaUrl(recording.data?.url)} />
        ) : null}
      </div>
      {upload.isPending ? <p className="m-text-muted">{t('socialVideos.recorder.uploading')}</p> : null}
      {problem ? <Alert tone="error">{problem}</Alert> : null}
      <ErrorAlert error={upload.error} />
    </div>
  );
}

/** Texto de una escena (voz y subtítulo); cambiar el texto de una escena grabada borra su grabación. */
function SceneCard({ video, scene, editable }: { video: SocialVideo; scene: SocialVideoScene; editable: boolean }) {
  const { t } = useTranslation();
  const edit = useEditVideoScene(video.id);
  const [say, setSay] = useState(scene.say);
  const [caption, setCaption] = useState(scene.caption);
  useEffect(() => {
    setSay(scene.say);
    setCaption(scene.caption);
  }, [scene.say, scene.caption]);
  const dirty = say.trim() !== scene.say || caption.trim() !== scene.caption;
  const typeLabel = t('socialVideos.sceneType.' + scene.type, { defaultValue: scene.type });

  return (
    <li className="m-video-scene">
      <div className="m-video-scene__head">
        <h3>
          {t('socialVideos.scene', { n: scene.index + 1 })} · {typeLabel}
        </h3>
        {video.voice === 'RECORDED' ? (
          <Badge tone={scene.recorded ? 'success' : 'warning'}>
            {scene.recorded ? t('socialVideos.recorder.recorded') : t('socialVideos.recorder.notRecorded')}
          </Badge>
        ) : null}
      </div>
      <form
        className="m-form"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          if (!dirty || !say.trim()) return;
          edit.mutate({ index: scene.index, say: say.trim(), caption: caption.trim() });
        }}
      >
        <TextAreaField
          label={t('socialVideos.say')}
          rows={3}
          maxLength={VIDEO_SAY_MAX}
          value={say}
          disabled={!editable}
          onChange={(event) => setSay(event.target.value)}
        />
        <TextAreaField
          label={t('socialVideos.caption')}
          rows={2}
          maxLength={VIDEO_CAPTION_MAX}
          value={caption}
          disabled={!editable}
          onChange={(event) => setCaption(event.target.value)}
        />
        {dirty ? (
          <div className="m-actions">
            <Button type="submit" variant="secondary" loading={edit.isPending} disabled={!say.trim()}>
              {t('socialVideos.save')}
            </Button>
          </div>
        ) : null}
        <ErrorAlert error={edit.error} />
      </form>
      {video.voice === 'RECORDED' && !dirty ? <SceneRecorder video={video} scene={scene} disabled={!editable} /> : null}
    </li>
  );
}

function VoiceCard({ video, editable }: { video: SocialVideo; editable: boolean }) {
  const { t } = useTranslation();
  const change = useChangeVideoVoice(video.id);
  const avatarOptions = useEnumOptions(SOCIAL_VIDEO_AVATARS, 'socialVideoAvatar');
  const voiceOptions = useEnumOptions(SOCIAL_VIDEO_VOICES, 'socialVideoVoice');
  const [avatar, setAvatar] = useState<SocialVideoAvatar>(video.avatar);
  const [voice, setVoice] = useState<SocialVideoVoice>(video.voice);
  useEffect(() => {
    setAvatar(video.avatar);
    setVoice(video.voice);
  }, [video.avatar, video.voice]);
  const dirty = avatar !== video.avatar || voice !== video.voice;

  return (
    <Card title={t('socialVideos.voiceCard')}>
      <form
        className="m-form m-video-voice"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          if (dirty) change.mutate({ avatar, voice });
        }}
      >
        <SelectField
          label={t('socialVideos.avatar')}
          options={avatarOptions}
          value={avatar}
          disabled={!editable}
          onChange={(event) => setAvatar(event.target.value as SocialVideoAvatar)}
        />
        <SelectField
          label={t('socialVideos.voice')}
          options={voiceOptions}
          value={voice}
          disabled={!editable}
          onChange={(event) => setVoice(event.target.value as SocialVideoVoice)}
        />
        <div className="m-actions">
          <Button type="submit" variant="secondary" disabled={!dirty || !editable} loading={change.isPending}>
            {t('socialVideos.changeVoice')}
          </Button>
        </div>
        <ErrorAlert error={change.error} />
      </form>
      {voice === 'RECORDED' ? <p className="m-text-muted">{t('socialVideos.recorder.tips')}</p> : null}
    </Card>
  );
}

function ResultCard({ video }: { video: SocialVideo }) {
  const { t } = useTranslation();
  const ready = video.status === 'READY';
  const file = useSocialVideoMedia(video.id, ready ? 'video' : null, video.renderedAt ?? undefined);
  const cover = useSocialVideoMedia(video.id, ready ? 'cover' : null, video.renderedAt ?? undefined);
  const src = mediaUrl(file.data?.url);
  const poster = mediaUrl(cover.data?.url);
  if (!ready) return null;
  return (
    <Card title={t('socialVideos.result')}>
      <div className="m-video-result">
        {src ? (
          <video className="m-video-player" controls playsInline preload="metadata" poster={poster} src={src} />
        ) : (
          <Loading />
        )}
        <div className="m-video-result__side">
          {video.durationMs ? (
            <p className="m-text-muted">
              {t('socialVideos.duration', { seconds: (video.durationMs / 1000).toFixed(1) })}
            </p>
          ) : null}
          <div className="m-actions">
            {src ? (
              <a className="m-btn m-btn--primary" href={src} download="motoria-video.mp4" rel="noopener">
                {t('socialVideos.download')}
              </a>
            ) : null}
            {poster ? (
              <a className="m-btn m-btn--secondary" href={poster} download="motoria-portada.jpg" rel="noopener">
                {t('socialVideos.downloadCover')}
              </a>
            ) : null}
          </div>
          <ErrorAlert error={file.error ?? cover.error} />
        </div>
      </div>
    </Card>
  );
}

type OverdubState =
  | { phase: 'idle' }
  | { phase: 'countdown'; left: number }
  | { phase: 'recording'; seconds: number };

/**
 * Voz encima del video terminado: el video corre sin sonido, el texto de la escena actual se ve grande y se graba una
 * sola toma. El generador respeta los tiempos del video y cambia el audio y la boca del avatar.
 */
function OverdubCard({ video, editable }: { video: SocialVideo; editable: boolean }) {
  const { t } = useTranslation();
  const upload = useOverdubSocialVideo(video.id);
  const remove = useRemoveOverdub(video.id);
  const file = useSocialVideoMedia(video.id, video.canOverdub ? 'video' : null, video.renderedAt ?? undefined);
  const current = useSocialVideoMedia(video.id, video.overdubbed ? 'overdub' : null, video.updatedAt);
  const player = useRef<HTMLVideoElement | null>(null);
  const recorder = useRef<MediaRecorder | null>(null);
  const stream = useRef<MediaStream | null>(null);
  const timer = useRef<number | undefined>(undefined);
  const cancelled = useRef(false);
  const [state, setState] = useState<OverdubState>({ phase: 'idle' });
  const [scene, setScene] = useState(0);
  const [problem, setProblem] = useState<string | null>(null);
  const src = mediaUrl(file.data?.url);

  const release = () => {
    window.clearInterval(timer.current);
    stream.current?.getTracks().forEach((track) => track.stop());
    stream.current = null;
  };

  useEffect(
    () => () => {
      cancelled.current = true;
      if (recorder.current && recorder.current.state !== 'inactive') recorder.current.stop();
      release();
    },
    [],
  );

  const startTake = (media: MediaStream, mimeType: string) => {
    const element = player.current;
    if (!element) return;
    const chunks: Blob[] = [];
    const rec = new MediaRecorder(media, { mimeType });
    rec.ondataavailable = (event) => {
      if (event.data.size > 0) chunks.push(event.data);
    };
    rec.onstop = () => {
      release();
      element.pause();
      setState({ phase: 'idle' });
      if (cancelled.current) return;
      const audio = new Blob(chunks, { type: rec.mimeType || mimeType });
      if (audio.size > VIDEO_OVERDUB_MAX_BYTES) {
        setProblem(t('socialVideos.overdub.tooLong'));
        return;
      }
      upload.mutate(audio);
    };
    recorder.current = rec;
    element.muted = true;
    element.currentTime = 0;
    // La grabación arranca cuando el video realmente empieza a correr, para que la voz calce con las escenas.
    element.onplaying = () => {
      element.onplaying = null;
      rec.start();
      const started = Date.now();
      setState({ phase: 'recording', seconds: 0 });
      timer.current = window.setInterval(
        () => setState({ phase: 'recording', seconds: Math.floor((Date.now() - started) / 1000) }),
        250,
      );
    };
    element.onended = () => {
      if (rec.state !== 'inactive') rec.stop();
    };
    void element.play();
  };

  const start = async () => {
    setProblem(null);
    upload.reset();
    cancelled.current = false;
    const mimeType =
      typeof MediaRecorder === 'undefined' || !navigator.mediaDevices?.getUserMedia
        ? null
        : pickRecordingType((type) => MediaRecorder.isTypeSupported(type));
    if (!mimeType) {
      setProblem(t('socialVideos.recorder.unsupported'));
      return;
    }
    try {
      stream.current = await navigator.mediaDevices.getUserMedia({
        audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true, channelCount: 1 },
      });
    } catch {
      setProblem(t('socialVideos.recorder.micDenied'));
      return;
    }
    let left = COUNTDOWN_SECONDS;
    setScene(0);
    setState({ phase: 'countdown', left });
    timer.current = window.setInterval(() => {
      left -= 1;
      if (left > 0) {
        setState({ phase: 'countdown', left });
        return;
      }
      window.clearInterval(timer.current);
      if (stream.current) startTake(stream.current, mimeType);
    }, 1000);
  };

  const cancel = () => {
    cancelled.current = true;
    if (recorder.current && recorder.current.state !== 'inactive') {
      recorder.current.stop();
    } else {
      release();
      player.current?.pause();
      setState({ phase: 'idle' });
    }
  };

  if (!video.canOverdub && !video.overdubbed) {
    return (
      <Card title={t('socialVideos.overdub.title')}>
        <p className="m-text-muted">{t('socialVideos.overdub.needsRender')}</p>
      </Card>
    );
  }
  const busy = state.phase !== 'idle';
  const say = video.scenes[scene]?.say ?? '';
  return (
    <Card title={t('socialVideos.overdub.title')}>
      <p className="m-text-muted">{t('socialVideos.overdub.hint')}</p>
      {video.overdubbed ? <Alert tone="success">{t('socialVideos.overdub.active')}</Alert> : null}
      <div className="m-video-overdub">
        {src ? (
          <video
            ref={player}
            className="m-video-player"
            muted
            playsInline
            preload="auto"
            src={src}
            onTimeUpdate={(event) => setScene(sceneAt(video.timeline, event.currentTarget.currentTime))}
          />
        ) : (
          <Loading />
        )}
        <div className="m-video-recorder">
          <p className="m-video-recorder__label">{t('socialVideos.overdub.now')}</p>
          <blockquote className={'m-video-prompter' + (busy ? ' m-video-prompter--live' : '')}>{say}</blockquote>
          <div className="m-video-recorder__bar">
            {busy ? (
              <>
                <span className="m-video-recorder__live" role="status" aria-live="polite">
                  {state.phase === 'countdown'
                    ? t('socialVideos.overdub.countdown', { n: state.left })
                    : t('socialVideos.overdub.recording', { seconds: state.seconds })}
                </span>
                <Button variant="secondary" onClick={cancel}>
                  {t('socialVideos.overdub.stop')}
                </Button>
              </>
            ) : (
              <>
                <Button
                  disabled={!editable || !src || upload.isPending}
                  loading={upload.isPending}
                  onClick={() => void start()}
                >
                  {video.overdubbed ? t('socialVideos.overdub.redo') : t('socialVideos.overdub.record')}
                </Button>
                {video.overdubbed ? (
                  <Button
                    variant="secondary"
                    disabled={!editable}
                    loading={remove.isPending}
                    onClick={() => remove.mutate()}
                  >
                    {t('socialVideos.overdub.remove')}
                  </Button>
                ) : null}
              </>
            )}
            {video.overdubbed && !busy && mediaUrl(current.data?.url) ? (
              <audio className="m-video-recorder__audio" controls preload="none" src={mediaUrl(current.data?.url)} />
            ) : null}
          </div>
          {upload.isPending ? <p className="m-text-muted">{t('socialVideos.overdub.uploading')}</p> : null}
          {problem ? <Alert tone="error">{problem}</Alert> : null}
          <ErrorAlert error={upload.error ?? remove.error} />
        </div>
      </div>
    </Card>
  );
}

function PostText({ network, text }: { network: VideoNetwork; text: string }) {
  const { t } = useTranslation();
  const [copy, setCopy] = useState<'idle' | 'copied' | 'failed'>('idle');
  const timer = useRef<number | undefined>(undefined);
  useEffect(() => () => window.clearTimeout(timer.current), []);
  const doCopy = async () => {
    try {
      await navigator.clipboard.writeText(text);
      setCopy('copied');
    } catch {
      setCopy('failed');
    }
    window.clearTimeout(timer.current);
    timer.current = window.setTimeout(() => setCopy('idle'), 2500);
  };
  return (
    <li className="m-video-post">
      <div className="m-video-post__head">
        <strong>{t('videoNetwork.' + network)}</strong>
        <Button variant="secondary" onClick={() => void doCopy()}>
          {copy === 'copied' ? t('socialVideos.copied') : copy === 'failed' ? t('socialVideos.copyFailed') : t('socialVideos.copy')}
        </Button>
      </div>
      <pre className="m-video-post__text">{text}</pre>
    </li>
  );
}

/** Detalle de un video: guion, grabación por escena, generación y textos para cada red. */
export function SocialVideoDetailPage() {
  const { id } = useParams();
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const video = useSocialVideo(id);
  const render = useRenderSocialVideo(id ?? '');

  if (video.isLoading) return <Loading />;
  if (!video.data) {
    return (
      <>
        <ErrorAlert error={video.error} />
        <Link to="/social-videos">{t('socialVideos.back')}</Link>
      </>
    );
  }
  const data = video.data;
  const actions = socialVideoActions(data);
  const working = isVideoWorking(data.status);
  const missing = actions.missing.map((index) => index + 1).join(', ');
  const title = data.kind === 'TIPS' ? t('socialVideos.tips') : (data.listingTitle ?? t('socialVideoKind.LISTING'));

  return (
    <>
      <p>
        <Link to="/social-videos">← {t('socialVideos.back')}</Link>
      </p>
      <PageTitle subtitle={t('socialVideoKind.' + data.kind) + ' · ' + format.dateTime(data.createdAt)}>{title}</PageTitle>
      <div className="m-video-status">
        <Badge tone={VIDEO_STATUS_TONE[data.status]}>{t('socialVideoStatus.' + data.status)}</Badge>
        <Button
          disabled={!actions.canRender || render.isPending}
          loading={render.isPending}
          onClick={() => render.mutate()}
        >
          {actions.hasVideo ? t('socialVideos.rerender') : t('socialVideos.render')}
        </Button>
      </div>
      {actions.missing.length > 0 && actions.editable ? (
        <Alert tone="warning">{t('socialVideos.missing', { scenes: missing })}</Alert>
      ) : null}
      {data.status === 'QUEUED' ? <Alert tone="info">{t('socialVideos.queued')}</Alert> : null}
      {data.status === 'RENDERING' ? <Alert tone="info">{t('socialVideos.rendering')}</Alert> : null}
      {data.status === 'FAILED' ? (
        <Alert tone="error">{t('socialVideos.failed', { error: data.error ?? '' })}</Alert>
      ) : null}
      <ErrorAlert error={render.error} />

      <ResultCard video={data} />
      <OverdubCard video={data} editable={actions.editable && !working} />

      <div className="m-video-layout">
        <Card title={t('socialVideos.script')}>
          <p className="m-text-muted">{t('socialVideos.scriptHint')}</p>
          <ol className="m-video-scenes">
            {data.scenes.map((scene) => (
              <SceneCard key={scene.index} video={data} scene={scene} editable={actions.editable && !working} />
            ))}
          </ol>
        </Card>
        <div className="m-video-aside">
          <VoiceCard video={data} editable={actions.editable && !working} />
          <Card title={t('socialVideos.posts')}>
            <p className="m-text-muted">{t('socialVideos.networksHint')}</p>
            <ul className="m-video-posts">
              {VIDEO_NETWORKS.filter((network) => data.posts[network]).map((network) => (
                <PostText key={network} network={network} text={data.posts[network] ?? ''} />
              ))}
            </ul>
          </Card>
        </div>
      </div>
    </>
  );
}
