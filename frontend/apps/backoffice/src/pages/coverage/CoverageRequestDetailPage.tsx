import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  CLAIM_COMPONENTS,
  coverageStatusTone,
  useBackofficeCoverageRequest,
  useCoverageRequestAction,
  type BackofficeCoverageRequest,
  type ClaimComponent,
  type CoverageProduct,
  type CoverageRequestAction,
  type CoverageRequestStatus,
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
import { localToIso, optionalNumber, optionalText } from './shared';
import './coverage.css';

const CURRENCIES = [
  { value: 'USD', label: 'USD' },
  { value: 'CRC', label: 'CRC' },
];

/** Detalle de una solicitud: datos enviados, decision del aliado, ofertas, emision y atribucion. */
export function CoverageRequestDetailPage() {
  const { id } = useParams();
  const { t } = useTranslation();
  const detail = useBackofficeCoverageRequest(id);
  const action = useCoverageRequestAction(id ?? '');
  if (detail.isLoading) return <Loading />;
  if (!detail.data) return <ErrorAlert error={detail.error} />;
  const data = detail.data;
  const run = (value: CoverageRequestAction) => action.mutate(value);
  return (
    <>
      <p>
        <Link to="/coverage/requests">{t('coverage.bo.requestsTitle')}</Link>
      </p>
      <PageTitle subtitle={t('coverage.product.' + data.request.product) + ' · ' + data.request.partnerName}>
        {data.request.code}
      </PageTitle>
      <ErrorAlert error={action.error} />
      <Summary data={data} />
      <Decision data={data} busy={action.isPending} run={run} />
      <Transition data={data} busy={action.isPending} run={run} />
      {data.request.product !== 'FINANCING' && ['SENT', 'ELIGIBILITY_CHECK', 'QUOTED', 'OFFERED'].includes(data.request.status) ? (
        <OfferForm busy={action.isPending} run={run} />
      ) : null}
      {data.request.product !== 'FINANCING' && data.request.status === 'ACCEPTED' ? (
        <IssueForm product={data.request.product} busy={action.isPending} run={run} />
      ) : null}
      {data.request.product === 'FINANCING' && data.request.status === 'PREAPPROVED' ? (
        <DisburseForm busy={action.isPending} run={run} />
      ) : null}
      <Attribution data={data} />
    </>
  );
}

function Summary({ data }: { data: BackofficeCoverageRequest }) {
  const { t } = useTranslation();
  const format = useFormat('USD');
  const request = data.request;
  return (
    <Card title={t('coverage.bo.buyer')}>
      <p>
        <Badge tone={coverageStatusTone(request)}>{t('coverage.status.' + request.status)}</Badge>{' '}
        {request.covered ? <Badge tone="success">{t('coverage.mine.covered')}</Badge> : null}
      </p>
      <p>
        {data.buyer.name ?? ''} · {data.buyer.phone ?? ''} · {data.buyer.email ?? ''}
      </p>
      <p>{request.vehicle.label}</p>
      {request.partnerType === 'INSURANCE_BROKER' ? (
        <p>{t('coverage.bo.advisor', { broker: request.partnerName, license: request.partnerLicense ?? '-' })}</p>
      ) : null}
      {request.origin ? <p>{t('coverage.bo.origin', { origin: t('coverage.origin.' + request.origin) })}</p> : null}
      {request.requestedPlanMonths !== null ? (
        <p>
          {t('coverage.bo.requestedPlan', {
            months: request.requestedPlanMonths,
            price: request.requestedPrice !== null ? format.price(request.requestedPrice, request.requestedCurrency ?? 'USD') : '-',
          })}
        </p>
      ) : null}
      {request.rvScope ? <p>{t('coverage.bo.rvScope', { scope: t('coverage.rvScope.' + request.rvScope) })}</p> : null}
      <p className="m-field__hint">{t('coverage.bo.consent', { version: data.consentVersion, date: format.dateTime(data.consentedAt) })}</p>
      {data.contactType ? <p>{t('coverage.bo.contactType', { type: t('coverage.ruleEvent.' + data.contactType) })}</p> : null}
      {data.recordedFailures ? <p>{t('coverage.bo.recordedFailures', { list: data.recordedFailures })}</p> : null}
      {request.offers.length > 0 ? (
        <ul>
          {request.offers.map((offer) => (
            <li key={offer.id}>
              {offer.label} · {format.price(offer.price, offer.currency)} · {offer.status}
            </li>
          ))}
        </ul>
      ) : null}
      {request.timeline.length > 0 ? (
        <details>
          <summary>{t('coverage.mine.timeline')}</summary>
          <ol className="m-coverage-timeline">
            {request.timeline.map((entry, index) => (
              <li key={index}>
                {format.dateTime(entry.at)} · {entry.kind}
                {entry.toStatus ? ' → ' + t('coverage.status.' + entry.toStatus) : ''}
                {entry.recipient ? ' · ' + entry.recipient : ''}
                {entry.note ? ' · ' + entry.note : ''}
              </li>
            ))}
          </ol>
        </details>
      ) : null}
    </Card>
  );
}

