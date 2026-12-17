import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  CREDIT_TERM_OPTIONS,
  DEFAULT_CREDIT_TERM,
  canApplyOption,
  creditErrorFixPath,
  defaultDownPayment,
  parseAmount,
  useAmortizationSchedule,
  useCreateCreditApplication,
  useCreditSimulation,
  useListing,
  type CreditSimulation,
  type CreditSimulationOption,
  type CreditSimulationRequest,
  type LoanIssue,
} from '@motoria/api';
import {
  Alert,
  Button,
  CapacityBadge,
  Card,
  Dialog,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  SelectField,
  TextField,
  errorCode,
  useFormat,
  useSignIn,
} from '@motoria/ui';
import { appConfig } from '../../config';
import { CreditComparison } from './CreditComparison';
import './credit.css';

/** Espera antes de recalcular mientras la persona escribe la prima. */
const SIMULATION_DEBOUNCE_MS = 500;

const FIX_LABEL: Record<string, string> = {
  '/consents': 'credit.apply.fixConsent',
  '/identity': 'credit.apply.fixIdentity',
  '/credit/profile': 'credit.apply.fixProfile',
};

function sum(values: number[]): number {
  return values.reduce((total, value) => total + value, 0);
}

function useIssueText() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  return (issue: LoanIssue, option: CreditSimulationOption) =>
    t('credit.issue.' + issue, {
      min:
        issue === 'TERM_OUT_OF_RANGE' ? option.minTermMonths : format.price(option.minDownPayment, option.currency),
      max: option.maxTermMonths,
    });
}

/** Tabla de amortizacion de una opcion (GET /financing/products/{id}/schedule). */
function ScheduleDialog({ option, onClose }: { option: CreditSimulationOption | null; onClose: () => void }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const schedule = useAmortizationSchedule(
    option ? { productId: option.productId, loanAmount: option.loanAmount, termMonths: option.termMonths } : null,
  );
  const data = schedule.data;
  const currency = data?.currency ?? option?.currency;
  return (
    <Dialog
      open={option !== null}
      title={t('credit.schedule.title', { bank: option?.bankName ?? '' })}
      onClose={onClose}
      size="wide"
      footer={
        <Button variant="secondary" onClick={onClose}>
          {t('common.close')}
        </Button>
      }
    >
      {schedule.isLoading ? <Loading /> : null}
      <ErrorAlert error={schedule.error} />
      {data ? (
        <>
          <p>
            {t('credit.schedule.summary', {
              amount: format.price(data.loanAmount, currency),
              count: data.termMonths,
              rate: format.rate(data.annualRate),
            })}
          </p>
          <dl className="m-dl">
            <div className="m-dl__row">
              <dt>{t('credit.option.monthlyPayment')}</dt>
              <dd>{format.price(data.monthlyPayment, currency)}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('credit.option.originationFee')}</dt>
              <dd>{format.price(data.originationFee, currency)}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('credit.option.totalInterest')}</dt>
              <dd>{format.price(data.totalInterest, currency)}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('credit.option.totalPaid')}</dt>
              <dd>{format.price(data.totalPaid, currency)}</dd>
            </div>
          </dl>
          <div className="m-table-wrap m-credit-schedule">
            <table className="m-table">
              <thead>
                <tr>
                  <th scope="col">{t('credit.schedule.period')}</th>
                  <th scope="col">{t('credit.schedule.payment')}</th>
                  <th scope="col">{t('credit.schedule.interest')}</th>
                  <th scope="col">{t('credit.schedule.principal')}</th>
                  <th scope="col">{t('credit.schedule.balance')}</th>
                </tr>
              </thead>
              <tbody>
                {data.rows.map((row) => (
                  <tr key={row.period}>
                    <td>{row.period}</td>
                    <td>{format.price(row.payment, currency)}</td>
                    <td>{format.price(row.interest, currency)}</td>
                    <td>{format.price(row.principal, currency)}</td>
                    <td>{format.price(row.balance, currency)}</td>
                  </tr>
                ))}
              </tbody>
              <tfoot>
                <tr>
                  <th scope="row">{t('credit.schedule.totals')}</th>
                  <td>{format.price(sum(data.rows.map((row) => row.payment)), currency)}</td>
                  <td>{format.price(sum(data.rows.map((row) => row.interest)), currency)}</td>
                  <td>{format.price(sum(data.rows.map((row) => row.principal)), currency)}</td>
                  <td />
                </tr>
              </tfoot>
            </table>
          </div>
          <p className="m-text-muted">{t('credit.schedule.note')}</p>
        </>
      ) : null}
    </Dialog>
  );
}

