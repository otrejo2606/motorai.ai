import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  ApiError,
  CR_PROVINCES,
  DEDUCTIBLE_PREFERENCES,
  EMPTY_QUOTE_DRAFT,
  HOLDER_ID_TYPES,
  INSURANCE_COVERAGES,
  INSURANCE_QUOTE_STEPS,
  INSURED_VEHICLE_TYPES,
  QUOTE_POLL_LIMIT_MS,
  VEHICLE_USES,
  buildInsuranceQuoteRequest,
  insuranceQuoteTone,
  isQuoteOptionChoosable,
  quoteDraftFromPrefill,
  quoteHasPolicy,
  useChooseInsuranceQuoteOption,
  useCoverageSettings,
  useCreateInsuranceQuote,
  useInsuranceQuote,
  useInsuranceQuotePrefill,
  validateQuoteStep,
  type CoverageRequestOrigin,
  type InsuranceCoverage,
  type InsuranceQuote,
  type InsuranceQuoteDraft,
  type InsuranceQuoteOption,
  type InsuranceQuoteTarget,
  type QuoteDraftErrors,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  CheckboxField,
  Dialog,
  ErrorAlert,
  Loading,
  SelectField,
  Stepper,
  TextField,
  costaRicaDateKey,
  useEnumOptions,
  useFormat,
  useSignIn,
} from '@motoria/ui';
import './coverage.css';

// Cotizacion de seguro en linea (add-respaldo-aliados D14), movil primero en pasos cortos: vehiculo, conductor,
// coberturas y resultado. Las opciones llegan al instante (simulador) o por sondeo corto; si tardan, «le avisamos».
// Una cotizacion no es una poliza: GSI (correduria registrada en SUGESE) asesora y formaliza; la aseguradora emite.

/** Hoy en Costa Rica (AAAA-MM-DD), para validar edad y año. */
function todayCr(): string {
  return costaRicaDateKey(new Date().toISOString());
}