interface ActionProps {
  busy: boolean;
  run: (action: CoverageRequestAction) => void;
}

function Decision({ data, busy, run }: { data: BackofficeCoverageRequest } & ActionProps) {
  const { t } = useTranslation();
  const [note, setNote] = useState(data.partnerDecisionNote ?? '');
  return (
    <Card title={t('coverage.bo.decisionNote')}>
      {data.recordedFailures ? <p className="m-field__hint">{t('coverage.bo.decisionRequired')}</p> : null}
      <TextAreaField label={t('coverage.bo.note')} value={note} maxLength={1000} onChange={(event) => setNote(event.target.value)} />
      <Button variant="secondary" loading={busy} disabled={!note.trim()} onClick={() => run({ kind: 'decision', note: note.trim() })}>
        {t('coverage.bo.save')}
      </Button>
      <CheckboxField
        label={t('coverage.bo.priorCustomer')}
        checked={data.priorCustomer}
        disabled={busy}
        onChange={(event) => run({ kind: 'priorCustomer', priorCustomer: event.target.checked })}
      />
    </Card>
  );
}

function Transition({ data, busy, run }: { data: BackofficeCoverageRequest } & ActionProps) {
  const { t } = useTranslation();
  const [to, setTo] = useState<CoverageRequestStatus | ''>('');
  const [note, setNote] = useState('');
  if (data.nextStatuses.length === 0) return null;
  return (
    <Card title={t('coverage.bo.transition')}>
      <SelectField
        label={t('coverage.bo.transition')}
        placeholder="—"
        options={data.nextStatuses.map((status) => ({ value: status, label: t('coverage.status.' + status) }))}
        value={to}
        onChange={(event) => setTo(event.target.value as CoverageRequestStatus)}
      />
      <TextField label={t('coverage.bo.note')} value={note} maxLength={1000} onChange={(event) => setNote(event.target.value)} />
      <Button
        loading={busy}
        disabled={!to}
        onClick={() => {
          if (to) run({ kind: 'transition', to, note: optionalText(note) ?? undefined });
        }}
      >
        {t('coverage.bo.move')}
      </Button>
    </Card>
  );
}