/** Confirmacion de la solicitud de precalificacion: explica que datos recibe ese banco y solo ese. */
function ApplyDialog({
  option,
  simulation,
  onClose,
}: {
  option: CreditSimulationOption | null;
  simulation: CreditSimulation;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const navigate = useNavigate();
  const create = useCreateCreditApplication();
  const fixPath = create.error ? creditErrorFixPath(errorCode(create.error)) : null;
  const bank = option?.bankName ?? '';
  return (
    <Dialog
      open={option !== null}
      title={t('credit.apply.title', { bank })}
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button
            loading={create.isPending}
            onClick={() =>
              option &&
              create.mutate(
                {
                  listingId: simulation.listingId,
                  productId: option.productId,
                  downPayment: simulation.downPayment,
                  termMonths: simulation.termMonths,
                },
                { onSuccess: () => navigate('/credit/applications') },
              )
            }
          >
            {t('credit.apply.confirm')}
          </Button>
        </>
      }
    >
      <p>{t('credit.apply.intro', { bank })}</p>
      {/* Se envian exactamente la prima y el plazo de las opciones que la persona tiene a la vista. */}
      <p>
        <strong>
          {t('credit.apply.conditions', {
            downPayment: format.price(simulation.downPayment, simulation.currency),
            count: simulation.termMonths,
          })}
        </strong>
      </p>
      <ul>
        <li>{t('credit.apply.shareProfile')}</li>
        <li>{t('credit.apply.shareContact')}</li>
        <li>{t('credit.apply.shareSimulation')}</li>
      </ul>
      <p className="m-text-muted">{t('credit.notCic')}</p>
      <ErrorAlert error={create.error} />
      {fixPath ? (
        <p>
          <Link className="m-btn m-btn--secondary" to={fixPath}>
            {t(FIX_LABEL[fixPath])}
          </Link>
        </p>
      ) : null}
    </Dialog>
  );
}

