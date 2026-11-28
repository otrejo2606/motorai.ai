import { useTranslation } from 'react-i18next';
import {
  NOTARY_DOCUMENT_TYPES,
  acceptFor,
  useAttachNotaryDocument,
  useUploadLimits,
  useUploadWithProgress,
  type DocumentReviewStatus,
  type NotaryApplication,
  type NotaryDocumentType,
  type NotaryDocumentView,
} from '@motoria/api';
import { Badge, FileField, useFormat, type Tone } from '@motoria/ui';
import { appConfig } from '../../config';
import { NotaryErrorAlert } from './NotaryErrorAlert';

const REVIEW_TONES: Record<DocumentReviewStatus, Tone> = {
  PENDING: 'info',
  ACCEPTED: 'success',
  REJECTED: 'error',
};

function DocumentCard({
  type,
  document,
  editable,
}: {
  type: NotaryDocumentType;
  document: NotaryDocumentView | undefined;
  editable: boolean;
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const limits = useUploadLimits();
  const { mutation: upload, progress } = useUploadWithProgress();
  const attach = useAttachNotaryDocument();
  const uploaded = Boolean(document?.mediaId);
  const busy = upload.isPending || attach.isPending;
  const percent = progress === null ? null : Math.round(progress * 100);

  return (
    <article className="m-card">
      <h3 className="m-card__title">
        {t('notary.documentType.' + type)}{' '}
        {uploaded && document?.reviewStatus ? (
          <Badge tone={REVIEW_TONES[document.reviewStatus]}>{t('notary.reviewStatus.' + document.reviewStatus)}</Badge>
        ) : (
          <Badge tone="warning">{t('notary.portal.documentMissing')}</Badge>
        )}
      </h3>
      <p>{t('notary.documentHint.' + type)}</p>
      {document?.uploadedAt ? (
        <p className="m-field__hint">{t('notary.portal.uploadedAt', { date: format.dateTime(document.uploadedAt) })}</p>
      ) : null}
      {document?.reviewStatus === 'REJECTED' && document.rejectionReason ? (
        <p className="m-pre">{t('notary.portal.rejectedBecause', { reason: document.rejectionReason })}</p>
      ) : null}
      {editable ? (
        <FileField
          label={uploaded ? t('notary.portal.replaceFile') : t('notary.portal.chooseFile')}
          hint={t('notary.portal.fileHint', { size: Math.round(limits.maxDocumentBytes / 1048576) })}
          accept={acceptFor('NOTARY_DOCUMENT')}
          disabled={busy}
          onFile={(file) =>
            upload.mutate(
              { file, kind: 'NOTARY_DOCUMENT' },
              { onSuccess: (media) => attach.mutate({ type, mediaId: media.id }) },
            )
          }
        />
      ) : null}
      {percent !== null ? (
        <div role="status" aria-live="polite">
          <progress className="m-notary-progress" max={100} value={percent} aria-label={t('notary.portal.uploading', { percent })} />
          <p className="m-field__hint">{t('notary.portal.uploading', { percent })}</p>
        </div>
      ) : null}
      {attach.isPending ? <p className="m-field__hint">{t('notary.portal.attaching')}</p> : null}
      <NotaryErrorAlert error={upload.error ?? attach.error} />
    </article>
  );
}

/** Paso «Documentos»: cada documento con su estado de revision y su carga con progreso. */
export function NotaryDocumentsStep({ application, editable }: { application: NotaryApplication; editable: boolean }) {
  const { t } = useTranslation();
  return (
    <section aria-label={t('notary.steps.documents')}>
      <p>{t('notary.portal.documentsIntro')}</p>
      <div className="m-grid">
        {NOTARY_DOCUMENT_TYPES.map((type) => (
          <DocumentCard
            key={type}
            type={type}
            editable={editable}
            document={application.documents.find((candidate) => candidate.type === type)}
          />
        ))}
      </div>
    </section>
  );
}
