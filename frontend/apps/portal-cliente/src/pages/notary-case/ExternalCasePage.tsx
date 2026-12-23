import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  EXTERNAL_ID_TYPES,
  TRANSFER_COST_PAYERS,
  useCatalogMakes,
  useCatalogModels,
  useOpenExternalCase,
  type ExternalCaseCreated,
  type ExternalIdType,
  type InviteLink,
  type TransferCostPayer,
} from '@motoria/api';
import { Alert, Button, CheckboxField, ComboboxField, ErrorAlert, SelectField, TextField, useEnumOptions, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { NotaryShell } from './NotaryShell';
import {
  OTHER,
  emptyExternalCase,
  externalCaseRequest,
  validateExternalCase,
  whatsAppShareUrl,
  type ExternalCaseDraft,
  type ExternalCaseField,
  type ExternalPartyDraft,
  type ExternalPartyField,
} from './externalCaseLogic';

/**
 * «Nuevo trámite externo» (add-tramite-notarial-externo): el notario abre un expediente para un vehículo que no se
 * vendió en Motoria. Declara el vehículo, el precio y las dos partes; cada parte recibe una invitación para entrar con
 * su cuenta de Motoria. Motoria no verificó nada de ese vehículo y la pantalla lo dice.
 */
export function ExternalCasePage() {
  const { t } = useTranslation();
  const [draft, setDraft] = useState<ExternalCaseDraft>(emptyExternalCase);
  const [submitted, setSubmitted] = useState(false);
  const open = useOpenExternalCase();
  const makes = useCatalogMakes();
  const makeCode = draft.make !== '' && draft.make !== OTHER ? draft.make : undefined;
  const models = useCatalogModels(makeCode);
  const maxYear = new Date().getFullYear() + 1;
  const errors = validateExternalCase(draft, maxYear);
  const fieldError = (field: ExternalCaseField) =>
    submitted && errors.includes(field) ? t('notaryCase.external.errors.' + field.replace(/^(seller|buyer)\./, ''), { max: maxYear }) : undefined;
  const change = (patch: Partial<ExternalCaseDraft>) => setDraft((current) => ({ ...current, ...patch }));
  const other = { value: OTHER, label: t('notaryCase.external.notInList') };
  const makeOptions = [...(makes.data ?? []).map((make) => ({ value: make.code, label: make.name })), other];
  const modelOptions =
    draft.make === OTHER ? [other] : [...(models.data ?? []).map((model) => ({ value: model.code, label: model.name })), other];
  const payerOptions = useEnumOptions(TRANSFER_COST_PAYERS, 'transfers.payer');
  const currencyOptions = [
    { value: 'CRC', label: t('notaryCase.external.currency.CRC') },
    { value: 'USD', label: t('notaryCase.external.currency.USD') },
  ];

  if (open.data) {
    return (
      <NotaryShell>
        <CreatedPanel created={open.data} />
      </NotaryShell>
    );
  }

  const submit = () => {
    setSubmitted(true);
    if (errors.length > 0) return;
    const makeName = makes.data?.find((make) => make.code === draft.make)?.name ?? '';
    const modelName = models.data?.find((model) => model.code === draft.model)?.name ?? '';
    open.mutate(externalCaseRequest(draft, makeName, modelName));
  };

  return (
    <NotaryShell>
      <header className="m-ncase-head">
        <div>
          <p className="m-ncase-head__crumb">
            <Link to="/notary/cases">{t('notaryCase.backToList')}</Link>
          </p>
          <h1 className="m-ncase-head__title">{t('notaryCase.external.title')}</h1>
          <p className="m-ncase-head__sub">{t('notaryCase.external.intro')}</p>
        </div>
      </header>
      <Alert tone="warning" title={t('notaryCase.external.noSealTitle')}>
        <p>{t('notaryCase.external.noSealBody')}</p>
      </Alert>
      <form
        className="m-form m-ncase-external"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          submit();
        }}
      >
        <section className="m-ncase-card" aria-labelledby="external-vehicle">
          <h2 id="external-vehicle" className="m-ncase-card__title">
            {t('notaryCase.external.vehicle')}
          </h2>
          <div className="m-ncase-external__grid">
            <TextField
              label={t('notaryCase.external.plate')}
              hint={t('notaryCase.external.plateHint')}
              autoComplete="off"
              autoCapitalize="characters"
              maxLength={20}
              required
              value={draft.plate}
              error={fieldError('plate')}
              onChange={(event) => change({ plate: event.target.value })}
            />
            <TextField
              label={t('notaryCase.external.year')}
              inputMode="numeric"
              maxLength={4}
              required
              value={draft.year}
              error={fieldError('year')}
              onChange={(event) => change({ year: event.target.value })}
            />
            <ComboboxField
              label={t('notaryCase.external.make')}
              placeholder={t('combobox.placeholder')}
              options={makeOptions}
              required
              value={draft.make}
              error={fieldError('make')}
              onChange={(event) => change({ make: event.target.value, model: '', modelText: '' })}
            />
            {draft.make === OTHER ? (
              <TextField label={t('notaryCase.external.makeText')} maxLength={80} required value={draft.makeText} onChange={(event) => change({ makeText: event.target.value })} />
            ) : null}
            <ComboboxField
              label={t('notaryCase.external.model')}
              placeholder={t('combobox.placeholder')}
              options={modelOptions}
              required
              value={draft.model}
              disabled={draft.make === ''}
              disabledHint={t('combobox.makeFirst')}
              error={fieldError('model')}
              onChange={(event) => change({ model: event.target.value })}
            />
            {draft.model === OTHER ? (
              <TextField label={t('notaryCase.external.modelText')} maxLength={80} required value={draft.modelText} onChange={(event) => change({ modelText: event.target.value })} />
            ) : null}
            <TextField
              label={t('notaryCase.external.price')}
              hint={t('notaryCase.external.priceHint')}
              inputMode="decimal"
              required
              value={draft.price}
              error={fieldError('price')}
              onChange={(event) => change({ price: event.target.value })}
            />
            <SelectField
              label={t('notaryCase.external.currencyLabel')}
              options={currencyOptions}
              value={draft.currency}
              onChange={(event) => change({ currency: event.target.value === 'USD' ? 'USD' : 'CRC' })}
            />
            <SelectField
              label={t('transfers.payerLabel')}
              options={payerOptions}
              value={draft.costPayer}
              onChange={(event) => change({ costPayer: event.target.value as TransferCostPayer })}
            />
          </div>
          <ErrorAlert error={makes.error} />
        </section>
        {(['seller', 'buyer'] as const).map((role) => (
          <PartyFields
            key={role}
            role={role}
            party={draft[role]}
            error={(field) => fieldError(`${role}.${field}`)}
            onChange={(patch) => change({ [role]: { ...draft[role], ...patch } } as Partial<ExternalCaseDraft>)}
          />
        ))}
        {submitted && errors.includes('sameParty') ? <Alert tone="error" title={t('notaryCase.external.errors.sameParty')} /> : null}
        <section className="m-ncase-card">
          <CheckboxField
            label={t('notaryCase.external.authorized')}
            checked={draft.partiesAuthorized}
            error={fieldError('partiesAuthorized')}
            onChange={(event) => change({ partiesAuthorized: event.target.checked })}
          />
          <p className="m-field__hint">{t('notaryCase.external.inviteNote')}</p>
          <p className="m-field__hint">{t('notaryCase.external.feesNote')}</p>
          {submitted && errors.length > 0 ? <Alert tone="error" title={t('notaryCase.external.errors.summary', { count: errors.length })} /> : null}
          <ErrorAlert error={open.error} />
          <div className="m-ncase-actions">
            <Button type="submit" loading={open.isPending}>
              {t('notaryCase.external.submit')}
            </Button>
            <Link to="/notary/cases" className="m-btn m-btn--secondary">
              {t('notaryCase.cancel')}
            </Link>
          </div>
        </section>
      </form>
    </NotaryShell>
  );
}