function OptionCard({
  option,
  listingCurrency,
  signedIn,
  outdated,
  onSchedule,
  onApply,
}: {
  option: CreditSimulationOption;
  listingCurrency: string;
  signedIn: boolean;
  /** Los valores del formulario ya no son los de esta opcion: no se puede solicitar hasta recalcular. */
  outdated: boolean;
  onSchedule: () => void;
  onApply: () => void;
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const issueText = useIssueText();
  const price = (value: number) => format.price(value, option.currency);
  const capacity = option.capacity;
  const applicable = canApplyOption(option);
  const outdatedId = 'm-credit-outdated-' + option.productId;
  return (
    <li>
      <Card
        title={option.bankName + ' · ' + option.productName}
        actions={
          <div className="m-actions">
            <Button variant="secondary" aria-haspopup="dialog" onClick={onSchedule}>
              {t('credit.option.viewSchedule')}
            </Button>
            {signedIn && applicable ? (
              <Button
                aria-haspopup="dialog"
                disabled={outdated}
                aria-describedby={outdated ? outdatedId : undefined}
                onClick={onApply}
              >
                {t('credit.option.apply')}
              </Button>
            ) : null}
          </div>
        }
      >
        <p className="m-text-muted">
          {t('credit.rateValue', { rate: format.rate(option.annualRate) })} · {t('credit.rateType.' + option.rateType)}
          {option.currency !== listingCurrency ? ' · ' + t('currency.' + option.currency) : null}
        </p>
        <p className="m-credit-option__payment">
          <span className="m-credit-option__payment-label">{t('credit.option.monthlyPayment')}</span>
          <strong>{price(option.monthlyPayment)}</strong>
        </p>
        <dl className="m-dl">
          <div className="m-dl__row">
            <dt>{t('credit.option.loanAmount')}</dt>
            <dd>{price(option.loanAmount)}</dd>
          </div>
          <div className="m-dl__row">
            <dt>{t('credit.option.downPayment')}</dt>
            <dd>{price(option.downPayment)}</dd>
          </div>
          <div className="m-dl__row">
            <dt>{t('credit.option.term')}</dt>
            <dd>{t('credit.months', { count: option.termMonths })}</dd>
          </div>
          <div className="m-dl__row">
            <dt>{t('credit.option.originationFee')}</dt>
            <dd>{price(option.originationFee)}</dd>
          </div>
          <div className="m-dl__row">
            <dt>{t('credit.option.totalInterest')}</dt>
            <dd>{price(option.totalInterest)}</dd>
          </div>
          <div className="m-dl__row">
            <dt>{t('credit.option.totalPaid')}</dt>
            <dd>{price(option.totalPaid)}</dd>
          </div>
        </dl>
        {option.issues.length > 0 ? (
          <Alert tone="warning" title={t('credit.option.issuesTitle')}>
            <ul>
              {option.issues.map((issue) => (
                <li key={issue}>{issueText(issue, option)}</li>
              ))}
            </ul>
          </Alert>
        ) : null}
        {capacity ? (
          <div className="m-credit-capacity">
            <p>
              <CapacityBadge result={capacity.result} />
            </p>
            <p>
              {t('credit.option.capacityRatio', {
                ratio: format.rate(capacity.debtRatioPct),
                max: format.rate(capacity.maxDebtRatioPct),
              })}
            </p>
            <p>{t('credit.option.maxPayment', { amount: price(capacity.maxPayment) })}</p>
            {capacity.result !== 'EXCEEDS' ? (
              <p>{t('credit.option.freeAfter', { pct: format.rate(capacity.freeAfterPct) })}</p>
            ) : null}
            {capacity.suggestedDownPayment !== null && capacity.suggestedDownPayment !== undefined ? (
              <p>
                <strong>{t('credit.option.suggestedDownPayment', { amount: price(capacity.suggestedDownPayment) })}</strong>
              </p>
            ) : null}
          </div>
        ) : null}
        {!signedIn ? <p className="m-text-muted">{t('credit.option.applySignIn')}</p> : null}
        {signedIn && !applicable ? <p className="m-text-muted">{t('credit.option.applyBlocked')}</p> : null}
        {signedIn && applicable && outdated ? (
          <p id={outdatedId} className="m-text-muted">
            {t('credit.option.applyOutdated')}
          </p>
        ) : null}
      </Card>
    </li>
  );
}

/** Simulador de credito de un anuncio (add-estudio-crediticio): una tarjeta por banco con cuota y capacidad de pago. */
export function CreditSimulatorPage() {
  const { id } = useParams();
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const format = useFormat(appConfig.currency);
  const listing = useListing(id);
  const signedIn = auth.isAuthenticated;

  const [downText, setDownText] = useState<string | null>(null);
  const [term, setTerm] = useState<number>(DEFAULT_CREDIT_TERM);
  const [request, setRequest] = useState<CreditSimulationRequest | null>(null);
  const [scheduleFor, setScheduleFor] = useState<CreditSimulationOption | null>(null);
  const [applyFor, setApplyFor] = useState<CreditSimulationOption | null>(null);

  const price = listing.data?.price;
  const currency = listing.data?.currency ?? appConfig.currency;
  const downValue = downText ?? (price !== undefined ? String(defaultDownPayment(price, currency)) : '');
  const downPayment = parseAmount(downValue);
  const valid = downPayment !== null && price !== undefined && downPayment < price;

  const candidate = useMemo<CreditSimulationRequest | null>(
    () => (id && valid && downPayment !== null ? { listingId: id, downPayment, termMonths: term } : null),
    [id, valid, downPayment, term],
  );

  // La primera simulacion sale de una vez; las siguientes esperan a que la persona deje de escribir.
  const hasRequest = request !== null;
  useEffect(() => {
    if (!candidate) return undefined;
    const timer = window.setTimeout(() => setRequest(candidate), hasRequest ? SIMULATION_DEBOUNCE_MS : 0);
    return () => window.clearTimeout(timer);
  }, [candidate, hasRequest]);

  const simulation = useCreditSimulation(auth.isLoading ? null : request, signedIn);
  // Las opciones solo valen para la prima y el plazo que estan escritos: si cambian (o se esta recalculando),
  // los resultados se marcan como desactualizados y no se puede solicitar con ellos.
  const resultsCurrent =
    candidate !== null &&
    request !== null &&
    candidate.listingId === request.listingId &&
    candidate.downPayment === request.downPayment &&
    candidate.termMonths === request.termMonths &&
    !simulation.isPlaceholderData &&
    !simulation.isError;
  useEffect(() => {
    if (!resultsCurrent) setApplyFor(null);
  }, [resultsCurrent]);

  if (listing.isLoading) return <Loading />;
  if (listing.error || !listing.data) {
    return (
      <>
        <ErrorAlert error={listing.error} />
        <Link to="/search">{t('listing.backToSearch')}</Link>
      </>
    );
  }

  const data = listing.data;
  const name = data.title || [data.brand, data.model, data.modelYear].filter(Boolean).join(' ') || t('listing.untitled');
  // Con una prima invalida no se muestran resultados de una simulacion anterior.
  const result = candidate ? simulation.data : undefined;
  const options = result?.options ?? [];
  const otherCurrency = result ? options.some((option) => option.currency !== result.currency) : false;
  const termOptions = CREDIT_TERM_OPTIONS.map((value) => ({
    value: String(value),
    label: t('credit.months', { count: value }),
  }));

  return (
    <article className="m-credit">
      <p>
        <Link to={'/listings/' + encodeURIComponent(data.id)}>{t('credit.simulator.back')}</Link>
      </p>
      <PageTitle subtitle={name + ' · ' + format.price(data.price, data.currency)}>{t('credit.simulator.title')}</PageTitle>

      <Alert tone="info" title={t('credit.simulator.disclaimerTitle')}>
        <p>{t('credit.simulator.disclaimer')}</p>
        <p>{t('credit.notCic')}</p>
      </Alert>

      <Card title={t('credit.simulator.formTitle')}>
        <form
          className="m-form"
          noValidate
          onSubmit={(event) => {
            event.preventDefault();
            if (!candidate) return;
            setRequest(candidate);
            if (request && JSON.stringify(request) === JSON.stringify(candidate)) void simulation.refetch();
          }}
        >
          <div className="m-form-grid">
            <TextField
              label={t('credit.simulator.downPayment', { currency: data.currency })}
              hint={t('credit.simulator.downPaymentHint', { price: format.price(data.price, data.currency) })}
              inputMode="decimal"
              autoComplete="off"
              required
              error={downValue !== '' && !valid ? t('credit.simulator.invalidDownPayment') : undefined}
              value={downValue}
              onChange={(event) => setDownText(event.target.value)}
            />
            <SelectField
              label={t('credit.simulator.term')}
              options={termOptions}
              value={String(term)}
              onChange={(event) => setTerm(Number(event.target.value))}
            />
          </div>
          <div className="m-actions">
            <Button type="submit" disabled={!candidate} loading={simulation.isFetching}>
              {simulation.isFetching ? t('credit.simulator.calculating') : t('credit.simulator.calculate')}
            </Button>
          </div>
        </form>
      </Card>

      {!auth.isLoading && !signedIn ? (
        <Alert tone="info" title={t('credit.simulator.signInTitle')}>
          <p>{t('credit.simulator.signInBody')}</p>
          <p>
            <Button onClick={signIn}>{t('credit.simulator.signIn')}</Button>
          </p>
        </Alert>
      ) : null}
      {result && result.signedIn && !result.hasProfile ? (
        <Alert tone="info" title={t('credit.simulator.profileTitle')}>
          <p>{t('credit.simulator.profileBody')}</p>
          <p>
            <Link className="m-btn m-btn--primary" to="/credit/profile">
              {t('credit.simulator.profileCta')}
            </Link>
          </p>
        </Alert>
      ) : null}

      <ErrorAlert error={simulation.error} />
      {simulation.isLoading ? <Loading label={t('credit.simulator.calculating')} /> : null}
      {!candidate && simulation.data ? <p className="m-text-muted">{t('credit.simulator.resultsHidden')}</p> : null}
      {result ? (
        <section aria-labelledby="credit-results-title" aria-busy={simulation.isFetching || undefined}>
          <h2 id="credit-results-title" className="m-credit__section-title">
            {t('credit.simulator.resultsTitle')}
          </h2>
          {!resultsCurrent ? (
            <Alert tone="warning" title={t('credit.simulator.outdatedTitle')}>
              <p>{t('credit.simulator.outdatedBody')}</p>
            </Alert>
          ) : null}
          {otherCurrency ? (
            <p className="m-text-muted">
              {t('credit.simulator.exchangeNote', { rate: format.price(result.exchangeRate, 'CRC') })}
            </p>
          ) : null}
          {options.length === 0 ? <EmptyState>{t('credit.simulator.empty')}</EmptyState> : null}
          <CreditComparison options={options} listingCurrency={result.currency} exchangeRate={result.exchangeRate} />
          <ul className="m-credit-options">
            {options.map((option) => (
              <OptionCard
                key={option.productId}
                option={option}
                listingCurrency={result.currency}
                signedIn={signedIn}
                outdated={!resultsCurrent}
                onSchedule={() => setScheduleFor(option)}
                onApply={() => setApplyFor(option)}
              />
            ))}
          </ul>
        </section>
      ) : null}

      {scheduleFor ? <ScheduleDialog option={scheduleFor} onClose={() => setScheduleFor(null)} /> : null}
      {applyFor && result && resultsCurrent ? (
        <ApplyDialog key={applyFor.productId} option={applyFor} simulation={result} onClose={() => setApplyFor(null)} />
      ) : null}
    </article>
  );
}
