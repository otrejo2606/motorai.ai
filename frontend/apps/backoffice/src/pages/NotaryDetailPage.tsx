import { useState, type ReactNode } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import {
  useAdminNotary,
  useNotaryDecision,
  useNotaryDocumentPages,
  useReviewNotaryDocument,
  useVerifyNotaryCredential,
  type AdminNotaryDetail,
  type DocumentReviewStatus,
  type NotaryCredential,
  type NotaryDecision,
  type NotaryDocumentView,
  type NotaryStatus,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  ErrorAlert,
  Loading,
  PageTitle,
  TextAreaField,
  useFieldError,
  useFormat,
  type Tone,
} from '@motoria/ui';
import { NotaryErrorAlert } from '../components/NotaryErrorAlert';
import { appConfig, notaryLookups } from '../config';
import { NOTARY_ALERT_TONES, NOTARY_STATUS_TONES } from './NotariesPage';

const REVIEWABLE: NotaryStatus[] = ['PENDING', 'ACTIVE', 'SUSPENDED'];

const DOCUMENT_TONES: Record<DocumentReviewStatus, Tone> = {
  PENDING: 'info',
  ACCEPTED: 'success',
  REJECTED: 'error',
};

const reasonSchema = z.object({
  reason: z.string().trim().min(5, 'validation.reasonMin').max(1000, 'validation.tooLong'),
});
const optionalReasonSchema = z.object({
  reason: z.string().trim().max(1000, 'validation.tooLong'),
});

function ReasonForm({
  label,
  hint,
  button,
  variant,
  optional = false,
  loading,
  onSubmit,
}: {
  label: string;
  hint?: string;
  button: string;
  variant: 'primary' | 'secondary' | 'danger';
  optional?: boolean;
  loading: boolean;
  onSubmit: (reason: string) => void;
}) {
  const fieldError = useFieldError();
  const schema: z.ZodType<{ reason: string }, { reason: string }> = optional ? optionalReasonSchema : reasonSchema;
  const { register, handleSubmit, formState } = useForm<{ reason: string }>({
    resolver: zodResolver(schema),
    defaultValues: { reason: '' },
  });
  return (
    <form className="m-form" noValidate onSubmit={handleSubmit((values) => onSubmit(values.reason))}>
      <TextAreaField
        label={label}
        hint={hint}
        rows={2}
        maxLength={1000}
        required={!optional}
        error={fieldError(formState.errors.reason)}
        {...register('reason')}
      />
      <div className="m-actions">
        <Button type="submit" variant={variant} loading={loading}>
          {button}
        </Button>
      </div>
    </form>
  );
}

function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="m-dl__row">
      <dt>{label}</dt>
      <dd>{children}</dd>
    </div>
  );
}

function CredentialControl({ detail, credential }: { detail: AdminNotaryDetail; credential: NotaryCredential }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const verify = useVerifyNotaryCredential();
  const view = detail.application.credentials.find((candidate) => candidate.credential === credential);
  if (!view) return null;
  if (!view.required) {
    return <p className="m-field__hint">{t('notary.backoffice.notRequired')}</p>;
  }
  const canVerify = REVIEWABLE.includes(detail.application.status);
  return (
    <section aria-label={t('notary.credential.' + credential)} className="m-card">
      <p>
        <strong>{t('notary.credential.' + credential)}</strong>{' '}
        <Badge tone={view.verified ? 'success' : 'warning'}>
          {view.verified ? t('notary.portal.verified') : t('notary.portal.notVerified')}
        </Badge>{' '}
        {view.alert !== 'NONE' ? <Badge tone={NOTARY_ALERT_TONES[view.alert]}>{t('notary.alert.' + view.alert)}</Badge> : null}
      </p>
      {view.expiresOn ? <p>{t('notary.portal.expiresOn', { date: format.date(view.expiresOn) })}</p> : null}
      {view.verified && view.verifiedAt ? (
        <p className="m-field__hint">
          {t('notary.backoffice.verifiedBy', { user: view.verifiedBy ?? '', date: format.dateTime(view.verifiedAt) })}
        </p>
      ) : null}
      {credential === 'DIGITAL_SIGNATURE' ? (
        <>
          {/* Sin documento adjunto: la firma se verifica en la consulta publica de certificados (design D3). */}
          <p className="m-field__hint">{t('notary.backoffice.signatureLookupHint')}</p>
          <p className="m-actions">
            <a className="m-btn m-btn--secondary" href={notaryLookups.digitalSignature} target="_blank" rel="noopener noreferrer">
              {t('notary.backoffice.lookupSignature')}
            </a>
          </p>
        </>
      ) : null}
      <NotaryErrorAlert error={verify.error} />
      {canVerify ? (
        <div className="m-actions">
          <Button
            variant={view.verified ? 'secondary' : 'primary'}
            loading={verify.isPending}
            onClick={() => verify.mutate({ id: detail.application.id, credential, verified: !view.verified })}
          >
            {view.verified ? t('notary.backoffice.unverify') : t('notary.backoffice.verify')}
          </Button>
        </div>
      ) : null}
    </section>
  );
}

