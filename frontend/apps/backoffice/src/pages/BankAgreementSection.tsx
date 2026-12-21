import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  REMUNERATION_MODES,
  agreementProblems,
  defaultAgreementRequest,
  useAdminBankAgreement,
  useBankAgreementDefaults,
  useSaveBankAgreement,
  type Bank,
  type BankAgreement,
  type BankAgreementDefaults,
  type BankAgreementRequest,
  type RemunerationMode,
} from '@motoria/api';
import {
  AgreementSummary,
  Alert,
  Button,
  Card,
  CheckboxField,
  ErrorAlert,
  Loading,
  SelectField,
  TextAreaField,
  TextField,
  useEnumOptions,
} from '@motoria/ui';

function toRequest(agreement: BankAgreement): BankAgreementRequest {
  return {
    mode: agreement.mode,
    requestFee: agreement.requestFee,
    disbursementPct: agreement.disbursementPct,
    leasingPct: agreement.leasingPct,
    minFee: agreement.minFee,
    maxFee: agreement.maxFee,
    attributionDays: agreement.attributionDays,
    priorContactDays: agreement.priorContactDays,
    validFrom: agreement.validFrom,
    validUntil: agreement.validUntil,
    signedAt: agreement.signedAt,
    active: agreement.active,
    reference: agreement.reference,
    notes: agreement.notes,
  };
}

function numberOrNull(text: string): number | null {
  const trimmed = text.trim().replace(',', '.');
  if (trimmed === '') return null;
  const value = Number(trimmed);
  return Number.isFinite(value) ? value : Number.NaN;
}

function AgreementForm({
  bank,
  initial,
  defaults,
  onDone,
  onCancel,
}: {
  bank: Bank;
  initial: BankAgreementRequest;
  defaults: BankAgreementDefaults;
  onDone: () => void;
  onCancel: () => void;
}) {
  const { t } = useTranslation();
  const save = useSaveBankAgreement();
  const modeOptions = useEnumOptions(REMUNERATION_MODES, 'credit.settlement.mode');
  const [draft, setDraft] = useState<BankAgreementRequest>(initial);
  const [signed, setSigned] = useState(initial.signedAt !== null);
  const set = <K extends keyof BankAgreementRequest>(key: K, value: BankAgreementRequest[K]) =>
    setDraft((previous) => ({ ...previous, [key]: value }));
  const numeric = (key: 'requestFee' | 'disbursementPct' | 'leasingPct' | 'attributionDays' | 'priorContactDays') =>
    (event: { target: { value: string } }) => set(key, numberOrNull(event.target.value) ?? Number.NaN);
  const bound = (key: 'minFee' | 'maxFee') => (event: { target: { value: string } }) =>
    set(key, numberOrNull(event.target.value));

  const body: BankAgreementRequest = {
    ...draft,
    signedAt: signed ? (initial.signedAt ?? new Date().toISOString()) : null,
    reference: draft.reference?.trim() ? draft.reference.trim() : null,
    notes: draft.notes?.trim() ? draft.notes.trim() : null,
    validUntil: draft.validUntil ? draft.validUntil : null,
  };
  const problems = agreementProblems(body, defaults.requestFeeFloor);

  return (
    <form
      className="m-form"
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        if (problems.length === 0) save.mutate({ bankId: bank.id, body }, { onSuccess: onDone });
      }}
    >
      <SelectField
        label={t('credit.agreement.mode')}
        hint={t('credit.agreement.modeHint')}
        options={modeOptions}
        required
        value={draft.mode}
        onChange={(event) => set('mode', event.target.value as RemunerationMode)}
      />
      <div className="m-form-grid">
        {draft.mode === 'PER_REQUEST' ? (
          <TextField
            label={t('credit.agreement.requestFee')}
            hint={t('credit.agreement.requestFeeHint', {
              opening: defaults.requestFeeOpening,
              target: defaults.requestFeeTarget,
              floor: defaults.requestFeeFloor,
            })}
            inputMode="decimal"
            value={Number.isNaN(draft.requestFee) ? '' : String(draft.requestFee)}
            onChange={numeric('requestFee')}
          />
        ) : (
          <>
            <TextField
              label={t('credit.agreement.disbursementPct')}
              inputMode="decimal"
              value={Number.isNaN(draft.disbursementPct) ? '' : String(draft.disbursementPct)}
              onChange={numeric('disbursementPct')}
            />
            <TextField
              label={t('credit.agreement.leasingPct')}
              hint={t('credit.agreement.leasingPctHint')}
              inputMode="decimal"
              value={Number.isNaN(draft.leasingPct) ? '' : String(draft.leasingPct)}
              onChange={numeric('leasingPct')}
            />
            <TextField
              label={t('credit.agreement.minFee')}
              inputMode="decimal"
              value={draft.minFee === null || Number.isNaN(draft.minFee) ? '' : String(draft.minFee)}
              onChange={bound('minFee')}
            />
            <TextField
              label={t('credit.agreement.maxFee')}
              inputMode="decimal"
              value={draft.maxFee === null || Number.isNaN(draft.maxFee) ? '' : String(draft.maxFee)}
              onChange={bound('maxFee')}
            />
          </>
        )}
        <TextField
          label={t('credit.agreement.attributionDays')}
          inputMode="numeric"
          value={Number.isNaN(draft.attributionDays) ? '' : String(draft.attributionDays)}
          onChange={numeric('attributionDays')}
        />
        <TextField
          label={t('credit.agreement.priorContactDays')}
          inputMode="numeric"
          value={Number.isNaN(draft.priorContactDays) ? '' : String(draft.priorContactDays)}
          onChange={numeric('priorContactDays')}
        />
        <TextField
          label={t('credit.agreement.validFrom')}
          type="date"
          required
          value={draft.validFrom}
          onChange={(event) => set('validFrom', event.target.value)}
        />
        <TextField
          label={t('credit.agreement.validUntil')}
          type="date"
          value={draft.validUntil ?? ''}
          onChange={(event) => set('validUntil', event.target.value || null)}
        />
        <TextField
          label={t('credit.agreement.reference')}
          maxLength={120}
          value={draft.reference ?? ''}
          onChange={(event) => set('reference', event.target.value)}
        />
      </div>
      <TextAreaField
        label={t('credit.agreement.notes')}
        maxLength={1000}
        rows={2}
        value={draft.notes ?? ''}
        onChange={(event) => set('notes', event.target.value)}
      />
      <CheckboxField label={t('credit.agreement.signed')} checked={signed} onChange={(event) => setSigned(event.target.checked)} />
      <CheckboxField
        label={t('credit.agreement.active')}
        checked={draft.active}
        onChange={(event) => set('active', event.target.checked)}
      />
      {problems.length > 0 ? (
        <Alert tone="warning">
          <ul>
            {problems.map((problem) => (
              <li key={problem}>{t('credit.agreement.problems.' + problem, { floor: defaults.requestFeeFloor })}</li>
            ))}
          </ul>
        </Alert>
      ) : null}
      <ErrorAlert error={save.error} />
      <div className="m-actions">
        <Button type="submit" loading={save.isPending} disabled={problems.length > 0}>
          {t('credit.agreement.save')}
        </Button>
        <Button variant="secondary" onClick={onCancel}>
          {t('common.cancel')}
        </Button>
      </div>
    </form>
  );
}