function PartyFields({
  role,
  party,
  error,
  onChange,
}: {
  role: 'seller' | 'buyer';
  party: ExternalPartyDraft;
  error: (field: ExternalPartyField) => string | undefined;
  onChange: (patch: Partial<ExternalPartyDraft>) => void;
}) {
  const { t } = useTranslation();
  const idTypeOptions = useEnumOptions(EXTERNAL_ID_TYPES, 'notaryCase.external.idType');
  const titleId = 'external-' + role;
  return (
    <section className="m-ncase-card" aria-labelledby={titleId}>
      <h2 id={titleId} className="m-ncase-card__title">
        {t('notaryCase.party.' + role.toUpperCase())}
      </h2>
      <div className="m-ncase-external__grid">
        <TextField
          label={t('notaryCase.external.fullName')}
          hint={t('notaryCase.external.fullNameHint')}
          maxLength={160}
          required
          autoComplete="off"
          value={party.fullName}
          error={error('fullName')}
          onChange={(event) => onChange({ fullName: event.target.value })}
        />
        <SelectField
          label={t('notaryCase.external.idTypeLabel')}
          options={idTypeOptions}
          value={party.idType}
          onChange={(event) => onChange({ idType: event.target.value as ExternalIdType })}
        />
        <TextField
          label={t('notaryCase.external.idNumber')}
          hint={t('notaryCase.external.idNumberHint.' + party.idType)}
          maxLength={30}
          required
          autoComplete="off"
          value={party.idNumber}
          error={error('idNumber')}
          onChange={(event) => onChange({ idNumber: event.target.value })}
        />
        <TextField
          label={t('notaryCase.external.email')}
          hint={t('notaryCase.external.emailHint')}
          type="email"
          maxLength={254}
          required
          autoComplete="off"
          value={party.email}
          error={error('email')}
          onChange={(event) => onChange({ email: event.target.value })}
        />
        <TextField
          label={t('notaryCase.external.phone')}
          hint={t('notaryCase.external.phoneHint')}
          type="tel"
          maxLength={20}
          autoComplete="off"
          value={party.phone}
          error={error('phone')}
          onChange={(event) => onChange({ phone: event.target.value })}
        />
      </div>
    </section>
  );
}

