import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  INSURANCE_COVERAGES,
  insuranceQuoteTone,
  useBackofficeInsuranceQuote,
  useFailInsuranceQuote,
  useLoadInsuranceQuoteOptions,
  type BackofficeInsuranceQuote,
  type InsuranceCoverage,
  type InsuranceQuoteOptionInput,
} from '@motoria/api';
import {
  Badge,
  Button,
  Card,
  CheckboxField,
  ErrorAlert,
  Loading,
  PageTitle,
  SelectField,
  TextAreaField,
  TextField,
  useFormat,
} from '@motoria/ui';
import { optionalNumber, optionalText } from './shared';
import './coverage.css';

const CURRENCIES = [
  { value: 'CRC', label: 'CRC' },
  { value: 'USD', label: 'USD' },
];

interface OptionDraft {
  insurer: string;
  product: string;
  annualPremium: string;
  monthlyPremium: string;
  currency: 'CRC' | 'USD';
  coverages: InsuranceCoverage[];
  deductible: string;
  conditions: string;
  validUntil: string;
}

function emptyOption(currency: 'CRC' | 'USD', coverages: InsuranceCoverage[]): OptionDraft {
  return { insurer: '', product: '', annualPremium: '', monthlyPremium: '', currency, coverages, deductible: '', conditions: '', validUntil: '' };
}

/** Convierte el borrador en el cuerpo del backend; null si falta un dato obligatorio. */
export function optionInput(draft: OptionDraft): InsuranceQuoteOptionInput | null {
  const annual = optionalNumber(draft.annualPremium);
  const monthly = optionalNumber(draft.monthlyPremium);
  if (!draft.insurer.trim() || !annual || annual <= 0 || !monthly || monthly <= 0 || !draft.deductible.trim()) return null;
  if (!/^\d{4}-\d{2}-\d{2}$/.test(draft.validUntil) || draft.coverages.length === 0) return null;
  return {
    insurer: draft.insurer.trim(),
    product: optionalText(draft.product),
    annualPremium: annual,
    monthlyPremium: monthly,
    currency: draft.currency,
    coverages: draft.coverages,
    deductible: draft.deductible.trim(),
    conditions: optionalText(draft.conditions),
    validUntil: draft.validUntil,
  };
}

/** Detalle de una cotización: datos (identificación enmascarada), opciones, carga manual y bitácora. */
export function InsuranceQuoteDetailPage() {
  const { id } = useParams();
  const { t } = useTranslation();
  const detail = useBackofficeInsuranceQuote(id);
  const format = useFormat('CRC');
  if (detail.isLoading) return <Loading />;
  if (!detail.data) return <ErrorAlert error={detail.error} />;
  const data = detail.data;
  const quote = data.quote;
  return (
    <>
      <p>
        <Link to="/coverage/quotes">{t('coverage.quoteBo.title')}</Link>
      </p>
      <PageTitle subtitle={t('coverage.quoteBo.adapter', { adapter: data.adapter })}>{quote.code}</PageTitle>
      <Summary data={data} />
      <Options data={data} />
      {quote.status === 'QUOTING' ? <LoadOptions data={data} /> : null}
      {quote.status === 'QUOTING' ? <FailQuote id={quote.id} /> : null}
      <Card title={t('coverage.quoteBo.timeline')}>
        <ol className="m-coverage-timeline">
          {data.timeline.map((entry, index) => (
            <li key={index}>
              {format.dateTime(entry.at)} · {entry.kind}
              {entry.toStatus ? ' → ' + entry.toStatus : ''}
              {entry.recipient ? ' · ' + entry.recipient : ''}
              {entry.note ? ' · ' + entry.note : ''}
            </li>
          ))}
        </ol>
      </Card>
    </>
  );
}