function DocumentReview({ detail, document }: { detail: AdminNotaryDetail; document: NotaryDocumentView }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [shown, setShown] = useState(false);
  const review = useReviewNotaryDocument();
  const pages = useNotaryDocumentPages(detail.application.id, document.type, shown && Boolean(document.mediaId));
  const canReview = REVIEWABLE.includes(detail.application.status) && Boolean(document.mediaId);
  const name = t('notary.documentType.' + document.type);

  return (
    <article className="m-card">
      <h3 className="m-card__title">
        {name}{' '}
        {document.mediaId && document.reviewStatus ? (
          <Badge tone={DOCUMENT_TONES[document.reviewStatus]}>{t('notary.reviewStatus.' + document.reviewStatus)}</Badge>
        ) : (
          <Badge tone="warning">{t('notary.portal.documentMissing')}</Badge>
        )}
      </h3>
      {document.uploadedAt ? (
        <p className="m-field__hint">{t('notary.portal.uploadedAt', { date: format.dateTime(document.uploadedAt) })}</p>
      ) : null}
      {document.reviewedAt ? (
        <p className="m-field__hint">
          {t('notary.backoffice.reviewedBy', { user: document.reviewedBy ?? '', date: format.dateTime(document.reviewedAt) })}
        </p>
      ) : null}
      {document.rejectionReason ? <p className="m-pre">{document.rejectionReason}</p> : null}
      {document.mediaId ? (
        <Button variant="secondary" onClick={() => setShown((current) => !current)}>
          {shown ? t('notary.backoffice.hideDocument') : t('notary.backoffice.viewDocument', { name })}
        </Button>
      ) : null}
      {shown && pages.isLoading ? <Loading /> : null}
      {shown ? <NotaryErrorAlert error={pages.error} /> : null}
      {shown && pages.data && pages.data.pageLimitReached ? (
        <Alert tone="warning">
          <p>{t('notary.backoffice.pageLimit', { count: pages.data.maxPages })}</p>
        </Alert>
      ) : null}
      {shown && pages.data ? (
        <div className="m-scroll-pane">
          {pages.data.pages.map((page) => (
            <figure key={page.page}>
              <img
                className="m-doc-page"
                src={page.imageUrl}
                alt={t('notary.backoffice.pageAlt', { name, page: page.page })}
                referrerPolicy="no-referrer"
              />
              <figcaption>{t('notary.backoffice.page', { page: page.page })}</figcaption>
            </figure>
          ))}
        </div>
      ) : null}
      <NotaryErrorAlert error={review.error} />
      {canReview ? (
        <>
          <div className="m-actions">
            <Button
              loading={review.isPending}
              disabled={document.reviewStatus === 'ACCEPTED'}
              onClick={() => review.mutate({ id: detail.application.id, type: document.type, decision: 'ACCEPTED' })}
            >
              {t('notary.backoffice.acceptDocument')}
            </Button>
          </div>
          <ReasonForm
            label={t('notary.backoffice.rejectDocumentReason')}
            hint={t('notary.backoffice.rejectDocumentHint')}
            button={t('notary.backoffice.rejectDocument')}
            variant="danger"
            loading={review.isPending}
            onSubmit={(reason) =>
              review.mutate({ id: detail.application.id, type: document.type, decision: 'REJECTED', reason })
            }
          />
        </>
      ) : null}
    </article>
  );
}

