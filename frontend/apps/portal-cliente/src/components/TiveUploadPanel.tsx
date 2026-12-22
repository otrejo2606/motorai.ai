import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  TIVE_ACCEPT,
  TIVE_MAX_BYTES,
  readFileBase64,
  useListingTive,
  usePreviewTive,
  useSubmitTive,
  type TiveCardInput,
  type TivePreview,
  type Uuid,
} from '@motoria/api';
import { Alert, Badge, Button, ErrorAlert, FileField, Loading, TiveCardView, TiveChecks, TiveSummary } from '@motoria/ui';

/**
 * Tarjeta TIVE de DEKRA del anuncio (add-lectura-tive-dekra). Solo el vendedor la sube: al publicar (paso de datos
 * declarados y RTV) y despues desde «Mis anuncios». Motoria la lee y muestra la vista previa con las validaciones;
 * el vendedor la envia y un analista la confirma. Mientras tanto la RTV sigue como declarada.
 */
export function TiveUploadPanel({ listingId, showTitle = true }: { listingId: Uuid; showTitle?: boolean }) {
  const { t } = useTranslation();
  const tive = useListingTive(listingId);
  const preview = usePreviewTive();
  const submit = useSubmitTive();
  const [file, setFile] = useState<File | null>(null);
  const [tooLarge, setTooLarge] = useState(false);
  const [input, setInput] = useState<TiveCardInput | null>(null);
  const [read, setRead] = useState<TivePreview | null>(null);
  const [sent, setSent] = useState(false);
  const busy = preview.isPending || submit.isPending;
  const maxMb = Math.round(TIVE_MAX_BYTES / (1024 * 1024));

  const reset = () => {
    setFile(null);
    setTooLarge(false);
    setInput(null);
    setRead(null);
    preview.reset();
    submit.reset();
  };

  const readCard = async () => {
    if (!file) return;
    const body: TiveCardInput = { fileName: file.name, contentBase64: await readFileBase64(file) };
    setInput(body);
    setSent(false);
    try {
      setRead(await preview.mutateAsync({ listingId, body }));
    } catch {
      // El error queda en preview.error.
    }
  };

  const send = async () => {
    if (!input || !read) return;
    try {
      // Una foto ya la leyo la IA en la vista previa: se envia lo leido para no preguntarle otra vez.
      // El sello de la vista previa prueba que esos valores son los que leyó la IA del servidor.
      const ai = read.source === 'AI';
      await submit.mutateAsync({
        listingId,
        card: input,
        proposed: ai ? read.data : null,
        inferenceId: ai ? read.inferenceId : null,
        previewToken: ai ? read.previewToken : null,
      });
      reset();
      setSent(true);
    } catch {
      // El error queda en submit.error.
    }
  };

  const current = tive.data;
  const rejected = current?.latest?.status === 'REJECTED' ? current.latest : null;

  return (
    <section
      className="m-tive-upload"
      aria-labelledby={showTitle ? 'tive-upload-title' : undefined}
      aria-label={showTitle ? undefined : t('tive.upload.title')}
    >
      {showTitle ? <h3 id="tive-upload-title">{t('tive.upload.title')}</h3> : null}
      <p>{t('tive.upload.intro')}</p>
      {tive.isLoading ? <Loading /> : null}
      {current?.verified ? (
        <div>
          <p>
            <Badge tone="success">{t('tive.upload.verified')}</Badge>
          </p>
          <TiveCardView card={current.verified} identity />
        </div>
      ) : null}
      {current?.pending ? (
        <Alert tone="info" title={t('tive.upload.pendingTitle')}>
          <p>{t('tive.upload.pendingBody')}</p>
        </Alert>
      ) : null}
      {rejected && !current?.pending ? (
        <Alert tone="warning" title={t('tive.upload.rejectedTitle')}>
          <p>{rejected.reviewNote ?? t('tive.upload.rejectedBody')}</p>
        </Alert>
      ) : null}
      {sent ? (
        <Alert tone="success" title={t('tive.upload.sentTitle')}>
          <p>{t('tive.upload.sentBody')}</p>
        </Alert>
      ) : null}

      {!read ? (
        <>
          <FileField
            label={current?.verified || current?.pending ? t('tive.upload.replace') : t('tive.upload.file')}
            accept={TIVE_ACCEPT}
            capture="environment"
            hint={file ? file.name : t('tive.upload.fileHint', { size: maxMb })}
            disabled={busy}
            onFile={(selected) => {
              setFile(selected);
              setTooLarge(selected.size > TIVE_MAX_BYTES);
            }}
          />
          {tooLarge ? <Alert tone="error">{t('tive.upload.tooLarge', { size: maxMb })}</Alert> : null}
          <p>
            <Button disabled={!file || tooLarge || busy} loading={preview.isPending} onClick={() => void readCard()}>
              {t('tive.upload.read')}
            </Button>
          </p>
        </>
      ) : (
        <>
          <h4>{t('tive.upload.previewTitle')}</h4>
          {read.aiError ? <Alert tone="warning">{t('tive.upload.aiError')}</Alert> : null}
          {read.source === 'AI' && !read.aiError ? <p className="m-tive__source">{t('tive.upload.readWithAi')}</p> : null}
          <TiveSummary data={read.data} assessment={read.assessment} confirmed={false} identity />
          <h4>{t('tive.checksTitle')}</h4>
          <TiveChecks checks={read.checks} onlyProblems />
          <p className="m-tive__source">{t('tive.upload.reviewNote')}</p>
          <p className="m-form-actions">
            <Button variant="secondary" disabled={busy} onClick={reset}>
              {t('tive.upload.other')}
            </Button>{' '}
            <Button loading={submit.isPending} disabled={busy} onClick={() => void send()}>
              {t('tive.upload.send')}
            </Button>
          </p>
        </>
      )}
      {preview.error ? <ErrorAlert error={preview.error} /> : null}
      {submit.error ? <ErrorAlert error={submit.error} /> : null}
    </section>
  );
}