/** Convenio de remuneracion del banco (add-estudio-crediticio D12): una sola modalidad activa. */
export function BankAgreementSection({ bank, canEdit }: { bank: Bank; canEdit: boolean }) {
  const { t } = useTranslation();
  const agreement = useAdminBankAgreement(bank.id);
  const defaults = useBankAgreementDefaults();
  const [editing, setEditing] = useState(false);
  const [saved, setSaved] = useState(false);

  return (
    <section>
      <h3>{t('credit.agreement.title')}</h3>
      {agreement.isLoading || defaults.isLoading ? <Loading /> : null}
      <ErrorAlert error={agreement.error ?? defaults.error} />
      {saved && !editing ? <Alert tone="success" title={t('credit.agreement.saved')} /> : null}
      {!editing && agreement.data ? <AgreementSummary agreement={agreement.data} /> : null}
      {!editing && agreement.data === null ? <p className="m-empty">{t('credit.agreement.none')}</p> : null}
      {editing && defaults.data && agreement.data !== undefined ? (
        <Card title={t('credit.agreement.edit')}>
          <AgreementForm
            bank={bank}
            defaults={defaults.data}
            initial={agreement.data ? toRequest(agreement.data) : defaultAgreementRequest(defaults.data)}
            onDone={() => {
              setEditing(false);
              setSaved(true);
            }}
            onCancel={() => setEditing(false)}
          />
        </Card>
      ) : null}
      {canEdit && !editing && defaults.data && agreement.data !== undefined ? (
        <div className="m-actions">
          <Button
            variant="secondary"
            onClick={() => {
              setSaved(false);
              setEditing(true);
            }}
          >
            {t('credit.agreement.edit')}
          </Button>
        </div>
      ) : null}
    </section>
  );
}
