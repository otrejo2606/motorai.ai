import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  acceptFor,
  useLatestIdentityVerification,
  useProfile,
  useStartIdentityVerification,
  useSubmitIdentityVerification,
  useUploadFile,
  useUploadLimits,
  type IdentityChallenge,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  ErrorAlert,
  FileField,
  Loading,
  PageTitle,
  errorCode,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../config';

type Part = 'front' | 'back' | 'selfie';
/** Codigo del backend cuando se envia con un reto vencido (UserErrorCodes). */
const CHALLENGE_EXPIRED = 'IDENTITY_CHALLENGE_EXPIRED';
/** Mayor espera que admite setTimeout (unos 24,8 dias). */
const MAX_TIMEOUT_MS = 2_147_483_647;
const PARTS: Part[] = ['front', 'back', 'selfie'];

interface Uploaded {
  mediaId: string;
  previewUrl: string | null;
}

function PartUpload({ part, value, onUploaded }: { part: Part; value: Uploaded | undefined; onUploaded: (file: File, mediaId: string) => void }) {
  const { t } = useTranslation();
  const limits = useUploadLimits();
  const upload = useUploadFile();
  return (
    <article className="m-card">
      <h3 className="m-card__title">
        {t('identity.parts.' + part + '.title')}{' '}
        {value ? <Badge tone="success">{t('photoProtocol.uploaded')}</Badge> : null}
      </h3>
      <p>{t('identity.parts.' + part + '.instruction')}</p>
      {value?.previewUrl ? <img className="m-photo" src={value.previewUrl} alt={t('identity.parts.' + part + '.title')} /> : null}
      <FileField
        label={value ? t('photoProtocol.replace') : t('photoProtocol.choose')}
        hint={t('photoProtocol.identityFileHint', { size: Math.round(limits.maxPhotoBytes / 1048576) })}
        accept={acceptFor('IDENTITY_DOCUMENT')}
        capture={part === 'selfie' ? 'user' : 'environment'}
        disabled={upload.isPending}
        onFile={(file) =>
          upload.mutate({ file, kind: 'IDENTITY_DOCUMENT' }, { onSuccess: (media) => onUploaded(file, media.id) })
        }
      />
      {upload.isPending ? <Loading label={t('photoProtocol.uploading')} /> : null}
      <ErrorAlert error={upload.error} />
    </article>
  );
}