function Summary({ data }: { data: BackofficeInsuranceQuote }) {
  const { t } = useTranslation();
  const quote = data.quote;
  const format = useFormat(quote.vehicle.currency ?? 'CRC');
  return (
    <Card>
      <p>
        <Badge tone={insuranceQuoteTone(quote.status)}>{t('coverage.quoteStatus.' + quote.status)}</Badge>{' '}
        {quote.origin ? t('coverage.origin.' + quote.origin) : ''}
      </p>
      <dl className="m-coverage-who">
        <dt>{t('coverage.quoteBo.vehicle')}</dt>
        <dd>
          {[quote.vehicle.plate, quote.vehicle.brand, quote.vehicle.model, quote.vehicle.year].filter(Boolean).join(' · ')}
          {quote.vehicle.type ? ' · ' + t('coverage.insuredVehicleType.' + quote.vehicle.type) : ''}
          {quote.vehicle.use ? ' · ' + t('coverage.vehicleUse.' + quote.vehicle.use) : ''} ·{' '}
          {format.price(quote.vehicle.insuredValue, quote.vehicle.currency)}
        </dd>
        <dt>{t('coverage.quoteBo.holder')}</dt>
        <dd>
          {quote.holder.name} · {quote.holder.idType ? t('coverage.holderIdType.' + quote.holder.idType) : ''} {quote.holder.idMasked}
          {quote.holder.province ? ' · ' + t('province.' + quote.holder.province) : ''} · {quote.holder.phone} · {quote.holder.email}
        </dd>
        <dt>{t('coverage.quote.steps.coverages')}</dt>
        <dd>
          {quote.coverages.map((item) => t('coverage.insuranceCoverage.' + item)).join(', ')} ·{' '}
          {t('coverage.deductiblePreference.' + quote.deductible)}
        </dd>
      </dl>
      <p className="m-field__hint">
        {t('coverage.quoteBo.consent', { version: data.consentVersion, date: format.dateTime(data.consentedAt) })}
        {data.externalReference ? ' · ' + t('coverage.quoteBo.reference', { reference: data.externalReference }) : ''}
        {data.dataReducedAt ? ' · ' + t('coverage.quoteBo.reduced', { date: format.date(data.dataReducedAt) }) : ''}
      </p>
      {quote.formalization ? (
        <p>
          <Link to={'/coverage/requests/' + encodeURIComponent(quote.formalization.requestId)}>
            {t('coverage.quoteBo.formalization', { code: quote.formalization.requestCode })}
          </Link>{' '}
          {quote.formalization.policyInForce ? <Badge tone="success">{t('coverage.quote.policyInForce')}</Badge> : null}
        </p>
      ) : null}
      {quote.failureReason ? <p>{quote.failureReason}</p> : null}
    </Card>
  );
}

function Options({ data }: { data: BackofficeInsuranceQuote }) {
  const { t } = useTranslation();
  const quote = data.quote;
  return (
    <Card title={t('coverage.quoteBo.options')}>
      {quote.options.length === 0 ? <p className="m-field__hint">{t('coverage.quoteBo.noOptions')}</p> : null}
      <ul className="m-coverage-list">
        {quote.options.map((option) => (
          <OptionLine key={option.id} option={option} />
        ))}
      </ul>
    </Card>
  );
}

function OptionLine({ option }: { option: BackofficeInsuranceQuote['quote']['options'][number] }) {
  const { t } = useTranslation();
  const format = useFormat(option.currency);
  return (
    <li className="m-coverage-item">
      <strong>{option.insurer}</strong> {option.chosen ? <Badge tone="info">{t('coverage.quote.chosenBadge')}</Badge> : null}
      <br />
      {t('coverage.quote.annual', { price: format.price(option.annualPremium, option.currency) })} ·{' '}
      {t('coverage.quote.monthly', { price: format.price(option.monthlyPremium, option.currency) })}
      <br />
      {option.coverages.map((item) => t('coverage.insuranceCoverage.' + item)).join(', ')} ·{' '}
      {t('coverage.quote.deductibleValue', { value: option.deductible })} ·{' '}
      {t('coverage.quote.validUntil', { date: format.date(option.validUntil) })}
      {option.conditions ? <p className="m-field__hint">{option.conditions}</p> : null}
    </li>
  );
}