export function InsuranceQuoteDialog({
  origin,
  target,
  open,
  onClose,
  onContactInstead,
}: {
  origin: CoverageRequestOrigin;
  target: InsuranceQuoteTarget;
  open: boolean;
  onClose: () => void;
  /** Respaldo: abre «Prefiero que me contacten» (solo si la corredora esta disponible). */
  onContactInstead?: () => void;
}) {
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const settings = useCoverageSettings();
  const quoteSettings = settings.data?.insuranceQuote;
  const prefill = useInsuranceQuotePrefill(origin, target, open && auth.isAuthenticated);
  const create = useCreateInsuranceQuote();
  const [step, setStep] = useState(0);
  const [draft, setDraft] = useState<InsuranceQuoteDraft>(() => quoteDraftFromPrefill(null, target));
  const [initialized, setInitialized] = useState(false);
  const [errors, setErrors] = useState<QuoteDraftErrors>({});
  const [consent, setConsent] = useState(false);
  const [consentError, setConsentError] = useState(false);
  const [quoteId, setQuoteId] = useState<string | null>(null);
  const [slow, setSlow] = useState(false);
  const polled = useInsuranceQuote(quoteId, !slow);
  const quote = polled.data ?? create.data ?? null;

  useEffect(() => {
    if (!initialized && prefill.data) {
      setDraft(quoteDraftFromPrefill(prefill.data, target));
      setInitialized(true);
    }
  }, [initialized, prefill.data, target]);

  useEffect(() => {
    if (!quoteId || quote?.status !== 'QUOTING') return undefined;
    const timer = window.setTimeout(() => setSlow(true), QUOTE_POLL_LIMIT_MS);
    return () => window.clearTimeout(timer);
  }, [quoteId, quote?.status]);

  const advisor = quoteSettings?.advisorName ?? '';
  const platform = quoteSettings?.platformName ?? '';
  const stepKey = INSURANCE_QUOTE_STEPS[step];
  const apiError = create.error instanceof ApiError ? create.error : null;
  const inProgress = apiError?.code === 'COVERAGE_QUOTE_IN_PROGRESS' ? apiError.details[0] ?? '' : null;
  const unavailable = apiError?.code === 'COVERAGE_QUOTE_NOT_AVAILABLE' || quote?.status === 'FAILED';

  const update = <K extends keyof InsuranceQuoteDraft>(key: K, value: InsuranceQuoteDraft[K]) => {
    setDraft((current) => ({ ...current, [key]: value }));
    setErrors((current) => ({ ...current, [key]: undefined }));
  };

  const close = () => {
    setStep(0);
    setErrors({});
    setConsent(false);
    setConsentError(false);
    setQuoteId(null);
    setSlow(false);
    setInitialized(false);
    setDraft(EMPTY_QUOTE_DRAFT);
    create.reset();
    onClose();
  };

  const next = () => {
    const found = validateQuoteStep(stepKey, draft, todayCr());
    setErrors(found);
    if (Object.keys(found).length > 0) return;
    if (stepKey === 'coverages') {
      if (!consent) {
        setConsentError(true);
        return;
      }
      create.mutate(buildInsuranceQuoteRequest(draft, origin, target, quoteSettings?.consentVersion ?? '', consent), {
        onSuccess: (created) => {
          setQuoteId(created.id);
          setStep(3);
        },
      });
      return;
    }
    setStep((current) => Math.min(current + 1, 3));
  };

  const error = (key: keyof InsuranceQuoteDraft) => (errors[key] ? t('coverage.quote.errors.' + errors[key]) : undefined);

  const footer = !auth.isAuthenticated ? (
    <Button onClick={signIn}>{t('coverage.quote.signIn')}</Button>
  ) : stepKey === 'result' ? (
    <>
      {quote && (quote.status === 'QUOTED' || quote.status === 'CHOSEN' || quote.status === 'QUOTING') ? (
        <Link className="m-btn m-btn--secondary" to="/mis-respaldos" onClick={close}>
          {t('coverage.quote.goMine')}
        </Link>
      ) : null}
      <Button onClick={close}>{t('common.close')}</Button>
    </>
  ) : (
    <>
      {step > 0 ? (
        <Button variant="secondary" onClick={() => setStep((current) => current - 1)} disabled={create.isPending}>
          {t('coverage.quote.back')}
        </Button>
      ) : (
        <Button variant="secondary" onClick={close}>
          {t('common.cancel')}
        </Button>
      )}
      <Button onClick={next} loading={create.isPending} disabled={!quoteSettings?.available}>
        {stepKey === 'coverages' ? t('coverage.quote.submit') : t('coverage.quote.next')}
      </Button>
    </>
  );

  return (
    <Dialog open={open} title={t('coverage.quote.title')} onClose={close} footer={footer}>
      <div className="m-quote">
        <Stepper
          steps={INSURANCE_QUOTE_STEPS.map((key) => ({ key, label: t('coverage.quote.steps.' + key) }))}
          current={step}
          label={t('coverage.quote.stepOf', { current: step + 1, total: INSURANCE_QUOTE_STEPS.length })}
        />
        {!auth.isAuthenticated ? (
          <>
            <p>{t('coverage.quote.intro', { advisor })}</p>
            <p className="m-field__hint">{t('coverage.quote.optional')}</p>
          </>
        ) : stepKey === 'vehicle' ? (
          <VehicleStep draft={draft} update={update} error={error} prefilled={initialized} loading={prefill.isLoading} />
        ) : stepKey === 'driver' ? (
          <DriverStep draft={draft} update={update} error={error} />
        ) : stepKey === 'coverages' ? (
          <>
            <CoveragesStep draft={draft} update={update} error={error} />
            <CheckboxField
              label={t('coverage.quote.consent', { platform, advisor })}
              checked={consent}
              onChange={(event) => {
                setConsent(event.target.checked);
                setConsentError(false);
              }}
              error={consentError ? t('coverage.quote.consentRequired') : undefined}
            />
            {quoteSettings ? (
              <p className="m-field__hint">{t('coverage.quote.consentVersion', { version: quoteSettings.consentVersion })}</p>
            ) : null}
            {inProgress !== null ? (
              <Alert tone="warning">{t('coverage.quote.inProgress', { code: inProgress })}</Alert>
            ) : apiError?.code === 'COVERAGE_QUOTE_NOT_AVAILABLE' ? null : (
              <ErrorAlert error={create.error} />
            )}
          </>
        ) : quote ? (
          <QuoteOutcome quote={quote} slow={slow} />
        ) : (
          <Loading />
        )}
        {unavailable ? (
          <Alert tone="warning" title={t('coverage.quote.failed')}>
            {onContactInstead ? (
              <Button
                variant="secondary"
                onClick={() => {
                  close();
                  onContactInstead();
                }}
              >
                {t('coverage.quote.contactInstead')}
              </Button>
            ) : null}
          </Alert>
        ) : null}
        {auth.isAuthenticated && stepKey !== 'result' && onContactInstead ? (
          <p className="m-quote__contact">
            <Button
              variant="link"
              onClick={() => {
                close();
                onContactInstead();
              }}
            >
              {t('coverage.quote.contactInstead')}
            </Button>
          </p>
        ) : null}
      </div>
    </Dialog>
  );
}