function OfferForm({ busy, run }: ActionProps) {
  const { t } = useTranslation();
  const [label, setLabel] = useState('');
  const [coverages, setCoverages] = useState('');
  const [months, setMonths] = useState('');
  const [price, setPrice] = useState('');
  const [deductible, setDeductible] = useState('');
  const [currency, setCurrency] = useState('USD');
  const [validUntil, setValidUntil] = useState('');
  const [documentUrl, setDocumentUrl] = useState('');
  const [terms, setTerms] = useState('');
  const priceValue = optionalNumber(price);
  return (
    <Card title={t('coverage.bo.addOffer')}>
      <TextField label={t('coverage.bo.offerLabel')} value={label} maxLength={160} onChange={(event) => setLabel(event.target.value)} />
      <TextField label={t('coverage.bo.coverages')} value={coverages} maxLength={500} onChange={(event) => setCoverages(event.target.value)} />
      <div className="m-grid">
        <TextField label={t('coverage.bo.planMonths')} inputMode="numeric" value={months} onChange={(event) => setMonths(event.target.value)} />
        <TextField label={t('coverage.bo.price')} inputMode="decimal" value={price} onChange={(event) => setPrice(event.target.value)} />
        <TextField label={t('coverage.bo.deductible')} inputMode="decimal" value={deductible} onChange={(event) => setDeductible(event.target.value)} />
        <SelectField label={t('coverage.bo.currency')} options={CURRENCIES} value={currency} onChange={(event) => setCurrency(event.target.value)} />
        <TextField label={t('coverage.bo.validUntil')} type="datetime-local" value={validUntil} onChange={(event) => setValidUntil(event.target.value)} />
      </div>
      <TextField label={t('coverage.bo.documentUrl')} type="url" value={documentUrl} onChange={(event) => setDocumentUrl(event.target.value)} />
      <TextAreaField label={t('coverage.bo.terms')} value={terms} maxLength={2000} onChange={(event) => setTerms(event.target.value)} />
      <Button
        loading={busy}
        disabled={!label.trim() || priceValue === null}
        onClick={() =>
          run({
            kind: 'offer',
            offer: {
              label: label.trim(),
              coverages: optionalText(coverages),
              planMonths: optionalNumber(months),
              price: priceValue ?? 0,
              deductible: optionalNumber(deductible),
              currency,
              validUntil: localToIso(validUntil),
              documentUrl: optionalText(documentUrl),
              terms: optionalText(terms),
            },
          })
        }
      >
        {t('coverage.bo.addOffer')}
      </Button>
    </Card>
  );
}

function IssueForm({ product, busy, run }: ActionProps & { product: CoverageProduct }) {
  const { t } = useTranslation();
  const policy = product === 'INSURANCE';
  const [documentUrl, setDocumentUrl] = useState('');
  const [datesVerified, setDatesVerified] = useState(false);
  const [number, setNumber] = useState('');
  const [startsAt, setStartsAt] = useState('');
  const [endsAt, setEndsAt] = useState('');
  const [channel, setChannel] = useState('');
  const [premium, setPremium] = useState('');
  const [currency, setCurrency] = useState('USD');
  const [months, setMonths] = useState('');
  const [waitingDays, setWaitingDays] = useState('');
  const [waitingKm, setWaitingKm] = useState('');
  const [components, setComponents] = useState<ClaimComponent[]>(['ENGINE', 'TRANSMISSION']);
  const start = localToIso(startsAt);
  const end = localToIso(endsAt);
  return (
    <Card title={t('coverage.bo.issueTitle')}>
      <TextField label={t('coverage.bo.number')} value={number} maxLength={60} onChange={(event) => setNumber(event.target.value)} />
      <div className="m-grid">
        <TextField label={t('coverage.bo.startsAt')} type="datetime-local" value={startsAt} onChange={(event) => setStartsAt(event.target.value)} />
        <TextField label={t('coverage.bo.endsAt')} type="datetime-local" value={endsAt} onChange={(event) => setEndsAt(event.target.value)} />
        <TextField label={t('coverage.bo.premium')} inputMode="decimal" value={premium} onChange={(event) => setPremium(event.target.value)} />
        <SelectField label={t('coverage.bo.currency')} options={CURRENCIES} value={currency} onChange={(event) => setCurrency(event.target.value)} />
        <TextField label={t('coverage.bo.planMonths')} inputMode="numeric" value={months} onChange={(event) => setMonths(event.target.value)} />
        <TextField label={t('coverage.bo.waitingDays')} inputMode="numeric" value={waitingDays} onChange={(event) => setWaitingDays(event.target.value)} />
        <TextField label={t('coverage.bo.waitingKm')} inputMode="numeric" value={waitingKm} onChange={(event) => setWaitingKm(event.target.value)} />
      </div>
      <TextField label={t('coverage.bo.claimsChannel')} value={channel} maxLength={200} onChange={(event) => setChannel(event.target.value)} />
      <TextField
        label={t('coverage.bo.documentUrl')}
        type="url"
        value={documentUrl}
        maxLength={500}
        onChange={(event) => setDocumentUrl(event.target.value)}
      />
      <CheckboxField
        label={t('coverage.bo.datesVerified')}
        checked={datesVerified}
        onChange={(event) => setDatesVerified(event.target.checked)}
      />
      {policy ? <p className="m-field__hint">{t('coverage.bo.policyNeedsDocument')}</p> : null}
      <fieldset className="m-coverage-partners">
        <legend>{t('coverage.claimForm.component')}</legend>
        {CLAIM_COMPONENTS.map((component) => (
          <CheckboxField
            key={component}
            label={t('coverage.component.' + component)}
            checked={components.includes(component)}
            onChange={(event) =>
              setComponents(event.target.checked ? [...components, component] : components.filter((item) => item !== component))
            }
          />
        ))}
      </fieldset>
      <Button
        loading={busy}
        disabled={!number.trim() || !start || !end || !channel.trim() || (policy && (!documentUrl.trim() || !datesVerified))}
        onClick={() =>
          run({
            kind: 'issue',
            issue: {
              number: number.trim(),
              startsAt: start ?? '',
              endsAt: end ?? '',
              claimsChannel: channel.trim(),
              premium: optionalNumber(premium),
              currency,
              planMonths: optionalNumber(months),
              components,
              waitingDays: optionalNumber(waitingDays),
              waitingKm: optionalNumber(waitingKm),
              documentUrl: optionalText(documentUrl),
              datesVerified,
            },
          })
        }
      >
        {t('coverage.bo.issue')}
      </Button>
    </Card>
  );
}