function LoadOptions({ data }: { data: BackofficeInsuranceQuote }) {
  const { t } = useTranslation();
  const load = useLoadInsuranceQuoteOptions();
  const currency = data.quote.vehicle.currency ?? 'CRC';
  const [drafts, setDrafts] = useState<OptionDraft[]>([emptyOption(currency, data.quote.coverages)]);
  const [reference, setReference] = useState('');
  const [submitted, setSubmitted] = useState(false);
  const inputs = drafts.map(optionInput);
  const valid = inputs.every((input) => input !== null);
  const change = (index: number, patch: Partial<OptionDraft>) =>
    setDrafts((current) => current.map((draft, at) => (at === index ? { ...draft, ...patch } : draft)));
  return (
    <Card title={t('coverage.quoteBo.loadTitle')}>
      {drafts.map((draft, index) => (
        <fieldset key={index} className="m-coverage-partners">
          <div className="m-grid">
            <TextField label={t('coverage.quoteBo.insurer')} value={draft.insurer} maxLength={120} onChange={(event) => change(index, { insurer: event.target.value })} required />
            <TextField label={t('coverage.quoteBo.product')} value={draft.product} maxLength={120} onChange={(event) => change(index, { product: event.target.value })} />
            <TextField label={t('coverage.quoteBo.annual')} inputMode="decimal" value={draft.annualPremium} onChange={(event) => change(index, { annualPremium: event.target.value })} required />
            <TextField label={t('coverage.quoteBo.monthly')} inputMode="decimal" value={draft.monthlyPremium} onChange={(event) => change(index, { monthlyPremium: event.target.value })} required />
            <SelectField label={t('coverage.bo.currency')} options={CURRENCIES} value={draft.currency} onChange={(event) => change(index, { currency: event.target.value as 'CRC' | 'USD' })} />
            <TextField label={t('coverage.quoteBo.deductible')} value={draft.deductible} maxLength={200} onChange={(event) => change(index, { deductible: event.target.value })} required />
            <TextField label={t('coverage.bo.validUntil')} type="date" value={draft.validUntil} onChange={(event) => change(index, { validUntil: event.target.value })} required />
          </div>
          {INSURANCE_COVERAGES.map((coverage) => (
            <CheckboxField
              key={coverage}
              label={t('coverage.insuranceCoverage.' + coverage)}
              checked={draft.coverages.includes(coverage)}
              onChange={(event) =>
                change(index, {
                  coverages: event.target.checked
                    ? INSURANCE_COVERAGES.filter((item) => item === coverage || draft.coverages.includes(item))
                    : draft.coverages.filter((item) => item !== coverage),
                })
              }
            />
          ))}
          <TextAreaField label={t('coverage.quoteBo.conditions')} value={draft.conditions} maxLength={1000} onChange={(event) => change(index, { conditions: event.target.value })} />
          {drafts.length > 1 ? (
            <Button variant="link" onClick={() => setDrafts((current) => current.filter((_, at) => at !== index))}>
              {t('coverage.quoteBo.removeOption')}
            </Button>
          ) : null}
        </fieldset>
      ))}
      {drafts.length < 6 ? (
        <Button variant="secondary" onClick={() => setDrafts((current) => [...current, emptyOption(currency, data.quote.coverages)])}>
          {t('coverage.quoteBo.addOption')}
        </Button>
      ) : null}
      <TextField label={t('coverage.quoteBo.reference', { reference: '' })} value={reference} maxLength={80} onChange={(event) => setReference(event.target.value)} />
      {submitted && !valid ? <p className="m-field__error">{t('validation.required')}</p> : null}
      <ErrorAlert error={load.error} />
      <Button
        loading={load.isPending}
        onClick={() => {
          setSubmitted(true);
          if (!valid) return;
          load.mutate({
            id: data.quote.id,
            body: { options: inputs.filter((input): input is InsuranceQuoteOptionInput => input !== null), externalReference: optionalText(reference) },
          });
        }}
      >
        {t('coverage.quoteBo.load')}
      </Button>
    </Card>
  );
}

function FailQuote({ id }: { id: string }) {
  const { t } = useTranslation();
  const fail = useFailInsuranceQuote();
  const [reason, setReason] = useState('');
  return (
    <Card title={t('coverage.quoteBo.failTitle')}>
      <TextField label={t('coverage.quoteBo.failReason')} value={reason} maxLength={500} onChange={(event) => setReason(event.target.value)} />
      <ErrorAlert error={fail.error} />
      <Button variant="secondary" disabled={!reason.trim()} loading={fail.isPending} onClick={() => fail.mutate({ id, reason: reason.trim() })}>
        {t('coverage.quoteBo.fail')}
      </Button>
    </Card>
  );
}