type StepProps = {
  draft: InsuranceQuoteDraft;
  update: <K extends keyof InsuranceQuoteDraft>(key: K, value: InsuranceQuoteDraft[K]) => void;
  error: (key: keyof InsuranceQuoteDraft) => string | undefined;
};

function VehicleStep({ draft, update, error, prefilled, loading }: StepProps & { prefilled: boolean; loading: boolean }) {
  const { t } = useTranslation();
  const types = useEnumOptions(INSURED_VEHICLE_TYPES, 'coverage.insuredVehicleType');
  const uses = useEnumOptions(VEHICLE_USES, 'coverage.vehicleUse');
  const currencies = useEnumOptions(['CRC', 'USD'], 'currency');
  if (loading) return <Loading />;
  return (
    <div className="m-quote__fields">
      {prefilled ? <p className="m-field__hint">{t('coverage.quote.prefilled')}</p> : null}
      <TextField
        label={t('coverage.quote.vehicle.plate')}
        value={draft.plate}
        maxLength={12}
        autoCapitalize="characters"
        onChange={(event) => update('plate', event.target.value)}
        error={error('plate')}
        required
      />
      <div className="m-quote__row">
        <TextField
          label={t('coverage.quote.vehicle.brand')}
          value={draft.brand}
          maxLength={80}
          onChange={(event) => update('brand', event.target.value)}
          error={error('brand')}
          required
        />
        <TextField
          label={t('coverage.quote.vehicle.model')}
          value={draft.model}
          maxLength={80}
          onChange={(event) => update('model', event.target.value)}
          error={error('model')}
          required
        />
      </div>
      <div className="m-quote__row">
        <TextField
          label={t('coverage.quote.vehicle.year')}
          value={draft.year}
          inputMode="numeric"
          maxLength={4}
          onChange={(event) => update('year', event.target.value.replace(/\D/g, ''))}
          error={error('year')}
          required
        />
        <SelectField
          label={t('coverage.quote.vehicle.type')}
          options={types}
          value={draft.type}
          onChange={(event) => update('type', event.target.value as InsuranceQuoteDraft['type'])}
        />
      </div>
      <SelectField
        label={t('coverage.quote.vehicle.use')}
        options={uses}
        value={draft.use}
        onChange={(event) => update('use', event.target.value as InsuranceQuoteDraft['use'])}
      />
      <div className="m-quote__row">
        <TextField
          label={t('coverage.quote.vehicle.value')}
          value={draft.insuredValue}
          inputMode="numeric"
          onChange={(event) => update('insuredValue', event.target.value)}
          hint={t('coverage.quote.vehicle.valueHint')}
          error={error('insuredValue')}
          required
        />
        <SelectField
          label={t('coverage.quote.vehicle.currency')}
          options={currencies}
          value={draft.currency}
          onChange={(event) => update('currency', event.target.value as InsuranceQuoteDraft['currency'])}
        />
      </div>
    </div>
  );
}

function DriverStep({ draft, update, error }: StepProps) {
  const { t } = useTranslation();
  const idTypes = useEnumOptions(HOLDER_ID_TYPES, 'coverage.holderIdType');
  const provinces = useEnumOptions(CR_PROVINCES, 'province');
  return (
    <div className="m-quote__fields">
      <p className="m-field__hint">{t('coverage.quote.driver.intro')}</p>
      <TextField
        label={t('coverage.quote.driver.name')}
        value={draft.name}
        maxLength={160}
        autoComplete="name"
        onChange={(event) => update('name', event.target.value)}
        error={error('name')}
        required
      />
      <div className="m-quote__row">
        <SelectField
          label={t('coverage.quote.driver.idType')}
          options={idTypes}
          value={draft.idType}
          onChange={(event) => update('idType', event.target.value as InsuranceQuoteDraft['idType'])}
        />
        <TextField
          label={t('coverage.quote.driver.idNumber')}
          value={draft.idNumber}
          inputMode="numeric"
          maxLength={20}
          autoComplete="off"
          onChange={(event) => update('idNumber', event.target.value)}
          hint={t('coverage.quote.driver.idHint')}
          error={error('idNumber')}
          required
        />
      </div>
      <div className="m-quote__row">
        <TextField
          label={t('coverage.quote.driver.birthDate')}
          type="date"
          value={draft.birthDate}
          autoComplete="bday"
          onChange={(event) => update('birthDate', event.target.value)}
          error={error('birthDate')}
          required
        />
        <SelectField
          label={t('coverage.quote.driver.province')}
          options={provinces}
          placeholder="—"
          value={draft.province}
          onChange={(event) => update('province', event.target.value as InsuranceQuoteDraft['province'])}
          error={error('province')}
          required
        />
      </div>
      <TextField
        label={t('coverage.quote.driver.phone')}
        type="tel"
        value={draft.phone}
        autoComplete="tel"
        maxLength={20}
        onChange={(event) => update('phone', event.target.value)}
        error={error('phone')}
        required
      />
      <TextField
        label={t('coverage.quote.driver.email')}
        type="email"
        value={draft.email}
        autoComplete="email"
        maxLength={160}
        onChange={(event) => update('email', event.target.value)}
        error={error('email')}
        required
      />
    </div>
  );
}