/** El expediente ya existe: los enlaces de invitación se muestran una sola vez (Motoria guarda solo su huella). */
function CreatedPanel({ created }: { created: ExternalCaseCreated }) {
  const { t } = useTranslation();
  return (
    <section className="m-ncase-card" aria-labelledby="external-created">
      <h1 id="external-created" className="m-ncase-head__title">
        {t('notaryCase.external.created.title', { number: created.caseNumber ?? '' })}
      </h1>
      <p>{t('notaryCase.external.created.body')}</p>
      <Alert tone="warning" title={t('notaryCase.external.created.once')} />
      <InviteLinks links={created.invites} />
      <div className="m-ncase-actions">
        <Link to={'/notary/cases/' + created.id} className="m-btn m-btn--primary">
          {t('notaryCase.external.created.open')}
        </Link>
      </div>
    </section>
  );
}

/** Enlaces recién creados, con copiar y compartir; se usan al abrir el expediente y al generar un enlace nuevo. */
export function InviteLinks({ links }: { links: InviteLink[] }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [copied, setCopied] = useState<string | null>(null);
  const copy = (link: InviteLink) => {
    void navigator.clipboard?.writeText(link.url).then(
      () => setCopied(link.party),
      () => setCopied(null),
    );
  };
  return (
    <ul className="m-ncase-invites">
      {links.map((link) => (
        <li key={link.party} className="m-ncase-invite">
          <strong>{t('notaryCase.party.' + link.party)}</strong>
          <span>{link.emailed ? t('notaryCase.external.created.emailed') : t('notaryCase.external.created.notEmailed')}</span>
          <TextField
            label={t('notaryCase.external.created.link', { party: t('notaryCase.partyOf.' + link.party) })}
            hint={t('notaryCase.external.created.expires', { date: format.dateTime(link.expiresAt) })}
            readOnly
            value={link.url}
            onFocus={(event) => event.target.select()}
          />
          <div className="m-ncase-actions">
            <Button type="button" variant="secondary" onClick={() => copy(link)}>
              {t('notaryCase.external.created.copy')}
            </Button>
            <a
              className="m-btn m-btn--secondary"
              href={whatsAppShareUrl(t('notaryCase.external.created.shareText'), link.url)}
              target="_blank"
              rel="noopener noreferrer"
            >
              {t('notaryCase.external.created.whatsapp')}
            </a>
          </div>
          <span role="status" aria-live="polite">
            {copied === link.party ? t('notaryCase.external.created.copied') : ''}
          </span>
        </li>
      ))}
    </ul>
  );
}
