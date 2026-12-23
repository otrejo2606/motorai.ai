import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  shortHash,
  useBackofficeNotaryCase,
  useBackofficeNotaryCaseAction,
  useBackofficeNotaryCaseEvents,
  useDeedTemplates,
  useSaveDeedTemplate,
  type CaseDetail,
  type DeedTemplate,
} from '@motoria/api';
import { Alert, Badge, Button, CheckboxField, ErrorAlert, Loading, PageTitle, TextAreaField, TextField, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import './notaryCases.css';

/**
 * Expedientes notariales en el backoffice (add-modulo-notarios): detalle con la bitacora inalterable, parametros del
 * arancel de referencia y plantillas globales de escritura. La reasignacion de notario sigue en «Traspasos».
 */
export function NotaryCaseDetailPage() {
  const { transferId = '' } = useParams();
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const detail = useBackofficeNotaryCase(transferId);
  const events = useBackofficeNotaryCaseEvents(transferId);
  if (detail.isLoading) return <Loading />;
  if (!detail.data) return <ErrorAlert error={detail.error} />;
  const item = detail.data;
  const money = (value: number | null) => (value == null ? '—' : format.price(value, 'CRC'));
  return (
    <>
      <p>
        <Link to="/transfers">{t('notaryCase.bo.back')}</Link>
      </p>
      <PageTitle>{t('notaryCase.caseTitle', { number: item.caseNumber ?? '', vehicle: item.title ?? '' })}</PageTitle>
      <p>
        <Badge tone="info">{t('transfers.status.' + item.status)}</Badge> {t('notaryCase.stage.' + item.stage)}
      </p>
      {item.origin === 'EXTERNAL' ? (
        <Alert tone="warning" title={t('notaryCase.origin.EXTERNAL')}>
          <p>{t('notaryCase.external.boNotice')}</p>
        </Alert>
      ) : null}
      <div className="m-bo-ncase-grid">
        <section className="m-card">
          <h2>{t('notaryCase.partiesTitle')}</h2>
          <dl className="m-bo-dl">
            {[item.seller, item.buyer].map((party) => (
              <div key={party.role}>
                <dt>{t('notaryCase.party.' + party.role)}</dt>
                <dd>
                  {party.fullName ?? '—'} · {party.idNumber ?? ''} ·{' '}
                  {party.identityVerified ? t('notaryCase.identityVerified') : t('notaryCase.identityPending')}
                  {party.linked === false ? ' · ' + t('notaryCase.external.notLinked') : ''}
                </dd>
              </div>
            ))}
            <dt>{t('notaryCase.bo.notary')}</dt>
            <dd>{item.notary?.fullName ?? t('transfers.notaryPending')}</dd>
            {(item.invites ?? []).map((invite) => (
              <div key={'invite-' + invite.party}>
                <dt>{t('notaryCase.external.inviteOf', { party: t('notaryCase.partyOf.' + invite.party) })}</dt>
                <dd>
                  {t('notaryCase.external.inviteState.' + invite.state)}
                  {invite.email ? ' · ' + invite.email : ''}
                </dd>
              </div>
            ))}
          </dl>
          <h3>{t('notaryCase.bo.checks')}</h3>
          <ul>
            {item.checks.map((check) => (
              <li key={check.kind}>
                {t('notaryCase.check.' + check.kind)}: {t('notaryCase.checkStatus.' + check.status)}
                {check.detail ? ' — ' + check.detail : ''}
              </li>
            ))}
          </ul>
          <h3>{t('notaryCase.documents.title')}</h3>
          <ul>
            {item.documents.map((document) => (
              <li key={document.id}>
                {t('notaryCase.documentType.' + document.type)}: {t('notaryCase.documents.review.' + document.reviewStatus)} ·{' '}
                {format.dateTime(document.uploadedAt)}
              </li>
            ))}
          </ul>
        </section>
        <section className="m-card">
          <h2>{t('notaryCase.acceptance.title')}</h2>
          <p>
            {item.acceptance.version ? t('notaryCase.bo.version', { version: item.acceptance.version, hash: shortHash(item.acceptance.pdfSha256) }) : '—'}
          </p>
          <ul>
            {item.acceptance.parties.map((party) => (
              <li key={party.party}>
                {t('notaryCase.party.' + party.party)}: {t('notaryCase.acceptance.state.' + party.state)}
                {party.at ? ' · ' + format.dateTime(party.at) : ''}
                {party.maskedDestination ? ' · ' + party.maskedDestination : ''}
              </li>
            ))}
          </ul>
          <h2>{t('notaryCase.fees.title')}</h2>
          <dl className="m-bo-dl">
            <dt>{t('notaryCase.fees.notary')}</dt>
            <dd>{money(item.fees.notaryFees)}</dd>
            <dt>{t('notaryCase.fees.total')}</dt>
            <dd>{money(item.fees.total)}</dd>
            <dt>{t('notaryCase.fees.paid')}</dt>
            <dd>{item.fees.paidAt ? format.dateTime(item.fees.paidAt) + ' · ' + (item.fees.paidVia ?? '') : '—'}</dd>
            <dt>{t('notaryCase.fees.dialogLabel.invoice')}</dt>
            <dd>{item.fees.invoiceNumber ?? '—'}</dd>
          </dl>
          {item.fees.feeOverrideReason ? <p>{t('notaryCase.fees.adjusted', { reason: item.fees.feeOverrideReason })}</p> : null}
          {item.fees.shares.length ? (
            <ul>
              {item.fees.shares.map((share, index) => (
                <li key={(share.feeChargeId ?? share.party) + index}>
                  {t('notaryCase.party.' + share.party)}: {money(share.amount)} · {t('notaryCase.bo.shareStatus.' + share.status, { defaultValue: share.status })}
                  {share.retainedAmount != null ? ' · ' + t('notaryCase.bo.held.retained', { amount: money(share.retainedAmount) }) : ''}
                </li>
              ))}
            </ul>
          ) : null}
          <FeeReviewBox item={item} />
          <HeldFeesBox item={item} money={money} />
          <h2>{t('notaryCase.signing.title')}</h2>
          <p>
            {item.signing.deedNumber
              ? t('notaryCase.signing.signed', { number: item.signing.deedNumber, ref: item.signing.protocolRef ?? '', date: format.date(item.signing.signedOn) })
              : item.signing.scheduledAt
                ? t('notaryCase.signing.appointment', { at: format.dateTime(item.signing.scheduledAt), place: item.signing.place ?? '' })
                : t('notaryCase.signing.notScheduled')}
          </p>
          <p>{registryText(item, t, format.date)}</p>
        </section>
      </div>
      <section className="m-card">
        <h2>{t('notaryCase.events.title')}</h2>
        <p className="m-field__hint">{t('notaryCase.events.immutable')}</p>
        {events.isLoading ? <Loading /> : null}
        <ErrorAlert error={events.error} />
        <table className="m-table">
          <thead>
            <tr>
              <th scope="col">{t('notaryCase.bo.when')}</th>
              <th scope="col">{t('notaryCase.bo.who')}</th>
              <th scope="col">{t('notaryCase.bo.what')}</th>
            </tr>
          </thead>
          <tbody>
            {(events.data ?? []).map((event, index) => (
              <tr key={index}>
                <td>{format.dateTime(event.occurredAt)}</td>
                <td>{t('notaryCase.role.' + event.actorRole, { defaultValue: event.actorRole })}</td>
                <td>
                  {t('notaryCase.action.' + event.action, { defaultValue: event.action })}
                  {event.detail ? ' — ' + event.detail : ''}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </section>
    </>
  );
}

/** Honorarios ajustados fuera del rango del arancel: Motoria los aprueba o los rechaza (vuelven al arancel). */
function FeeReviewBox({ item }: { item: CaseDetail }) {
  const { t } = useTranslation();
  const actions = useBackofficeNotaryCaseAction(item.id);
  const [reason, setReason] = useState('');
  if (item.terms.feeReviewStatus === 'APPROVED') return <p>{t('notaryCase.bo.feeReview.approved')}</p>;
  if (item.terms.feeReviewStatus !== 'PENDING') return null;
  const canReview = item.actions.includes('REVIEW_FEES');
  return (
    <div className="m-form">
      <h3>{t('notaryCase.bo.feeReview.title')}</h3>
      <Alert tone="warning">{t('notaryCase.bo.feeReview.pending')}</Alert>
      {canReview ? (
        <>
          <TextAreaField
            label={t('notaryCase.bo.feeReview.reason')}
            hint={t('notaryCase.bo.feeReview.reasonHint')}
            maxLength={500}
            value={reason}
            onChange={(event) => setReason(event.target.value)}
          />
          <ErrorAlert error={actions.reviewFees.error} />
          <div className="m-actions">
            <Button
              variant="secondary"
              loading={actions.reviewFees.isPending}
              disabled={!reason.trim()}
              onClick={() => actions.reviewFees.mutate({ approve: false, reason: reason.trim() }, { onSuccess: () => setReason('') })}
            >
              {t('notaryCase.bo.feeReview.reject')}
            </Button>
            <Button
              loading={actions.reviewFees.isPending}
              onClick={() => actions.reviewFees.mutate({ approve: true, reason: reason.trim() }, { onSuccess: () => setReason('') })}
            >
              {t('notaryCase.bo.feeReview.approve')}
            </Button>
          </div>
        </>
      ) : null}
    </div>
  );
}

/** Honorarios retenidos de un expediente cancelado después del borrador: a la notaría o de vuelta a la parte. */
function HeldFeesBox({ item, money }: { item: CaseDetail; money: (value: number | null) => string }) {
  const { t } = useTranslation();
  const actions = useBackofficeNotaryCaseAction(item.id);
  const [reason, setReason] = useState('');
  const held = item.fees.shares.filter((share) => share.status === 'HELD' && share.feeChargeId);
  if (held.length === 0) return null;
  const canDecide = item.actions.includes('DECIDE_HELD_FEES');
  return (
    <div className="m-form">
      <h3>{t('notaryCase.bo.held.title')}</h3>
      <p>{t('notaryCase.bo.held.intro')}</p>
      {canDecide ? (
        <TextAreaField label={t('notaryCase.bo.held.reason')} required maxLength={500} value={reason} onChange={(event) => setReason(event.target.value)} />
      ) : null}
      <ErrorAlert error={actions.decideHeldFees.error} />
      {held.map((share) => (
        <div key={share.feeChargeId} className="m-actions">
          <span>{t('notaryCase.bo.held.share', { party: t('notaryCase.party.' + share.party), amount: money(share.retainedAmount) })}</span>
          {canDecide ? (
            <>
              <Button
                variant="secondary"
                loading={actions.decideHeldFees.isPending}
                disabled={!reason.trim()}
                onClick={() =>
                  actions.decideHeldFees.mutate(
                    { feeChargeId: share.feeChargeId as string, toNotary: false, reason: reason.trim() },
                    { onSuccess: () => setReason('') },
                  )
                }
              >
                {t('notaryCase.bo.held.refund')}
              </Button>
              <Button
                loading={actions.decideHeldFees.isPending}
                disabled={!reason.trim()}
                onClick={() =>
                  actions.decideHeldFees.mutate(
                    { feeChargeId: share.feeChargeId as string, toNotary: true, reason: reason.trim() },
                    { onSuccess: () => setReason('') },
                  )
                }
              >
                {t('notaryCase.bo.held.toNotary')}
              </Button>
            </>
          ) : null}
        </div>
      ))}
    </div>
  );
}

function registryText(item: CaseDetail, t: (key: string, options?: Record<string, unknown>) => string, date: (value: string | null) => string) {
  const registry = item.registry;
  if (registry.registeredOn) return t('notaryCase.registry.registered', { date: date(registry.registeredOn), number: registry.presentationNumber ?? '' });
  if (registry.defects) return t('notaryCase.registry.defective', { defects: registry.defects });
  if (registry.presentationNumber) return t('notaryCase.registry.presented', { number: registry.presentationNumber, date: date(registry.presentedOn) });
  return t('notaryCase.registry.hint');
}

export function NotarySettingsPage() {
  const { t } = useTranslation();
  return (
    <>
      <PageTitle>{t('notaryCase.bo.title')}</PageTitle>
      <p>{t('notaryCase.bo.intro')}</p>
      <Alert tone="info">
        {t('notaryCase.bo.feesHelp')} <Link to="/financing/banks">{t('notaryCase.bo.tariffLink')}</Link>
      </Alert>
      <GlobalTemplates />
    </>
  );
}

function GlobalTemplates() {
  const { t } = useTranslation();
  const templates = useDeedTemplates('backoffice');
  const [editing, setEditing] = useState<DeedTemplate | 'new' | null>(null);
  return (
    <section className="m-card">
      <Alert tone="warning">{t('notaryCase.templates.validation')}</Alert>
      {templates.isLoading ? <Loading /> : null}
      <ErrorAlert error={templates.error} />
      <ul>
        {(templates.data ?? []).map((template) => (
          <li key={template.id}>
            <Button variant="link" onClick={() => setEditing(template)}>
              {template.name}
            </Button>{' '}
            · {t('notaryCase.templates.revision', { revision: template.revision, date: template.updatedAt.slice(0, 10) })}
            {!template.active ? ' · ' + t('notaryCase.templates.inactive') : ''}
          </li>
        ))}
      </ul>
      <Button variant="secondary" onClick={() => setEditing('new')}>
        {t('notaryCase.templates.new')}
      </Button>
      {editing ? <GlobalTemplateForm key={editing === 'new' ? 'new' : editing.id} template={editing === 'new' ? null : editing} onDone={() => setEditing(null)} /> : null}
    </section>
  );
}

function GlobalTemplateForm({ template, onDone }: { template: DeedTemplate | null; onDone: () => void }) {
  const { t } = useTranslation();
  const save = useSaveDeedTemplate('backoffice');
  const [name, setName] = useState(template?.name ?? '');
  const [description, setDescription] = useState(template?.description ?? '');
  const [body, setBody] = useState(template?.body ?? '');
  const [active, setActive] = useState(template?.active ?? true);
  return (
    <div className="m-form">
      <TextField label={t('notaryCase.templates.name')} required maxLength={120} value={name} onChange={(event) => setName(event.target.value)} />
      <TextField label={t('notaryCase.templates.description')} maxLength={500} value={description} onChange={(event) => setDescription(event.target.value)} />
      <TextAreaField
        label={t('notaryCase.templates.body')}
        hint={t('notaryCase.draft.bodyHint', { example: '{{vendedor.nombre}}' })}
        rows={18}
        value={body}
        onChange={(event) => setBody(event.target.value)}
      />
      <CheckboxField label={t('notaryCase.templates.active')} checked={active} onChange={(event) => setActive(event.target.checked)} />
      <ErrorAlert error={save.error} />
      <div className="m-actions">
        <Button variant="secondary" onClick={onDone}>
          {t('notaryCase.cancel')}
        </Button>
        <Button
          loading={save.isPending}
          disabled={!name.trim() || !body.trim()}
          onClick={() => save.mutate({ id: template?.id, body: { name: name.trim(), description: description.trim() || undefined, body, active } }, { onSuccess: onDone })}
        >
          {t('notaryCase.save')}
        </Button>
      </div>
    </div>
  );
}
