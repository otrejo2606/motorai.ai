import { useState, type ReactNode } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  CASE_DOCUMENT_TYPES,
  CHECK_STATUSES,
  TRANSFER_COST_PAYERS,
  acceptFor,
  shortHash,
  useDeedTemplates,
  useNotaryCase,
  useNotaryCaseAction,
  useNotaryCaseEvents,
  useNotaryCaseLinks,
  useNotaryDraftDiff,
  useUploadWithProgress,
  type CaseCheck,
  type CaseDetail,
  type CaseDocumentType,
  type CaseParty,
  type CheckStatus,
  type InviteLink,
  type RegistryAction,
  type TransferCostPayer,
} from '@motoria/api';
import {
  Alert,
  Button,
  ComboboxField,
  Dialog,
  ErrorAlert,
  FileField,
  Loading,
  SelectField,
  TextAreaField,
  TextField,
  costaRicaLocalToIso,
  useBreadcrumbs,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../../config';
import { NotaryShell } from './NotaryShell';
import {
  AcceptanceList,
  CheckGrid,
  CostsTable,
  DeedDiff,
  DeedDocument,
  EventList,
  Pill,
  StageRail,
  documentTone,
  openSigned,
  useMoney,
  FiscalCheckNotice,
  ExternalNotice,
  casePrice,
} from './caseParts';
import { InviteLinks } from './ExternalCasePage';
import { defaultParty, documentRows, isoDate, latestByType, parseAmount } from './caseLogic';
import { changeCount } from './deedMarkdown';

type Panel =
  | { kind: 'none' }
  | { kind: 'terms' }
  | { kind: 'draft' }
  | { kind: 'schedule' }
  | { kind: 'sign' }
  | { kind: 'registry'; action: RegistryAction }
  | { kind: 'offline' }
  | { kind: 'invoice' }
  | { kind: 'upload'; type: CaseDocumentType }
  | { kind: 'reject'; documentId: string }
  | { kind: 'check'; check: CaseCheck }
  | { kind: 'resolve'; requestId: string }
  | { kind: 'resend'; party: CaseParty }
  | { kind: 'cancel' }
  | { kind: 'log' };

/**
 * Expediente del notario (add-modulo-notarios), como el mockup aprobado: etapas a la izquierda; partes, verificaciones,
 * borrador y documentos al centro; aceptacion, gastos, firma y Registro a la derecha.
 */
export function NotaryCasePage() {
  const { caseId = '' } = useParams();
  const { t } = useTranslation();
  const query = useNotaryCase(caseId);
  const [panel, setPanel] = useState<Panel>({ kind: 'none' });
  // Migas: Inicio › Notarios › Expedientes › Expediente N.
  const caseNumber = query.data?.caseNumber;
  useBreadcrumbs(caseNumber ? { current: t('crumbs.notaryCaseNumber', { number: caseNumber }) } : null);

  if (query.isLoading) {
    return (
      <NotaryShell>
        <Loading />
      </NotaryShell>
    );
  }
  if (!query.data) {
    return (
      <NotaryShell>
        <ErrorAlert error={query.error} />
        <Link to="/notary/cases">{t('notaryCase.backToList')}</Link>
      </NotaryShell>
    );
  }
  const detail = query.data;
  const close = () => setPanel({ kind: 'none' });

  return (
    <NotaryShell officeName={detail.notary?.officeName ?? detail.notary?.fullName}>
      <CaseHeader detail={detail}>
        {detail.origin === 'EXTERNAL' && detail.actions.includes('CANCEL') ? (
          <button type="button" className="m-ncase-linkbtn" onClick={() => setPanel({ kind: 'cancel' })}>
            {t('notaryCase.external.cancel')}
          </button>
        ) : null}
      </CaseHeader>
      {detail.origin === 'EXTERNAL' ? <ExternalNotice /> : null}
      {detail.status === 'CANCELLED' && detail.cancellationReason ? (
        <p className="m-ncase-note m-ncase-note--warn">{t('notaryCase.cancelled', { reason: detail.cancellationReason })}</p>
      ) : null}
      <div className="m-ncase-grid">
        <StageRail
          detail={detail}
          footer={
            <button type="button" className="m-ncase-linkbtn" onClick={() => setPanel({ kind: 'log' })}>
              {t('notaryCase.events.summary', { count: detail.eventCount })} · <strong>{t('notaryCase.events.open')}</strong>
            </button>
          }
        />
        <div className="m-ncase-col">
          <PartiesCard
            detail={detail}
            onCheck={(check) => setPanel({ kind: 'check', check })}
            onTerms={() => setPanel({ kind: 'terms' })}
            onResend={(party) => setPanel({ kind: 'resend', party })}
          />
          <DraftCard detail={detail} onEdit={() => setPanel({ kind: 'draft' })} />
          <DocumentsCard
            detail={detail}
            onUpload={(type) => setPanel({ kind: 'upload', type })}
            onReject={(documentId) => setPanel({ kind: 'reject', documentId })}
          />
        </div>
        <div className="m-ncase-col">
          <AcceptanceCard detail={detail} onResolve={(requestId) => setPanel({ kind: 'resolve', requestId })} />
          <FeesCard detail={detail} onOffline={() => setPanel({ kind: 'offline' })} onInvoice={() => setPanel({ kind: 'invoice' })} onTerms={() => setPanel({ kind: 'terms' })} />
          <SigningCard detail={detail} open={setPanel} />
        </div>
      </div>
      {panel.kind === 'terms' ? <TermsDialog detail={detail} onClose={close} /> : null}
      {panel.kind === 'draft' ? <DraftDialog detail={detail} onClose={close} /> : null}
      {panel.kind === 'schedule' ? <ScheduleDialog detail={detail} onClose={close} /> : null}
      {panel.kind === 'sign' ? <SignDialog detail={detail} onClose={close} /> : null}
      {panel.kind === 'registry' ? <RegistryDialog detail={detail} action={panel.action} onClose={close} /> : null}
      {panel.kind === 'offline' ? <TextActionDialog detail={detail} mode="offline" onClose={close} /> : null}
      {panel.kind === 'invoice' ? <TextActionDialog detail={detail} mode="invoice" onClose={close} /> : null}
      {panel.kind === 'upload' ? <UploadDialog detail={detail} initialType={panel.type} onClose={close} /> : null}
      {panel.kind === 'reject' ? <RejectDialog detail={detail} documentId={panel.documentId} onClose={close} /> : null}
      {panel.kind === 'check' ? <CheckDialog detail={detail} check={panel.check} onClose={close} /> : null}
      {panel.kind === 'resolve' ? <ResolveDialog detail={detail} requestId={panel.requestId} onClose={close} /> : null}
      {panel.kind === 'resend' ? <ResendInviteDialog detail={detail} party={panel.party} onClose={close} /> : null}
      {panel.kind === 'cancel' ? <CancelDialog detail={detail} onClose={close} /> : null}
      {panel.kind === 'log' ? <LogDialog detail={detail} onClose={close} /> : null}
    </NotaryShell>
  );
}

export function CaseHeader({ detail, children }: { detail: CaseDetail; children?: ReactNode }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const money = useMoney();
  const vehicle = [detail.vehicle.brand, detail.vehicle.style, detail.vehicle.year].filter(Boolean).join(' ') || detail.title;
  return (
    <header className="m-ncase-head">
      <div>
        <p className="m-ncase-head__crumb">
          <Link to={detail.viewerRole === 'MOTORIA' ? '/transfers' : '/notary/cases'}>{t('notaryCase.backToList')}</Link>
        </p>
        <h1 className="m-ncase-head__title">
          {t('notaryCase.caseTitle', { number: detail.caseNumber ?? '', vehicle })}
        </h1>
        <p className="m-ncase-head__sub">
          {[
            detail.vehicle.plate ? t('notaryCase.plate', { plate: detail.vehicle.plate }) : null,
            t('notaryCase.price', { price: casePrice(detail, money, format.price) }),
            detail.terms.fiscalValue != null ? t('notaryCase.fiscal', { value: money(detail.terms.fiscalValue) }) : null,
            t('notaryCase.openedOn', { date: format.date(detail.createdAt) }),
          ]
            .filter(Boolean)
            .join(' · ')}
        </p>
      </div>
      <div className="m-ncase-head__side">
        {detail.origin === 'EXTERNAL' ? <Pill tone="warn">{t('notaryCase.origin.EXTERNAL')}</Pill> : null}
        <span className={'m-ncase-status m-ncase-status--' + detail.stage.toLowerCase()}>{t('transfers.status.' + detail.status)}</span>
        {children}
      </div>
    </header>
  );
}

function Card({ title, step, aside, children, className }: { title: ReactNode; step?: number; aside?: ReactNode; children: ReactNode; className?: string }) {
  return (
    <section className={'m-ncase-card' + (className ? ' ' + className : '')}>
      <header className="m-ncase-card__head">
        <h2 className="m-ncase-card__title">{title}</h2>
        {aside}
      </header>
      {children}
      {step ? <span className="m-visually-hidden">{step}</span> : null}
    </section>
  );
}

function PartiesCard({
  detail,
  onCheck,
  onTerms,
  onResend,
}: {
  detail: CaseDetail;
  onCheck: (check: CaseCheck) => void;
  onTerms: () => void;
  onResend: (party: CaseParty) => void;
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const canCheck = detail.actions.includes('CHECKS');
  const canResend = detail.actions.includes('RESEND_INVITE');
  const inviteOf = (party: CaseParty) => (detail.invites ?? []).find((invite) => invite.party === party);
  return (
    <Card
      title={t('notaryCase.partiesTitle')}
      aside={
        detail.actions.includes('EDIT_TERMS') ? (
          <button type="button" className="m-ncase-linkbtn" onClick={onTerms}>
            {t('notaryCase.terms.edit')}
          </button>
        ) : null
      }
    >
      <div className="m-ncase-parties">
        {[detail.seller, detail.buyer].map((party) => (
          <article key={party.role} className="m-ncase-party">
            <span className="m-ncase-eyebrow">{t('notaryCase.party.' + party.role)}</span>
            <strong>{party.fullName ?? t('notaryCase.unknownName')}</strong>
            <span>
              {party.idNumber ? t('notaryCase.idNumber', { number: party.idNumber }) : t('notaryCase.idHidden')}
              {' · '}
              <span className={party.identityVerified ? 'm-ncase-ok' : 'm-ncase-warn'}>
                {party.identityVerified ? t('notaryCase.identityVerified') : t('notaryCase.identityPending')}
              </span>
            </span>
            {party.contact ? (
              <small>{[party.contact.phone, party.contact.email].filter(Boolean).join(' · ')}</small>
            ) : (
              <small className="m-ncase-muted">{party.consentInForce ? '' : t('notaryCase.consentMissing')}</small>
            )}
            {party.linked === false ? (
              <InviteStatus
                state={inviteOf(party.role)?.state ?? 'PENDING'}
                expiresAt={format.dateTime(inviteOf(party.role)?.expiresAt)}
                sendsLeft={inviteOf(party.role)?.sendsLeft ?? 0}
                onResend={canResend ? () => onResend(party.role) : undefined}
              />
            ) : null}
          </article>
        ))}
      </div>
      <CheckGrid
        checks={detail.checks}
        action={
          canCheck
            ? (check) => (
                <button type="button" className="m-ncase-linkbtn m-ncase-check__edit" onClick={() => onCheck(check)}>
                  {t('notaryCase.checkEdit')}
                  <span className="m-visually-hidden"> {t('notaryCase.check.' + check.kind)}</span>
                </button>
              )
            : undefined
        }
      />
    </Card>
  );
}

/** Parte de un trámite externo que aún no entra al expediente: estado de su invitación y enlace nuevo. */
function InviteStatus({ state, expiresAt, sendsLeft, onResend }: { state: string; expiresAt: string; sendsLeft: number; onResend?: () => void }) {
  const { t } = useTranslation();
  return (
    <small className="m-ncase-warn">
      {t('notaryCase.external.inviteState.' + state)}
      {state === 'PENDING' && expiresAt ? ' · ' + t('notaryCase.external.inviteExpires', { date: expiresAt }) : ''}
      {onResend ? (
        <>
          {' · '}
          <button type="button" className="m-ncase-linkbtn" disabled={sendsLeft <= 0} onClick={onResend}>
            {t('notaryCase.external.resend')}
          </button>
        </>
      ) : null}
    </small>
  );
}

function DraftCard({ detail, onEdit }: { detail: CaseDetail; onEdit: () => void }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const actions = useNotaryCaseAction(detail.id);
  const links = useNotaryCaseLinks(detail.id);
  const [compare, setCompare] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const latest = detail.draft.latestVersion;
  const version = detail.draft.versions.find((item) => item.version === latest);
  const diff = useNotaryDraftDiff(detail.id, compare && latest ? latest - 1 : null, compare ? latest : null);
  const canSend = detail.actions.includes('SEND_DRAFT') && latest != null;
  const alreadySent = latest != null && detail.draft.reviewVersion === latest;

  return (
    <Card
      title={t('notaryCase.draft.title')}
      aside={
        latest ? (
          <span className="m-ncase-card__meta">
            <Pill tone={alreadySent ? 'ok' : 'info'}>{alreadySent ? t('notaryCase.draft.inReview') : t('notaryCase.draft.notSent')}</Pill>
            <span>
              {t('notaryCase.draft.versionMeta', { version: latest, at: format.dateTime(version?.createdAt) })}
              {latest > 1 ? (
                <>
                  {' · '}
                  <button type="button" className="m-ncase-linkbtn" aria-pressed={compare} onClick={() => setCompare(!compare)}>
                    {compare ? t('notaryCase.draft.hideCompare') : t('notaryCase.draft.compare', { version: latest - 1 })}
                  </button>
                </>
              ) : null}
            </span>
          </span>
        ) : null
      }
    >
      {detail.draft.body ? (
        compare && diff.data ? (
          <>
            <p className="m-ncase-muted">{t('notaryCase.draft.changes', { count: changeCount(diff.data.parts), from: diff.data.from, to: diff.data.to })}</p>
            <DeedDiff parts={diff.data.parts} />
          </>
        ) : (
          <DeedDocument body={detail.draft.body} />
        )
      ) : (
        <div className="m-ncase-empty">
          <p>{t('notaryCase.draft.none')}</p>
        </div>
      )}
      {detail.draft.pendingFields.length > 0 ? (
        <p className="m-ncase-note m-ncase-note--warn">{t('notaryCase.draft.pending', { fields: detail.draft.pendingFields.join(', ') })}</p>
      ) : null}
      {version ? (
        <p className="m-ncase-hash" title={version.pdfSha256}>
          {t('notaryCase.draft.hash', { hash: shortHash(version.pdfSha256) })}
        </p>
      ) : null}
      <ErrorAlert error={error ?? actions.sendDraft.error} />
      <div className="m-ncase-actions">
        {detail.actions.includes('EDIT_DRAFT') ? (
          <Button variant="secondary" onClick={onEdit}>
            {latest ? t('notaryCase.draft.edit') : t('notaryCase.draft.create')}
          </Button>
        ) : null}
        {latest ? (
          <Button
            variant="secondary"
            onClick={() => {
              setError(null);
              openSigned(() => links.draftPdf(latest)).catch(setError);
            }}
          >
            {t('notaryCase.draft.pdf')}
          </Button>
        ) : null}
        {canSend && !alreadySent ? (
          <Button loading={actions.sendDraft.isPending} onClick={() => actions.sendDraft.mutate(latest)}>
            {t('notaryCase.draft.send')}
          </Button>
        ) : null}
        {alreadySent ? <span className="m-ncase-muted">{t('notaryCase.draft.sent', { version: latest })}</span> : null}
      </div>
    </Card>
  );
}

function DocumentsCard({
  detail,
  onUpload,
  onReject,
}: {
  detail: CaseDetail;
  onUpload: (type: CaseDocumentType) => void;
  onReject: (documentId: string) => void;
}) {
  const { t } = useTranslation();
  const actions = useNotaryCaseAction(detail.id);
  const links = useNotaryCaseLinks(detail.id);
  const [error, setError] = useState<unknown>(null);
  const latest = latestByType(detail.documents);
  const canManage = detail.actions.includes('DOCUMENTS');
  return (
    <Card title={t('notaryCase.documents.title')}>
      <ul className="m-ncase-docs">
        {documentRows(detail).map((type) => {
          const document = latest.get(type);
          const tone = documentTone(document);
          return (
            <li key={type}>
              <span>
                {t('notaryCase.documentType.' + type)}
                {document?.rejectionReason ? <small className="m-ncase-bad">{document.rejectionReason}</small> : null}
              </span>
              <span className="m-ncase-docs__side">
                <Pill tone={tone}>
                  {document
                    ? t('notaryCase.documents.review.' + document.reviewStatus)
                    : t('notaryCase.documents.missing', { party: t('notaryCase.partyOf.' + defaultParty(type)) })}
                </Pill>
                {document ? (
                  <button
                    type="button"
                    className="m-ncase-linkbtn"
                    onClick={() => {
                      setError(null);
                      openSigned(() => links.document(document.id)).catch(setError);
                    }}
                  >
                    {t('notaryCase.documents.open')}
                  </button>
                ) : null}
                {canManage && document?.reviewStatus === 'PENDING' ? (
                  <>
                    <button
                      type="button"
                      className="m-ncase-linkbtn"
                      onClick={() => actions.review.mutate({ documentId: document.id, approved: true })}
                    >
                      {t('notaryCase.documents.approve')}
                    </button>
                    <button type="button" className="m-ncase-linkbtn m-ncase-bad" onClick={() => onReject(document.id)}>
                      {t('notaryCase.documents.reject')}
                    </button>
                  </>
                ) : null}
                {canManage && (!document || document.reviewStatus === 'REJECTED') ? (
                  <button type="button" className="m-ncase-linkbtn" onClick={() => onUpload(type)}>
                    {t('notaryCase.documents.upload')}
                  </button>
                ) : null}
              </span>
            </li>
          );
        })}
      </ul>
      <ErrorAlert error={error ?? actions.review.error} />
      {canManage ? (
        <div className="m-ncase-actions">
          <Button variant="secondary" onClick={() => onUpload('OTHER')}>
            {t('notaryCase.documents.add')}
          </Button>
        </div>
      ) : null}
      <p className="m-ncase-muted">{t('notaryCase.documents.privacy')}</p>
    </Card>
  );
}

function AcceptanceCard({ detail, onResolve }: { detail: CaseDetail; onResolve: (requestId: string) => void }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const open = detail.changeRequests.filter((request) => !request.resolvedAt);
  return (
    <Card
      title={
        detail.acceptance.version
          ? t('notaryCase.acceptance.titleVersion', { version: detail.acceptance.version })
          : t('notaryCase.acceptance.title')
      }
    >
      {detail.acceptance.version ? (
        <AcceptanceList detail={detail} />
      ) : (
        <p className="m-ncase-muted">{t('notaryCase.acceptance.notSent')}</p>
      )}
      {open.length > 0 ? (
        <ul className="m-ncase-requests">
          {open.map((request) => (
            <li key={request.id}>
              <span>
                <strong>{t('notaryCase.acceptance.request', { party: t('notaryCase.party.' + request.party), version: request.version })}</strong>
                <q>{request.comment}</q>
                <small>{format.dateTime(request.createdAt)}</small>
              </span>
              <button type="button" className="m-ncase-linkbtn" onClick={() => onResolve(request.id)}>
                {t('notaryCase.acceptance.resolve')}
              </button>
            </li>
          ))}
        </ul>
      ) : null}
      <p className="m-ncase-muted">{t('notaryCase.acceptance.evidence')}</p>
    </Card>
  );
}

function FeesCard({ detail, onOffline, onInvoice, onTerms }: { detail: CaseDetail; onOffline: () => void; onInvoice: () => void; onTerms: () => void }) {
  const { t } = useTranslation();
  return (
    <Card
      title={t('notaryCase.fees.title')}
      aside={detail.fees.paidAt ? <Pill tone="ok">{t('notaryCase.fees.paid')}</Pill> : null}
    >
      <CostsTable fees={detail.fees} />
      {detail.fees.source ? <p className="m-ncase-source">{t('notaryCase.fees.source', { source: detail.fees.source })}</p> : null}
      {detail.terms.feeReviewStatus === 'PENDING' ? <Alert tone="warning">{t('notaryCase.terms.underReview')}</Alert> : null}
      <FiscalCheckNotice check={detail.terms.fiscalCheck} />
      <div className="m-ncase-actions">
        {detail.actions.includes('EDIT_TERMS') ? (
          <Button variant="secondary" onClick={onTerms}>
            {t('notaryCase.fees.adjust')}
          </Button>
        ) : null}
        {detail.actions.includes('RECORD_PAYMENT') ? (
          <Button variant="secondary" onClick={onOffline}>
            {t('notaryCase.fees.recordOffline')}
          </Button>
        ) : null}
        {detail.actions.includes('INVOICE') ? (
          <Button variant="secondary" onClick={onInvoice}>
            {detail.fees.invoiceNumber ? t('notaryCase.fees.changeInvoice') : t('notaryCase.fees.recordInvoice')}
          </Button>
        ) : null}
      </div>
    </Card>
  );
}

function SigningCard({ detail, open }: { detail: CaseDetail; open: (panel: Panel) => void }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const { signing, registry } = detail;
  return (
    <Card title={t('notaryCase.signing.title')}>
      <div className={'m-ncase-option' + (signing.mode === 'IN_PERSON' ? ' is-selected' : '')}>
        <strong>{t('notaryCase.signing.inPerson')}</strong>
        <small>
          {signing.deedNumber
            ? t('notaryCase.signing.signed', {
                number: signing.deedNumber,
                ref: signing.protocolRef ?? '',
                date: format.date(signing.signedOn),
              })
            : signing.scheduledAt
              ? t('notaryCase.signing.appointment', { at: format.dateTime(signing.scheduledAt), place: signing.place ?? '' })
              : t('notaryCase.signing.notScheduled')}
        </small>
        <div className="m-ncase-actions">
          {detail.actions.includes('SCHEDULE') ? (
            <Button variant="secondary" onClick={() => open({ kind: 'schedule' })}>
              {signing.scheduledAt ? t('notaryCase.signing.reschedule') : t('notaryCase.signing.schedule')}
            </Button>
          ) : null}
          {detail.actions.includes('SIGN') ? <Button onClick={() => open({ kind: 'sign' })}>{t('notaryCase.signing.markSigned')}</Button> : null}
        </div>
      </div>
      <div className="m-ncase-option is-disabled" aria-disabled="true">
        <strong>{t('notaryCase.signing.digital')}</strong>
        <small>{signing.digitalAvailable ? t('notaryCase.signing.digitalReady') : t('notaryCase.signing.digitalPending')}</small>
      </div>
      <div className={'m-ncase-option' + (registry.presentationNumber ? ' is-selected' : '')}>
        <strong>{t('notaryCase.registry.title')}</strong>
        <small>
          {registry.registeredOn
            ? t('notaryCase.registry.registered', { date: format.date(registry.registeredOn), number: registry.presentationNumber ?? '' })
            : registry.defects
              ? t('notaryCase.registry.defective', { defects: registry.defects })
              : registry.presentationNumber
                ? t('notaryCase.registry.presented', { number: registry.presentationNumber, date: format.date(registry.presentedOn) })
                : t('notaryCase.registry.hint')}
        </small>
        <div className="m-ncase-actions">
          {detail.actions.includes('PRESENT') ? (
            <Button variant="secondary" onClick={() => open({ kind: 'registry', action: 'PRESENT' })}>
              {detail.status === 'DEFECTIVE' ? t('notaryCase.registry.represent') : t('notaryCase.registry.present')}
            </Button>
          ) : null}
          {detail.actions.includes('DEFECTIVE') ? (
            <Button variant="secondary" onClick={() => open({ kind: 'registry', action: 'DEFECTIVE' })}>
              {t('notaryCase.registry.markDefective')}
            </Button>
          ) : null}
          {detail.actions.includes('REGISTER') ? (
            <Button onClick={() => open({ kind: 'registry', action: 'REGISTER' })}>{t('notaryCase.registry.markRegistered')}</Button>
          ) : null}
        </div>
      </div>
    </Card>
  );
}

// ---------- Dialogos ----------

function DialogFooter({ onClose, onSubmit, loading, disabled, label }: { onClose: () => void; onSubmit: () => void; loading?: boolean; disabled?: boolean; label: string }) {
  const { t } = useTranslation();
  return (
    <>
      <Button variant="secondary" onClick={onClose}>
        {t('notaryCase.cancel')}
      </Button>
      <Button loading={loading} disabled={disabled} onClick={onSubmit}>
        {label}
      </Button>
    </>
  );
}

function TermsDialog({ detail, onClose }: { detail: CaseDetail; onClose: () => void }) {
  const { t } = useTranslation();
  const actions = useNotaryCaseAction(detail.id);
  const payerOptions = useEnumOptions(TRANSFER_COST_PAYERS, 'transfers.payer');
  const [price, setPrice] = useState(detail.terms.agreedPrice?.toString() ?? '');
  const [fiscal, setFiscal] = useState(detail.terms.fiscalValue?.toString() ?? '');
  const [payer, setPayer] = useState<TransferCostPayer>(detail.terms.costPayer);
  const [override, setOverride] = useState(detail.terms.feeOverride?.toString() ?? '');
  const [reason, setReason] = useState(detail.terms.feeOverrideReason ?? '');
  const overrideValue = parseAmount(override);
  const needsReason = overrideValue != null && reason.trim() === '';
  const submit = () =>
    actions.terms.mutate(
      {
        agreedPrice: parseAmount(price),
        fiscalValue: parseAmount(fiscal),
        costPayer: payer,
        feeOverride: overrideValue,
        feeOverrideReason: overrideValue != null ? reason.trim() : null,
      },
      { onSuccess: onClose },
    );
  return (
    <Dialog open title={t('notaryCase.terms.title')} onClose={onClose} footer={<DialogFooter onClose={onClose} onSubmit={submit} loading={actions.terms.isPending} disabled={needsReason} label={t('notaryCase.save')} />}>
      <TextField label={t('notaryCase.terms.price')} inputMode="numeric" value={price} onChange={(event) => setPrice(event.target.value)} />
      <TextField label={t('notaryCase.terms.fiscal')} hint={t('notaryCase.terms.fiscalHint')} inputMode="numeric" value={fiscal} onChange={(event) => setFiscal(event.target.value)} />
      <SelectField label={t('notaryCase.terms.payer')} options={payerOptions} value={payer} onChange={(event) => setPayer(event.target.value as TransferCostPayer)} />
      <Alert tone="info">{t('notaryCase.terms.reviewHint')}</Alert>
      <TextField label={t('notaryCase.terms.override')} hint={t('notaryCase.terms.overrideHint')} inputMode="numeric" value={override} onChange={(event) => setOverride(event.target.value)} />
      {overrideValue != null ? (
        <TextAreaField
          label={t('notaryCase.terms.reason')}
          hint={t('notaryCase.terms.reasonHint')}
          required
          maxLength={500}
          value={reason}
          error={needsReason ? t('notaryCase.terms.reasonRequired') : undefined}
          onChange={(event) => setReason(event.target.value)}
        />
      ) : null}
      <ErrorAlert error={actions.terms.error} />
    </Dialog>
  );
}

function DraftDialog({ detail, onClose }: { detail: CaseDetail; onClose: () => void }) {
  const { t } = useTranslation();
  const actions = useNotaryCaseAction(detail.id);
  const templates = useDeedTemplates('notary');
  const [templateId, setTemplateId] = useState('');
  const [body, setBody] = useState(detail.draft.body ?? '');
  const [note, setNote] = useState('');
  const options = (templates.data ?? [])
    .filter((template) => template.active)
    .map((template) => ({ value: template.id, label: template.name + (template.global ? ' · ' + t('notaryCase.templates.global') : '') }));
  const generate = () =>
    actions.generate.mutate(templateId, {
      onSuccess: (result) => setBody(result.body),
    });
  const save = () =>
    actions.saveDraft.mutate({ body, templateId: templateId || null, changeNote: note.trim() || undefined }, { onSuccess: onClose });
  return (
    <Dialog
      open
      size="wide"
      title={detail.draft.latestVersion ? t('notaryCase.draft.editTitle', { version: detail.draft.latestVersion + 1 }) : t('notaryCase.draft.create')}
      onClose={onClose}
      footer={<DialogFooter onClose={onClose} onSubmit={save} loading={actions.saveDraft.isPending} disabled={body.trim() === ''} label={t('notaryCase.draft.saveVersion')} />}
    >
      <div className="m-ncase-inline">
        <ComboboxField
          label={t('notaryCase.draft.template')}
          placeholder={t('notaryCase.draft.templatePlaceholder')}
          options={options}
          value={templateId}
          onChange={(event) => setTemplateId(event.target.value)}
        />
        <Button variant="secondary" disabled={!templateId} loading={actions.generate.isPending} onClick={generate}>
          {t('notaryCase.draft.generate')}
        </Button>
      </div>
      <TextAreaField
        label={t('notaryCase.draft.body')}
        hint={t('notaryCase.draft.bodyHint', { example: '{{vendedor.nombre}}' })}
        className="m-ncase-editor"
        rows={16}
        value={body}
        onChange={(event) => setBody(event.target.value)}
      />
      <details className="m-ncase-preview">
        <summary>{t('notaryCase.draft.preview')}</summary>
        <DeedDocument body={body} compact />
      </details>
      <TextField label={t('notaryCase.draft.note')} hint={t('notaryCase.draft.noteHint')} maxLength={500} value={note} onChange={(event) => setNote(event.target.value)} />
      <Alert tone="info">{t('notaryCase.draft.versionInfo')}</Alert>
      <ErrorAlert error={actions.generate.error ?? actions.saveDraft.error} />
    </Dialog>
  );
}

function ScheduleDialog({ detail, onClose }: { detail: CaseDetail; onClose: () => void }) {
  const { t } = useTranslation();
  const actions = useNotaryCaseAction(detail.id);
  const [local, setLocal] = useState('');
  const [place, setPlace] = useState(detail.signing.place ?? detail.notary?.officeName ?? '');
  const iso = local ? costaRicaLocalToIso(local) : null;
  const submit = () => iso && actions.schedule.mutate({ scheduledAt: iso, place: place.trim() || undefined }, { onSuccess: onClose });
  return (
    <Dialog open title={t('notaryCase.signing.scheduleTitle')} onClose={onClose} footer={<DialogFooter onClose={onClose} onSubmit={submit} loading={actions.schedule.isPending} disabled={!iso} label={t('notaryCase.signing.schedule')} />}>
      <TextField type="datetime-local" label={t('notaryCase.signing.when')} required value={local} onChange={(event) => setLocal(event.target.value)} />
      <TextField label={t('notaryCase.signing.where')} maxLength={300} value={place} onChange={(event) => setPlace(event.target.value)} />
      <p className="m-ncase-muted">{t('notaryCase.signing.scheduleHint')}</p>
      <ErrorAlert error={actions.schedule.error} />
    </Dialog>
  );
}

function SignDialog({ detail, onClose }: { detail: CaseDetail; onClose: () => void }) {
  const { t } = useTranslation();
  const actions = useNotaryCaseAction(detail.id);
  const [number, setNumber] = useState('');
  const [ref, setRef] = useState('');
  const [date, setDate] = useState(new Date().toISOString().slice(0, 10));
  const signedOn = isoDate(date);
  const submit = () =>
    signedOn && actions.sign.mutate({ deedNumber: number.trim(), protocolRef: ref.trim() || undefined, signedOn }, { onSuccess: onClose });
  return (
    <Dialog open title={t('notaryCase.signing.signTitle')} onClose={onClose} footer={<DialogFooter onClose={onClose} onSubmit={submit} loading={actions.sign.isPending} disabled={!number.trim() || !signedOn} label={t('notaryCase.signing.markSigned')} />}>
      <TextField label={t('notaryCase.signing.deedNumber')} required maxLength={30} value={number} onChange={(event) => setNumber(event.target.value)} />
      <TextField label={t('notaryCase.signing.protocol')} hint={t('notaryCase.signing.protocolHint')} maxLength={120} value={ref} onChange={(event) => setRef(event.target.value)} />
      <TextField type="date" label={t('notaryCase.signing.signedOn')} required value={date} onChange={(event) => setDate(event.target.value)} />
      <ErrorAlert error={actions.sign.error} />
    </Dialog>
  );
}

function RegistryDialog({ detail, action, onClose }: { detail: CaseDetail; action: RegistryAction; onClose: () => void }) {
  const { t } = useTranslation();
  const actions = useNotaryCaseAction(detail.id);
  const [number, setNumber] = useState(detail.registry.presentationNumber ?? '');
  const [date, setDate] = useState(new Date().toISOString().slice(0, 10));
  const [defects, setDefects] = useState('');
  const day = isoDate(date);
  const invalid = !day || (action === 'PRESENT' && !number.trim()) || (action === 'DEFECTIVE' && !defects.trim());
  const submit = () =>
    day &&
    actions.registry.mutate(
      { action, date: day, presentationNumber: number.trim() || undefined, defects: defects.trim() || undefined },
      { onSuccess: onClose },
    );
  return (
    <Dialog open title={t('notaryCase.registry.dialog.' + action)} onClose={onClose} footer={<DialogFooter onClose={onClose} onSubmit={submit} loading={actions.registry.isPending} disabled={invalid} label={t('notaryCase.save')} />}>
      {action === 'PRESENT' ? (
        <TextField label={t('notaryCase.registry.number')} required maxLength={40} value={number} onChange={(event) => setNumber(event.target.value)} />
      ) : null}
      {action === 'DEFECTIVE' ? (
        <TextAreaField label={t('notaryCase.registry.defects')} required maxLength={2000} rows={4} value={defects} onChange={(event) => setDefects(event.target.value)} />
      ) : null}
      <TextField type="date" label={t('notaryCase.registry.date')} required value={date} onChange={(event) => setDate(event.target.value)} />
      <p className="m-ncase-muted">{t('notaryCase.registry.notifyHint')}</p>
      <ErrorAlert error={actions.registry.error} />
    </Dialog>
  );
}

function TextActionDialog({ detail, mode, onClose }: { detail: CaseDetail; mode: 'offline' | 'invoice'; onClose: () => void }) {
  const { t } = useTranslation();
  const actions = useNotaryCaseAction(detail.id);
  const [value, setValue] = useState(mode === 'invoice' ? (detail.fees.invoiceNumber ?? '') : '');
  const mutation = mode === 'offline' ? actions.offlinePayment : actions.invoice;
  const submit = () => mutation.mutate(value.trim(), { onSuccess: onClose });
  return (
    <Dialog open title={t('notaryCase.fees.dialog.' + mode)} onClose={onClose} footer={<DialogFooter onClose={onClose} onSubmit={submit} loading={mutation.isPending} disabled={!value.trim()} label={t('notaryCase.save')} />}>
      <TextField label={t('notaryCase.fees.dialogLabel.' + mode)} hint={t('notaryCase.fees.dialogHint.' + mode)} required maxLength={mode === 'offline' ? 120 : 60} value={value} onChange={(event) => setValue(event.target.value)} />
      <ErrorAlert error={mutation.error} />
    </Dialog>
  );
}

function UploadDialog({ detail, initialType, onClose }: { detail: CaseDetail; initialType: CaseDocumentType; onClose: () => void }) {
  const { t } = useTranslation();
  const actions = useNotaryCaseAction(detail.id);
  const { mutation: upload, progress } = useUploadWithProgress();
  const typeOptions = useEnumOptions(CASE_DOCUMENT_TYPES, 'notaryCase.documentType');
  const [type, setType] = useState<CaseDocumentType>(initialType);
  const [party, setParty] = useState<'SELLER' | 'BUYER' | 'NOTARY'>(defaultParty(initialType));
  const onFile = (file: File) =>
    upload.mutate(
      { file, kind: 'NOTARY_DOCUMENT' },
      { onSuccess: (media) => actions.upload.mutate({ type, party, mediaId: media.id }, { onSuccess: onClose }) },
    );
  return (
    <Dialog open title={t('notaryCase.documents.uploadTitle')} onClose={onClose}>
      <SelectField label={t('notaryCase.documents.type')} options={typeOptions} value={type} onChange={(event) => setType(event.target.value as CaseDocumentType)} />
      <SelectField
        label={t('notaryCase.documents.party')}
        options={(['SELLER', 'BUYER', 'NOTARY'] as const).map((value) => ({ value, label: t('notaryCase.partyOf.' + value) }))}
        value={party}
        onChange={(event) => setParty(event.target.value as 'SELLER' | 'BUYER' | 'NOTARY')}
      />
      <FileField label={t('notaryCase.documents.file')} hint={t('notaryCase.documents.fileHint')} accept={acceptFor('NOTARY_DOCUMENT')} disabled={upload.isPending || actions.upload.isPending} onFile={onFile} />
      {progress != null ? <progress max={1} value={progress} aria-label={t('notaryCase.documents.progress')} /> : null}
      <ErrorAlert error={upload.error ?? actions.upload.error} />
    </Dialog>
  );
}

function RejectDialog({ detail, documentId, onClose }: { detail: CaseDetail; documentId: string; onClose: () => void }) {
  const { t } = useTranslation();
  const actions = useNotaryCaseAction(detail.id);
  const [reason, setReason] = useState('');
  const submit = () => actions.review.mutate({ documentId, approved: false, reason: reason.trim() }, { onSuccess: onClose });
  return (
    <Dialog open title={t('notaryCase.documents.rejectTitle')} onClose={onClose} footer={<DialogFooter onClose={onClose} onSubmit={submit} loading={actions.review.isPending} disabled={!reason.trim()} label={t('notaryCase.documents.reject')} />}>
      <TextAreaField label={t('notaryCase.documents.rejectReason')} hint={t('notaryCase.documents.rejectHint')} required maxLength={500} value={reason} onChange={(event) => setReason(event.target.value)} />
      <ErrorAlert error={actions.review.error} />
    </Dialog>
  );
}

function CheckDialog({ detail, check, onClose }: { detail: CaseDetail; check: CaseCheck; onClose: () => void }) {
  const { t } = useTranslation();
  const actions = useNotaryCaseAction(detail.id);
  const statusOptions = useEnumOptions(CHECK_STATUSES, 'notaryCase.checkStatus');
  const [status, setStatus] = useState<CheckStatus>(check.status);
  const [note, setNote] = useState(check.detail ?? '');
  const [evidence, setEvidence] = useState(check.evidenceDocumentId ?? '');
  const evidenceOptions = detail.documents.map((document) => ({ value: document.id, label: t('notaryCase.documentType.' + document.type) }));
  const submit = () =>
    actions.check.mutate({ kind: check.kind, body: { status, detail: note.trim() || undefined, evidenceDocumentId: evidence || null } }, { onSuccess: onClose });
  return (
    <Dialog open title={t('notaryCase.checkTitle', { check: t('notaryCase.check.' + check.kind) })} onClose={onClose} footer={<DialogFooter onClose={onClose} onSubmit={submit} loading={actions.check.isPending} label={t('notaryCase.save')} />}>
      <p className="m-ncase-muted">{t('notaryCase.checkManualHint')}</p>
      <SelectField label={t('notaryCase.checkStatusLabel')} options={statusOptions} value={status} onChange={(event) => setStatus(event.target.value as CheckStatus)} />
      <TextAreaField label={t('notaryCase.checkDetail')} maxLength={300} value={note} onChange={(event) => setNote(event.target.value)} />
      <SelectField label={t('notaryCase.checkEvidence')} placeholder={t('notaryCase.checkNoEvidence')} options={evidenceOptions} value={evidence} onChange={(event) => setEvidence(event.target.value)} />
      <ErrorAlert error={actions.check.error} />
    </Dialog>
  );
}

function ResolveDialog({ detail, requestId, onClose }: { detail: CaseDetail; requestId: string; onClose: () => void }) {
  const { t } = useTranslation();
  const actions = useNotaryCaseAction(detail.id);
  const [resolution, setResolution] = useState('');
  const submit = () => actions.resolveChange.mutate({ requestId, resolution: resolution.trim() || undefined }, { onSuccess: onClose });
  return (
    <Dialog open title={t('notaryCase.acceptance.resolveTitle')} onClose={onClose} footer={<DialogFooter onClose={onClose} onSubmit={submit} loading={actions.resolveChange.isPending} label={t('notaryCase.acceptance.resolve')} />}>
      <TextAreaField label={t('notaryCase.acceptance.resolution')} hint={t('notaryCase.acceptance.resolutionHint')} maxLength={500} value={resolution} onChange={(event) => setResolution(event.target.value)} />
      <ErrorAlert error={actions.resolveChange.error} />
    </Dialog>
  );
}

/** Enlace nuevo de invitación (el anterior deja de servir), con el correo o el teléfono corregidos si hace falta. */
function ResendInviteDialog({ detail, party, onClose }: { detail: CaseDetail; party: CaseParty; onClose: () => void }) {
  const { t } = useTranslation();
  const actions = useNotaryCaseAction(detail.id);
  const invite = (detail.invites ?? []).find((item) => item.party === party);
  const [email, setEmail] = useState(invite?.email ?? '');
  const [link, setLink] = useState<InviteLink | null>(null);
  const validEmail = /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim());
  const submit = () => actions.resendInvite.mutate({ party, email: email.trim() }, { onSuccess: setLink });
  return (
    <Dialog
      open
      title={t('notaryCase.external.resendTitle', { party: t('notaryCase.partyOf.' + party) })}
      onClose={onClose}
      footer={
        link ? (
          <Button onClick={onClose}>{t('notaryCase.external.close')}</Button>
        ) : (
          <DialogFooter onClose={onClose} onSubmit={submit} loading={actions.resendInvite.isPending} disabled={!validEmail} label={t('notaryCase.external.resendSubmit')} />
        )
      }
    >
      {link ? (
        <>
          <Alert tone="warning" title={t('notaryCase.external.created.once')} />
          <InviteLinks links={[link]} />
        </>
      ) : (
        <>
          <p>{t('notaryCase.external.resendBody', { count: invite?.sendsLeft ?? 0 })}</p>
          <TextField
            label={t('notaryCase.external.email')}
            type="email"
            required
            maxLength={254}
            value={email}
            error={email.trim() !== '' && !validEmail ? t('notaryCase.external.errors.email') : undefined}
            onChange={(event) => setEmail(event.target.value)}
          />
          <ErrorAlert error={actions.resendInvite.error} />
        </>
      )}
    </Dialog>
  );
}

/** El notario cancela el expediente que abrió (solo trámite externo). */
function CancelDialog({ detail, onClose }: { detail: CaseDetail; onClose: () => void }) {
  const { t } = useTranslation();
  const actions = useNotaryCaseAction(detail.id);
  const [reason, setReason] = useState('');
  const submit = () => actions.cancel.mutate(reason.trim(), { onSuccess: onClose });
  return (
    <Dialog
      open
      title={t('notaryCase.external.cancelTitle')}
      onClose={onClose}
      footer={<DialogFooter onClose={onClose} onSubmit={submit} loading={actions.cancel.isPending} disabled={!reason.trim()} label={t('notaryCase.external.cancelSubmit')} />}
    >
      <p>{t('notaryCase.external.cancelBody')}</p>
      <TextAreaField label={t('notaryCase.external.cancelReason')} required maxLength={500} value={reason} onChange={(event) => setReason(event.target.value)} />
      <ErrorAlert error={actions.cancel.error} />
    </Dialog>
  );
}

function LogDialog({ detail, onClose }: { detail: CaseDetail; onClose: () => void }) {
  const { t } = useTranslation();
  const events = useNotaryCaseEvents(detail.id);
  return (
    <Dialog open size="wide" title={t('notaryCase.events.title')} onClose={onClose}>
      <p className="m-ncase-muted">{t('notaryCase.events.immutable')}</p>
      {events.isLoading ? <Loading /> : null}
      <ErrorAlert error={events.error} />
      {events.data ? <EventList events={events.data} /> : null}
    </Dialog>
  );
}