export function IdentityPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const latest = useLatestIdentityVerification();
  const profile = useProfile();
  const start = useStartIdentityVerification();
  const submit = useSubmitIdentityVerification();
  const [challenge, setChallenge] = useState<IdentityChallenge | null>(null);
  const [parts, setParts] = useState<Partial<Record<Part, Uploaded>>>({});
  const previews = useRef<string[]>([]);
  // Id del reto cuya vigencia ya paso (por reloj o porque el servidor respondio que expiro).
  const [expiredId, setExpiredId] = useState<string | null>(null);

  useEffect(
    () => () => {
      previews.current.forEach((url) => URL.revokeObjectURL(url));
    },
    [],
  );

  // Retoma un reto vigente que aun no se envio.
  useEffect(() => {
    const data = latest.data;
    if (challenge || !data || data.status !== 'CHALLENGE_ISSUED' || !data.challengeCode || !data.expiresAt) return;
    if (new Date(data.expiresAt).getTime() > Date.now()) {
      setChallenge({ id: data.id, challengeCode: data.challengeCode, expiresAt: data.expiresAt });
    }
  }, [latest.data, challenge]);

  useEffect(() => {
    if (!challenge) return undefined;
    const remaining = Date.parse(challenge.expiresAt) - Date.now();
    if (Number.isNaN(remaining)) return undefined;
    if (remaining <= 0) {
      setExpiredId(challenge.id);
      return undefined;
    }
    const timer = window.setTimeout(() => setExpiredId(challenge.id), Math.min(remaining, MAX_TIMEOUT_MS));
    return () => window.clearTimeout(timer);
  }, [challenge]);

  if (latest.isLoading || profile.isLoading) return <Loading />;

  // Sin ninguna verificación registrada (el backend responde 404 a «latest») el estado sale del perfil: una cuenta
  // cuyo nivel de identidad ya está verificado (por ejemplo, validada por Motoria) no debe ver «Verifique su identidad».
  const verifiedByProfile = profile.data !== undefined && profile.data.identityLevel !== 'LEVEL_1';
  const status = latest.data?.status ?? (verifiedByProfile ? 'APPROVED' : undefined);
  const onUploaded = (part: Part) => (file: File, mediaId: string) => {
    const canPreview = file.type === 'image/jpeg' || file.type === 'image/png';
    const previewUrl = canPreview ? URL.createObjectURL(file) : null;
    if (previewUrl) previews.current.push(previewUrl);
    setParts((current) => ({ ...current, [part]: { mediaId, previewUrl } }));
  };

  const front = parts.front;
  const back = parts.back;
  const selfie = parts.selfie;
  const rejectedAsExpired =
    challenge !== null &&
    submit.error !== null &&
    errorCode(submit.error) === CHALLENGE_EXPIRED &&
    submit.variables?.id === challenge.id;
  const expired = challenge !== null && (expiredId === challenge.id || rejectedAsExpired);
  const ready = Boolean(challenge && !expired && front && back && selfie);
  // El ultimo reto quedo sin enviar y ya vencio (al volver a la pagina): se explica antes de pedir uno nuevo.
  const previousExpired =
    status === 'EXPIRED' ||
    (status === 'CHALLENGE_ISSUED' &&
      latest.data?.expiresAt != null &&
      Date.parse(latest.data.expiresAt) <= Date.now());

  /** Pide un reto nuevo; las fotos del documento se conservan, la selfie se repite con el codigo nuevo. */
  const restart = () =>
    start.mutate(undefined, {
      onSuccess: (data) => {
        submit.reset();
        setChallenge(data);
        setParts((current) => ({ front: current.front, back: current.back }));
      },
    });

  const onSubmit = () => {
    if (!challenge || !front || !back || !selfie) return;
    submit.mutate(
      {
        id: challenge.id,
        body: { documentFrontMediaId: front.mediaId, documentBackMediaId: back.mediaId, selfieMediaId: selfie.mediaId },
      },
      {
        onSuccess: () => {
          setChallenge(null);
          setParts({});
        },
      },
    );
  };

  return (
    <>
      <PageTitle subtitle={t('identity.subtitle')}>{t('identity.title')}</PageTitle>
      <ErrorAlert error={latest.error} />

      {status === 'APPROVED' ? (
        <Alert tone="success" title={t('identity.approvedTitle')}>
          <p>{t('identity.approvedBody')}</p>
        </Alert>
      ) : null}
      {status === 'SUBMITTED' ? (
        <Alert tone="info" title={t('identity.submittedTitle')}>
          <p>{t('identity.submittedBody')}</p>
        </Alert>
      ) : null}
      {status === 'REJECTED' ? (
        <Alert tone="error" title={t('identity.rejectedTitle')}>
          {latest.data?.rejectionReason ? <p className="m-pre">{latest.data.rejectionReason}</p> : null}
        </Alert>
      ) : null}

      {status !== 'APPROVED' && status !== 'SUBMITTED' && !challenge ? (
        <Card
          title={t('identity.startTitle')}
          actions={
            <Button
              loading={start.isPending}
              onClick={() => start.mutate(undefined, { onSuccess: (data) => setChallenge(data) })}
            >
              {t('identity.start')}
            </Button>
          }
        >
          {previousExpired ? <p>{t('identity.previousExpired')}</p> : null}
          <p>{t('identity.startBody')}</p>
          <ErrorAlert error={start.error} />
        </Card>
      ) : null}

      {challenge ? (
        <>
          <Card title={t('identity.codeTitle')}>
            <p>{t('identity.codeBody')}</p>
            <p className="m-code" aria-label={t('identity.codeAria', { code: challenge.challengeCode.split('').join(' ') })}>
              {challenge.challengeCode}
            </p>
            <p>
              {expired
                ? t('identity.expiredAt', { date: format.dateTime(challenge.expiresAt) })
                : t('identity.expiresAt', { date: format.dateTime(challenge.expiresAt) })}
            </p>
          </Card>
          {expired ? (
            <Alert tone="warning" title={t('identity.expiredTitle')}>
              <p>{t('identity.expiredBody')}</p>
              <p>
                <Button loading={start.isPending} onClick={restart}>
                  {t('identity.restart')}
                </Button>
              </p>
              <ErrorAlert error={start.error} />
            </Alert>
          ) : null}
          <div className="m-grid">
            {PARTS.map((part) => (
              <PartUpload key={part} part={part} value={parts[part]} onUploaded={onUploaded(part)} />
            ))}
          </div>
          {rejectedAsExpired ? null : <ErrorAlert error={submit.error} />}
          <div className="m-actions">
            <Button disabled={!ready} loading={submit.isPending} onClick={onSubmit}>
              {t('identity.submit')}
            </Button>
          </div>
        </>
      ) : null}
    </>
  );
}