function Decisions({ detail }: { detail: AdminNotaryDetail }) {
  const { t } = useTranslation();
  const decide = useNotaryDecision();
  const id = detail.application.id;
  const status = detail.application.status;
  const run = (decision: NotaryDecision, reason?: string) => decide.mutate({ id, decision, reason });

  if (!['PENDING', 'ACTIVE', 'SUSPENDED'].includes(status)) {
    return <p className="m-field__hint">{t('notary.backoffice.noDecision')}</p>;
  }
  return (
    <>
      <NotaryErrorAlert error={decide.error} />
      {status === 'PENDING' ? (
        <>
          <p className="m-field__hint">{t('notary.backoffice.approveHint')}</p>
          <div className="m-actions">
            <Button loading={decide.isPending} onClick={() => run('approve')}>
              {t('notary.backoffice.approve')}
            </Button>
          </div>
          <ReasonForm
            label={t('notary.backoffice.changesComment')}
            hint={t('notary.backoffice.changesHint')}
            button={t('notary.backoffice.requestChanges')}
            variant="secondary"
            loading={decide.isPending}
            onSubmit={(reason) => run('request-changes', reason)}
          />
          <ReasonForm
            label={t('notary.backoffice.rejectReason')}
            hint={t('notary.backoffice.rejectHint')}
            button={t('notary.backoffice.reject')}
            variant="danger"
            loading={decide.isPending}
            onSubmit={(reason) => run('reject', reason)}
          />
        </>
      ) : null}
      {status === 'ACTIVE' ? (
        <ReasonForm
          label={t('notary.backoffice.suspendReason')}
          hint={t('notary.backoffice.suspendHint')}
          button={t('notary.backoffice.suspend')}
          variant="danger"
          loading={decide.isPending}
          onSubmit={(reason) => run('suspend', reason)}
        />
      ) : null}
      {status === 'SUSPENDED' ? (
        <ReasonForm
          label={t('notary.backoffice.reinstateNote')}
          hint={t('notary.backoffice.reinstateHint')}
          button={t('notary.backoffice.reinstate')}
          variant="primary"
          optional
          loading={decide.isPending}
          onSubmit={(reason) => run('reinstate', reason.trim() === '' ? undefined : reason)}
        />
      ) : null}
    </>
  );
}

