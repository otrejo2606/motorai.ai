import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  creditLeadActions,
  parseAmount,
  useCancelCredit,
  useDecideCreditLead,
  useFormalizeCredit,
  useReportPriorContact,
  type CreditApplication,
} from '@motoria/api';
import {
  Alert,
  Button,
  Card,
  CheckboxField,
  ErrorAlert,
  LeadSummary,
  TextAreaField,
  TextField,
  useFormat,
} from '@motoria/ui';

const EVIDENCE_URL = /^https?:\/\/\S+$/i;

/** Hoy en Costa Rica como AAAA-MM-DD, para el limite del campo de fecha. */
function todayInCostaRica(): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Costa_Rica' }).format(new Date());
}

/**
 * Solicitud calificada (add-estudio-crediticio D9 a D11): el banco la acepta o la rechaza como no calificada,
 * documenta un contacto previo y reporta si el credito se formalizo o se cancelo.
 */
export function LeadCard({ application }: { application: CreditApplication }) {
  const { t } = useTranslation();
  const format = useFormat(application.currency);
  const decide = useDecideCreditLead();
  const priorContact = useReportPriorContact();
  const formalize = useFormalizeCredit();
  const cancel = useCancelCredit();
  const [rejectNote, setRejectNote] = useState('');
  const [rejectInvalid, setRejectInvalid] = useState(false);
  const [contactNote, setContactNote] = useState('');
  const [contactUrl, setContactUrl] = useState('');
  const [contactInvalid, setContactInvalid] = useState(false);
  const [amount, setAmount] = useState(application.loanAmount ? String(application.loanAmount) : '');
  const [formalizedOn, setFormalizedOn] = useState(todayInCostaRica());
  const [insurance, setInsurance] = useState(false);
  const [formalizeInvalid, setFormalizeInvalid] = useState(false);
  const [cancelNote, setCancelNote] = useState('');

  const lead = application.lead;
  if (!lead) return null;
  const actions = creditLeadActions(application);
  const busy = decide.isPending || priorContact.isPending || formalize.isPending || cancel.isPending;
  const saved = decide.isSuccess || priorContact.isSuccess || formalize.isSuccess || cancel.isSuccess;

  const reject = () => {
    if (rejectNote.trim() === '') {
      setRejectInvalid(true);
      return;
    }
    setRejectInvalid(false);
    decide.mutate({ id: application.id, body: { decision: 'REJECTED', note: rejectNote.trim() } });
  };
  const reportContact = () => {
    const ok = contactNote.trim() !== '' && EVIDENCE_URL.test(contactUrl.trim());
    setContactInvalid(!ok);
    if (ok) priorContact.mutate({ id: application.id, body: { note: contactNote.trim(), evidenceUrl: contactUrl.trim() } });
  };
  const reportFormalized = () => {
    const disbursed = parseAmount(amount);
    const ok = disbursed !== null && disbursed > 0 && formalizedOn !== '';
    setFormalizeInvalid(!ok);
    if (ok && disbursed !== null) {
      formalize.mutate({
        id: application.id,
        body: { disbursedAmount: disbursed, formalizedOn, includesInsurance: insurance },
      });
    }
  };

  return (
    <Card title={t('credit.lead.title')}>
      <LeadSummary lead={lead} />
      {lead.attributionUntil ? (
        <p className="m-text-muted">{t('credit.lead.window', { date: format.date(lead.attributionUntil) })}</p>
      ) : null}
      {lead.leadDecidedAt && (lead.leadStatus === 'ACCEPTED' || lead.leadStatus === 'REJECTED') ? (
        <p>
          {t('credit.lead.decidedOn', {
            status: t('credit.lead.status.' + lead.leadStatus),
            date: format.date(lead.leadDecidedAt),
          })}
        </p>
      ) : null}
      {lead.leadNote ? <p className="m-pre">{lead.leadNote}</p> : null}
      {lead.priorContactAt ? (
        <p>
          {t('credit.lead.priorContactRecorded', { date: format.date(lead.priorContactAt) })}{' '}
          {lead.priorContactEvidence ? (
            <a href={lead.priorContactEvidence} target="_blank" rel="noopener noreferrer">
              {t('credit.lead.evidenceLink')}
            </a>
          ) : null}
        </p>
      ) : null}
      {application.formalizedOn ? (
        <p>
          {t('credit.lead.formalized', {
            date: format.date(application.formalizedOn),
            amount: format.price(application.disbursedAmount, application.currency),
          })}{' '}
          {application.includesInsurance ? t('credit.lead.insuranceIncluded') : null}
        </p>
      ) : null}
      {application.cancelledAt ? (
        <p>{t('credit.lead.cancelled', { date: format.date(application.cancelledAt) })}</p>
      ) : null}
      {saved ? <Alert tone="success" title={t('credit.lead.saved')} /> : null}

      {actions.accept || actions.reject ? (
        <div className="m-form">
          <p>{t('credit.lead.intro')}</p>
          <TextAreaField
            label={t('credit.lead.rejectNote')}
            hint={t('credit.lead.rejectNoteHint')}
            maxLength={1000}
            rows={2}
            error={rejectInvalid ? t('credit.lead.rejectNoteRequired') : undefined}
            value={rejectNote}
            onChange={(event) => setRejectNote(event.target.value)}
          />
          <ErrorAlert error={decide.error} />
          <div className="m-actions">
            <Button
              loading={decide.isPending && decide.variables?.body.decision === 'ACCEPTED'}
              disabled={busy}
              onClick={() => decide.mutate({ id: application.id, body: { decision: 'ACCEPTED' } })}
            >
              {t('credit.lead.accept')}
            </Button>
            <Button
              variant="danger"
              loading={decide.isPending && decide.variables?.body.decision === 'REJECTED'}
              disabled={busy}
              onClick={reject}
            >
              {t('credit.lead.reject')}
            </Button>
          </div>
        </div>
      ) : null}

      {actions.priorContact && lead.priorContactDeadline ? (
        <div className="m-form">
          <h3>{t('credit.lead.priorContactTitle')}</h3>
          <p>{t('credit.lead.priorContactIntro', { date: format.dateTime(lead.priorContactDeadline) })}</p>
          <div className="m-form-grid">
            <TextField
              label={t('credit.lead.priorContactNote')}
              maxLength={500}
              value={contactNote}
              onChange={(event) => setContactNote(event.target.value)}
            />
            <TextField
              label={t('credit.lead.priorContactEvidence')}
              hint={t('credit.lead.priorContactEvidenceHint')}
              type="url"
              inputMode="url"
              maxLength={500}
              value={contactUrl}
              onChange={(event) => setContactUrl(event.target.value)}
            />
          </div>
          {contactInvalid ? <Alert tone="warning">{t('credit.lead.priorContactInvalid')}</Alert> : null}
          <ErrorAlert error={priorContact.error} />
          <div className="m-actions">
            <Button variant="secondary" loading={priorContact.isPending} disabled={busy} onClick={reportContact}>
              {t('credit.lead.priorContactSave')}
            </Button>
          </div>
        </div>
      ) : null}

      {actions.formalize || actions.cancel ? (
        <div className="m-form">
          <h3>{t('credit.lead.closingTitle')}</h3>
          <p>{t('credit.lead.closingIntro')}</p>
          <div className="m-form-grid">
            <TextField
              label={t('credit.lead.disbursedAmount', { currency: application.currency })}
              inputMode="decimal"
              autoComplete="off"
              value={amount}
              onChange={(event) => setAmount(event.target.value)}
            />
            <TextField
              label={t('credit.lead.formalizedOn')}
              type="date"
              max={todayInCostaRica()}
              value={formalizedOn}
              onChange={(event) => setFormalizedOn(event.target.value)}
            />
          </div>
          <CheckboxField
            label={t('credit.lead.includesInsurance')}
            checked={insurance}
            onChange={(event) => setInsurance(event.target.checked)}
          />
          {formalizeInvalid ? <Alert tone="warning">{t('credit.lead.formalizeInvalid')}</Alert> : null}
          <ErrorAlert error={formalize.error ?? cancel.error} />
          <div className="m-actions">
            <Button loading={formalize.isPending} disabled={busy} onClick={reportFormalized}>
              {t('credit.lead.formalize')}
            </Button>
          </div>
          <TextField
            label={t('credit.lead.cancelNote')}
            maxLength={500}
            value={cancelNote}
            onChange={(event) => setCancelNote(event.target.value)}
          />
          <div className="m-actions">
            <Button
              variant="secondary"
              loading={cancel.isPending}
              disabled={busy}
              onClick={() => cancel.mutate({ id: application.id, note: cancelNote.trim() || undefined })}
            >
              {t('credit.lead.cancel')}
            </Button>
          </div>
        </div>
      ) : null}
    </Card>
  );
}