function CoveragesStep({ draft, update, error }: StepProps) {
  const { t } = useTranslation();
  const deductibles = useEnumOptions(DEDUCTIBLE_PREFERENCES, 'coverage.deductiblePreference');
  const toggle = (coverage: InsuranceCoverage, checked: boolean) =>
    update(
      'coverages',
      checked ? INSURANCE_COVERAGES.filter((item) => item === coverage || draft.coverages.includes(item)) : draft.coverages.filter((item) => item !== coverage),
    );
  return (
    <div className="m-quote__fields">
      <fieldset className="m-quote__coverages">
        <legend>{t('coverage.quote.coverages.intro')}</legend>
        {INSURANCE_COVERAGES.map((coverage) => (
          <CheckboxField
            key={coverage}
            label={
              <>
                <strong>{t('coverage.insuranceCoverage.' + coverage)}</strong>
                <span className="m-field__hint"> · {t('coverage.insuranceCoverageHint.' + coverage)}</span>
              </>
            }
            checked={draft.coverages.includes(coverage)}
            onChange={(event) => toggle(coverage, event.target.checked)}
          />
        ))}
        {error('coverages') ? (
          <p className="m-field__error" role="alert">
            {error('coverages')}
          </p>
        ) : null}
      </fieldset>
      <SelectField
        label={t('coverage.quote.coverages.deductible')}
        options={deductibles}
        value={draft.deductible}
        hint={t('coverage.quote.coverages.deductibleHint')}
        onChange={(event) => update('deductible', event.target.value as InsuranceQuoteDraft['deductible'])}
      />
    </div>
  );
}

/** Resultado en el flujo: consultando, «le avisamos», opciones o la eleccion. */
function QuoteOutcome({ quote, slow }: { quote: InsuranceQuote; slow: boolean }) {
  const { t } = useTranslation();
  if (quote.status === 'QUOTING') {
    return slow ? <Alert tone="info">{t('coverage.quote.slow')}</Alert> : (
      <div role="status" aria-live="polite">
        <Loading />
        <p>{t('coverage.quote.quoting')}</p>
      </div>
    );
  }
  if (quote.status === 'FAILED') return null;
  return <QuoteResult quote={quote} />;
}

/**
 * Opciones por aseguradora con prima anual y mensual, coberturas, deducible, vigencia y condiciones, y «Elegir esta
 * opción». Se usa en el flujo y en «Mis respaldos».
 */
export function QuoteResult({ quote }: { quote: InsuranceQuote }) {
  const { t } = useTranslation();
  const choose = useChooseInsuranceQuoteOption();
  const vehicle = [quote.vehicle.brand, quote.vehicle.model, quote.vehicle.year].filter(Boolean).join(' ');
  const chosen = quote.options.find((option) => option.chosen) ?? null;
  return (
    <section className="m-quote__result" aria-label={t('coverage.quote.resultCode', { code: quote.code })}>
      <p className="m-quote__code">
        {t('coverage.quote.resultCode', { code: quote.code })}{' '}
        <Badge tone={insuranceQuoteTone(quote.status)}>{t('coverage.quoteStatus.' + quote.status)}</Badge>{' '}
        {quoteHasPolicy(quote) ? <Badge tone="success">{t('coverage.quote.policyInForce')}</Badge> : null}
      </p>
      {chosen ? (
        <Alert tone="info" title={t('coverage.quote.chosenTitle', { insurer: chosen.insurer })}>
          {quote.formalization
            ? t('coverage.quote.chosenBody', { advisor: quote.advisorName, code: quote.formalization.requestCode })
            : t('coverage.quote.chosenNoRequest', { advisor: quote.advisorName })}
        </Alert>
      ) : (
        <h3 className="m-quote__title">{t('coverage.quote.resultTitle', { vehicle })}</h3>
      )}
      <ul className="m-quote__options">
        {quote.options.map((option) => (
          <OptionCard
            key={option.id}
            quote={quote}
            option={option}
            busy={choose.isPending}
            onChoose={() => choose.mutate({ quoteId: quote.id, optionId: option.id })}
          />
        ))}
      </ul>
      <ErrorAlert error={choose.error} />
      <p className="m-quote__legal">{t('coverage.quote.notPolicy', { advisor: quote.advisorName })}</p>
      <p className="m-field__hint">
        {t('coverage.quote.advisedBy', { advisor: quote.advisorName })}
        {quote.advisorLicense ? ' · ' + t('coverage.quote.license', { license: quote.advisorLicense }) : ''} ·{' '}
        {t('coverage.quote.quotedBy', { platform: quote.platformName })}
      </p>
    </section>
  );
}