function DetailView({ detail }: { detail: AdminNotaryDetail }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const app = detail.application;
  const yesNo = (value: boolean) => (value ? t('common.yes') : t('common.no'));
  const date = (value: string | null) => (value ? format.date(value) : t('notary.backoffice.notDeclared'));
  const text = (value: string | null) => value ?? t('notary.backoffice.notDeclared');

  return (
    <>
      <p className="m-actions">
        <Badge tone={NOTARY_STATUS_TONES[app.status]}>{t('notary.status.' + app.status)}</Badge>
        <Badge tone={app.assignable ? 'success' : 'warning'}>
          {app.assignable ? t('notary.portal.assignable') : t('notary.portal.notAssignable')}
        </Badge>
        {app.expiryAlert !== 'NONE' ? (
          <Badge tone={NOTARY_ALERT_TONES[app.expiryAlert]}>{t('notary.alert.' + app.expiryAlert)}</Badge>
        ) : null}
      </p>
      {app.expiryAlert !== 'NONE' && app.earliestExpiryOn ? (
        <Alert tone={app.expiryAlert === 'EXPIRED' ? 'error' : 'warning'} title={t('notary.alert.' + app.expiryAlert)}>
          <p>{t('notary.backoffice.expiryAlertBody', { date: format.date(app.earliestExpiryOn), count: app.expiryWarningDays })}</p>
        </Alert>
      ) : null}
      {!app.consentsInForce ? (
        <Alert tone="error" title={t('notary.backoffice.consentMissing')}>
          <p>{t('notary.backoffice.consentMissingBody')}</p>
        </Alert>
      ) : null}
      {app.decisionReason ? (
        <Alert tone="info" title={t('notary.backoffice.lastDecision')}>
          <p className="m-pre">{app.decisionReason}</p>
        </Alert>
      ) : null}

      <Card title={t('notary.backoffice.lookupsTitle')}>
        <p>{t('notary.backoffice.lookupsBody')}</p>
        <p className="m-actions">
          <a className="m-btn m-btn--secondary" href={notaryLookups.dnn} target="_blank" rel="noopener noreferrer">
            {t('notary.backoffice.lookupDnn')}
          </a>
          <a className="m-btn m-btn--secondary" href={notaryLookups.bar} target="_blank" rel="noopener noreferrer">
            {t('notary.backoffice.lookupBar')}
          </a>
        </p>
      </Card>

      <div className="m-split">
        <div>
          <Card title={t('notary.steps.person')}>
            <dl className="m-dl">
              <Row label={t('notary.fields.fullName')}>{text(app.fullName)}</Row>
              <Row label={t('notary.fields.idType')}>{app.idType ? t('notary.idType.' + app.idType) : t('notary.backoffice.notDeclared')}</Row>
              <Row label={t('notary.fields.idNumber')}>
                {detail.idNumber ?? (app.idNumberLast4 ? t('notary.backoffice.idLast4', { last4: app.idNumberLast4 }) : t('notary.backoffice.notDeclared'))}
              </Row>
              <Row label={t('notary.backoffice.identityMatchLabel')}>
                <Badge tone={detail.identityMatch === 'MATCH' ? 'success' : detail.identityMatch === 'MISMATCH' ? 'error' : 'neutral'}>
                  {t('notary.backoffice.identityMatch.' + detail.identityMatch)}
                </Badge>{' '}
                {detail.identityRank !== null ? t('notary.backoffice.identityRank', { rank: detail.identityRank }) : ''}
              </Row>
              <Row label={t('notary.fields.professionalEmail')}>{text(app.professionalEmail)}</Row>
              <Row label={t('notary.fields.professionalPhone')}>{text(app.professionalPhone)}</Row>
            </dl>
          </Card>

          <Card title={t('notary.steps.bar')}>
            <dl className="m-dl">
              <Row label={t('notary.fields.barCardNumber')}>{text(app.barCardNumber)}</Row>
              <Row label={t('notary.fields.barAdmissionDate')}>{date(app.barAdmissionDate)}</Row>
              <Row label={t('notary.fields.barStandingDeclared')}>{yesNo(app.barStandingDeclared)}</Row>
              <Row label={t('notary.fields.barStandingCertificateDate')}>{date(app.barStandingCertificateDate)}</Row>
              <Row label={t('notary.fields.barStandingValidUntil')}>{date(app.barStandingValidUntil)}</Row>
            </dl>
            <CredentialControl detail={detail} credential="BAR_STANDING" />
          </Card>

          <Card title={t('notary.steps.dnn')}>
            <dl className="m-dl">
              <Row label={t('notary.fields.dnnNotaryCode')}>{text(app.dnnNotaryCode)}</Row>
              <Row label={t('notary.fields.dnnEnabledSince')}>{date(app.dnnEnabledSince)}</Row>
              <Row label={t('notary.fields.dnnCertificateExpiresOn')}>{date(app.dnnCertificateExpiresOn)}</Row>
              <Row label={t('notary.fields.dnnNoSuspensionDeclared')}>{yesNo(app.dnnNoSuspensionDeclared)}</Row>
            </dl>
            <CredentialControl detail={detail} credential="DNN_HABILITATION" />
            <dl className="m-dl">
              <Row label={t('notary.fields.digitalSignature')}>{yesNo(app.digitalSignature)}</Row>
              {app.digitalSignature ? (
                <Row label={t('notary.fields.digitalSignatureExpiresOn')}>{date(app.digitalSignatureExpiresOn)}</Row>
              ) : null}
            </dl>
            <CredentialControl detail={detail} credential="DIGITAL_SIGNATURE" />
          </Card>

          <Card title={t('notary.steps.office')}>
            <dl className="m-dl">
              <Row label={t('notary.fields.officeName')}>{text(app.officeName)}</Row>
              <Row label={t('notary.fields.officeProvince')}>
                {app.officeProvince ? t('province.' + app.officeProvince) : t('notary.backoffice.notDeclared')}
              </Row>
              <Row label={t('notary.fields.officeCanton')}>{text(app.officeCanton)}</Row>
              <Row label={t('notary.fields.officeDistrict')}>{text(app.officeDistrict)}</Row>
              <Row label={t('notary.fields.officeAddress')}>{text(app.officeAddress)}</Row>
              <Row label={t('notary.fields.officePhone')}>{text(app.officePhone)}</Row>
              <Row label={t('notary.fields.officeHours')}>
                {app.officeHours.length === 0
                  ? t('notary.backoffice.notDeclared')
                  : app.officeHours
                      .map((slot) => t('notary.backoffice.slot', { day: t('notary.weekDay.' + slot.day), from: slot.opensAt, to: slot.closesAt }))
                      .join('; ')}
              </Row>
              <Row label={t('notary.fields.serviceModalities')}>
                {app.serviceModalities.map((modality) => t('notary.modality.' + modality)).join(', ') || t('notary.backoffice.notDeclared')}
              </Row>
              <Row label={t('notary.fields.offersDigitalDeed')}>{yesNo(app.offersDigitalDeed)}</Row>
              <Row label={t('notary.fields.coverageProvinces')}>
                {app.coverageProvinces.map((province) => t('province.' + province)).join(', ') || t('notary.backoffice.notDeclared')}
              </Row>
            </dl>
          </Card>

          <Card title={t('notary.steps.policy')}>
            <dl className="m-dl">
              <Row label={t('notary.fields.policyInsurer')}>{text(app.policyInsurer)}</Row>
              <Row label={t('notary.fields.policyNumber')}>{text(app.policyNumber)}</Row>
              <Row label={t('notary.fields.policyAmount')}>
                {app.policyAmount !== null ? format.price(app.policyAmount, app.policyCurrency) : t('notary.backoffice.notDeclared')}
              </Row>
              <Row label={t('notary.fields.policyValidFrom')}>{date(app.policyValidFrom)}</Row>
              <Row label={t('notary.fields.policyValidUntil')}>{date(app.policyValidUntil)}</Row>
            </dl>
            <CredentialControl detail={detail} credential="LIABILITY_POLICY" />
          </Card>

          <Card title={t('notary.backoffice.consentsTitle')}>
            <dl className="m-dl">
              <Row label={t('notary.backoffice.dataConsent')}>
                {app.dataConsentAt
                  ? t('notary.backoffice.acceptedOn', { version: app.dataConsentVersion ?? '', date: format.dateTime(app.dataConsentAt) })
                  : t('common.no')}
                {app.dataConsentRevokedAt ? (
                  <span className="m-field__hint">
                    {' '}
                    {t('notary.backoffice.revokedOn', {
                      version: app.dataConsentRevokedVersion ?? '',
                      date: format.dateTime(app.dataConsentRevokedAt),
                      user: app.dataConsentRevokedBy ?? '',
                    })}
                  </span>
                ) : null}
              </Row>
              <Row label={t('notary.backoffice.terms')}>
                {app.termsAcceptedAt
                  ? t('notary.backoffice.acceptedOn', { version: app.termsVersion ?? '', date: format.dateTime(app.termsAcceptedAt) })
                  : t('common.no')}
                {app.termsRevokedAt ? (
                  <span className="m-field__hint">
                    {' '}
                    {t('notary.backoffice.revokedOn', {
                      version: app.termsRevokedVersion ?? '',
                      date: format.dateTime(app.termsRevokedAt),
                      user: app.termsRevokedBy ?? '',
                    })}
                  </span>
                ) : null}
              </Row>
            </dl>
          </Card>
        </div>

        <div>
          <Card title={t('notary.steps.documents')}>
            {app.documents.map((document) => (
              <DocumentReview key={document.type} detail={detail} document={document} />
            ))}
          </Card>
          <Card title={t('notary.backoffice.decisionsTitle')}>
            <Decisions detail={detail} />
          </Card>
          <Card title={t('notary.backoffice.historyTitle')}>
            {detail.history.length === 0 ? <p className="m-empty">{t('notary.backoffice.noHistory')}</p> : null}
            <ul>
              {detail.history.map((change, index) => (
                <li key={String(index) + change.changedAt}>
                  {change.fromStatus
                    ? t('notary.backoffice.historyEntry', {
                        from: t('notary.status.' + change.fromStatus),
                        to: t('notary.status.' + change.toStatus),
                        date: format.dateTime(change.changedAt),
                        user: change.changedBy,
                      })
                    : t('notary.backoffice.historyCreated', {
                        to: t('notary.status.' + change.toStatus),
                        date: format.dateTime(change.changedAt),
                        user: change.changedBy,
                      })}
                  {change.reason ? <span className="m-pre"> {change.reason}</span> : null}
                </li>
              ))}
            </ul>
          </Card>
        </div>
      </div>
    </>
  );
}

/** Detalle de un notario: verificacion por certificacion y por documento, y decisiones del administrador. */
export function NotaryDetailPage() {
  const { t } = useTranslation();
  const { applicationId } = useParams();
  const notary = useAdminNotary(applicationId);

  return (
    <>
      <PageTitle subtitle={t('notary.backoffice.detailSubtitle')}>
        {notary.data?.application.fullName ?? t('notary.backoffice.detailTitle')}
      </PageTitle>
      <p>
        <Link to="/notaries">{t('backoffice.back')}</Link>
      </p>
      {notary.isLoading ? <Loading /> : null}
      <ErrorAlert error={notary.error} />
      {notary.data ? <DetailView detail={notary.data} /> : null}
    </>
  );
}