function DisburseForm({ busy, run }: ActionProps) {
  const { t } = useTranslation();
  const [amount, setAmount] = useState('');
  const [currency, setCurrency] = useState('CRC');
  const value = optionalNumber(amount);
  return (
    <Card title={t('coverage.bo.disburse')}>
      <div className="m-grid">
        <TextField label={t('coverage.bo.amount')} inputMode="decimal" value={amount} onChange={(event) => setAmount(event.target.value)} />
        <SelectField label={t('coverage.bo.currency')} options={CURRENCIES} value={currency} onChange={(event) => setCurrency(event.target.value)} />
      </div>
      <Button loading={busy} disabled={value === null || value <= 0} onClick={() => run({ kind: 'disburse', amount: value ?? 0, currency })}>
        {t('coverage.bo.disburse')}
      </Button>
    </Card>
  );
}

function Attribution({ data }: { data: BackofficeCoverageRequest }) {
  const { t } = useTranslation();
  const format = useFormat('USD');
  if (data.attribution.length === 0) return null;
  return (
    <Card title={t('coverage.bo.attribution')}>
      <table className="m-table">
        <thead>
          <tr>
            <th>{t('coverage.bo.period')}</th>
            <th>{t('coverage.bo.event')}</th>
            <th>{t('coverage.bo.expected')}</th>
            <th>{t('coverage.bo.status')}</th>
          </tr>
        </thead>
        <tbody>
          {data.attribution.map((line) => (
            <tr key={line.id}>
              <td>{line.period}</td>
              <td>
                {t('coverage.attributionKind.' + line.kind)}
                {line.ruleEvent ? ' · ' + t('coverage.ruleEvent.' + line.ruleEvent) : ''}
              </td>
              <td>
                {format.price(line.expectedAmount, line.currency)}
                {!line.attributable && line.reason ? (
                  <>
                    <br />
                    <span className="m-field__hint">{t('coverage.reason.' + line.reason)}</span>
                  </>
                ) : null}
              </td>
              <td>{t('coverage.lineStatus.' + line.lineStatus)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </Card>
  );
}