function OptionCard({
  quote,
  option,
  busy,
  onChoose,
}: {
  quote: InsuranceQuote;
  option: InsuranceQuoteOption;
  busy: boolean;
  onChoose: () => void;
}) {
  const { t } = useTranslation();
  const format = useFormat(option.currency);
  const choosable = isQuoteOptionChoosable(quote, option, new Date());
  return (
    <li className={'m-quote-option' + (option.chosen ? ' m-quote-option--chosen' : '')}>
      <div className="m-quote-option__head">
        <strong>{option.insurer}</strong>
        {option.chosen ? <Badge tone="info">{t('coverage.quote.chosenBadge')}</Badge> : null}
        {!option.chosen && quote.status === 'EXPIRED' ? <Badge tone="neutral">{t('coverage.quote.expiredOption')}</Badge> : null}
      </div>
      {option.product ? <p className="m-field__hint">{option.product}</p> : null}
      <p className="m-quote-option__price">{t('coverage.quote.annual', { price: format.price(option.annualPremium, option.currency) })}</p>
      <p className="m-quote-option__monthly">{t('coverage.quote.monthly', { price: format.price(option.monthlyPremium, option.currency) })}</p>
      <p>{t('coverage.quote.includes', { list: option.coverages.map((item) => t('coverage.insuranceCoverage.' + item)).join(', ') })}</p>
      <p>{t('coverage.quote.deductibleValue', { value: option.deductible })}</p>
      <p className="m-field__hint">{t('coverage.quote.validUntil', { date: format.date(option.validUntil) })}</p>
      {option.conditions ? (
        <details>
          <summary>{t('coverage.quote.conditions')}</summary>
          <p>{option.conditions}</p>
        </details>
      ) : null}
      {choosable ? (
        <Button onClick={onChoose} loading={busy}>
          {t('coverage.quote.choose')}
        </Button>
      ) : null}
    </li>
  );
}

/**
 * Botón principal del seguro: «Cotizar seguro en línea» y, como respaldo, «Prefiero que me contacten» con la
 * corredora. Con el cotizador apagado solo queda el contacto.
 */
export function InsuranceQuoteActions({
  origin,
  target,
  variant = 'primary',
  renderContact,
}: {
  origin: CoverageRequestOrigin;
  target: InsuranceQuoteTarget;
  variant?: 'primary' | 'secondary';
  /** El dialogo de contacto con la corredora (respaldo). */
  renderContact: (props: { open: boolean; onClose: () => void }) => JSX.Element | null;
}) {
  const { t } = useTranslation();
  const settings = useCoverageSettings();
  const [quoting, setQuoting] = useState(false);
  const [contact, setContact] = useState(false);
  const quote = settings.data?.insuranceQuote;
  const broker = settings.data?.insuranceBroker;
  const quoteOn = Boolean(quote?.available);
  const brokerOn = Boolean(broker?.available);
  if (!quoteOn && !brokerOn) return null;
  return (
    <>
      {quoteOn ? (
        <Button variant={variant} onClick={() => setQuoting(true)}>
          {t('coverage.quote.cta')}
        </Button>
      ) : null}
      {brokerOn ? (
        quoteOn ? (
          <Button variant="link" onClick={() => setContact(true)}>
            {t('coverage.quote.contactInstead')}
          </Button>
        ) : (
          <Button variant={variant} onClick={() => setContact(true)}>
            {t('coverage.broker.cta', { broker: broker?.name ?? '' })}
          </Button>
        )
      ) : null}
      {quoting ? (
        <InsuranceQuoteDialog
          origin={origin}
          target={target}
          open
          onClose={() => setQuoting(false)}
          onContactInstead={brokerOn ? () => setContact(true) : undefined}
        />
      ) : null}
      {contact ? renderContact({ open: true, onClose: () => setContact(false) }) : null}
    </>
  );
}
