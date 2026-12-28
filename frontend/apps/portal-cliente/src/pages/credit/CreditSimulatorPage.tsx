import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  COMPARE_DOWN_MAX,
  COMPARE_DOWN_SHORTCUTS,
  COMPARE_TERM_SHORTCUTS,
  COMPARISON_SORTS,
  creditErrorFixPath,
  parseAmount,
  readComparisonState,
  toCurrency,
  useCreateCreditApplication,
  useCreditComparison,
  useListing,
  writeComparisonState,
  type ComparisonOffer,
  type ComparisonState,
  type ComparisonSuggestion,
  type CreditComparison,
  type CreditComparisonRequest,
  type ListingDetail,
  type LoanCurrency,
  sortPhotosForGallery,
  useProfile,
} from '@motoria/api';
import {
  Button,
  CapacityBadge,
  Dialog,
  ErrorAlert,
  Loading,
  errorCode,
  useFormat,
  useSignIn,
} from '@motoria/ui';
import { appConfig } from '../../config';
import { OfferCard, OfferDetail } from './CreditComparison';
import { AFFORDABILITY_ANCHOR, AffordabilitySection } from './AffordabilitySection';
import { comparatorBudget } from './comparatorBudget';
import './credit.css';
import './credit-compare.css';

/** Espera antes de recalcular mientras la persona mueve la prima o escribe el precio. */
const COMPARE_DEBOUNCE_MS = 350;

const FIX_LABEL: Record<string, string> = {
  '/consents': 'credit.apply.fixConsent',
  '/identity': 'credit.apply.fixIdentity',
  '/credit/profile': 'credit.apply.fixProfile',
};

type StepState = 'done' | 'current' | 'next';

/**
 * Estado de los pasos visibles del financiamiento, derivado de los datos reales: la simulación es el paso actual
 * hasta que existe un resultado de la comparación (hace falta el precio); solo entonces queda lista y «Comparar
 * bancos» pasa a ser el actual. Así, quien entra sin precio no ve un paso «listo» que nunca hizo.
 */
export function financingSteps(
  comparison: Pick<CreditComparison, 'hasProfile'> | undefined,
  signedIn: boolean,
): { key: string; to?: string; state: StepState }[] {
  const simulated = comparison !== undefined;
  return [
    { key: 'simulation', state: simulated ? 'done' : 'current' },
    { key: 'compare', state: simulated ? 'current' : 'next' },
    { key: 'profile', to: '/credit/profile', state: comparison?.hasProfile ? 'done' : 'next' },
    { key: 'application', to: signedIn ? '/credit/applications' : undefined, state: 'next' },
    { key: 'answer', to: signedIn ? '/credit/applications' : undefined, state: 'next' },
  ];
}

function Steps({ comparison, signedIn }: { comparison: CreditComparison | undefined; signedIn: boolean }) {
  const { t } = useTranslation();
  const steps = financingSteps(comparison, signedIn);
  return (
    <nav className="m-cmp-steps" aria-label={t('creditCompare.steps.label')}>
      <ol>
        {steps.map((step, index) => {
          const label = t('creditCompare.steps.' + step.key);
          const marker = step.state === 'done' ? '✓' : String(index + 1);
          const content = (
            <>
              <span className="m-cmp-steps__dot" aria-hidden="true">
                {marker}
              </span>
              <span className="m-cmp-steps__text">{label}</span>
              {step.state !== 'next' ? (
                <span className="m-visually-hidden"> ({t('creditCompare.steps.' + (step.state === 'done' ? 'done' : 'current'))})</span>
              ) : null}
            </>
          );
          return (
            <li key={step.key} className={'m-cmp-steps__step m-cmp-steps__step--' + step.state} aria-current={step.state === 'current' ? 'step' : undefined}>
              {step.to && step.state !== 'current' ? <Link to={step.to}>{content}</Link> : content}
            </li>
          );
        })}
      </ol>
    </nav>
  );
}

function CarSummary({ listing }: { listing: ListingDetail }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const name = [listing.brand, listing.model, listing.modelYear].filter(Boolean).join(' ') || listing.title || t('listing.untitled');
  const photo = sortPhotosForGallery(listing.photos).find((item) => item.publicUrl)?.publicUrl;
  const details = [
    listing.mileage !== null ? t('creditCompare.car.km', { km: format.number(listing.mileage) }) : null,
    listing.trustSeal?.status === 'ACTIVE' ? t('creditCompare.car.seal') : null,
    listing.province ? t('province.' + listing.province) : null,
  ].filter(Boolean);
  return (
    <div className="m-cmp-car">
      {photo ? <img src={photo} alt="" /> : <span className="m-cmp-car__placeholder" aria-hidden="true" />}
      <div>
        <Link to={'/listings/' + encodeURIComponent(listing.id)} className="m-cmp-car__name">
          {name}
        </Link>
        <span>{details.join(' · ')}</span>
      </div>
    </div>
  );
}

function Summary({ comparison, className }: { comparison: CreditComparison; className?: string }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const money = (value: number) => format.price(value, comparison.currency);
  return (
    <div className={['m-cmp-summary', className].filter(Boolean).join(' ')} aria-live="polite">
      {comparison.lowestMonthlyPayment !== null ? (
        <>
          <p className="m-cmp-summary__label">{t('creditCompare.summary.lowestFrom')}</p>
          <p className="m-cmp-summary__big">
            {money(comparison.lowestMonthlyPayment)} <small>{t('creditCompare.summary.perMonth')}</small>
          </p>
        </>
      ) : (
        <p className="m-cmp-summary__none">{t('creditCompare.summary.noneQualifies')}</p>
      )}
      <dl>
        <div>
          <dt>{t('creditCompare.summary.loanAmount')}</dt>
          <dd>{money(comparison.loanAmount)}</dd>
        </div>
        <div>
          <dt>{t('creditCompare.summary.qualifying')}</dt>
          <dd>
            {t('creditCompare.summary.qualifyingValue', {
              count: comparison.qualifyingCount,
              total: comparison.offerCount,
            })}
          </dd>
        </div>
        <div>
          <dt>{t('creditCompare.summary.transferIncluded')}</dt>
          <dd>{t('creditCompare.summary.transferIncludedValue', { count: comparison.transferIncludedCount })}</dd>
        </div>
      </dl>
    </div>
  );
}

/** Grupo de botones excluyentes (atajos de prima, plazo, moneda y orden). */
function Chips<T extends string | number>({
  label,
  options,
  value,
  render,
  onChange,
}: {
  label: string;
  options: readonly T[];
  value: T;
  render: (option: T) => string;
  onChange: (option: T) => void;
}) {
  return (
    <div className="m-cmp-chips" role="group" aria-label={label}>
      {options.map((option) => (
        <button
          key={String(option)}
          type="button"
          className={'m-cmp-chip' + (option === value ? ' m-cmp-chip--on' : '')}
          aria-pressed={option === value}
          onClick={() => onChange(option)}
        >
          {render(option)}
        </button>
      ))}
    </div>
  );
}

/** Confirmacion de la solicitud a UN banco: el comprador eligio este producto (add-comparador-credito). */
/** Marca de un requisito de la solicitud: cumplido o pendiente, con texto para lectores de pantalla. */
function RequirementMark({ done }: { done: boolean }) {
  const { t } = useTranslation();
  return (
    <span className={done ? 'm-cmp-req m-cmp-req--done' : 'm-cmp-req'}>
      <span aria-hidden="true">{done ? '✓ ' : '• '}</span>
      <span className="m-visually-hidden">{t(done ? 'credit.apply.requirementDone' : 'credit.apply.requirementPending')}: </span>
    </span>
  );
}

function ApplyDialog({
  offer,
  comparison,
  hiddenPrice,
  onClose,
}: {
  offer: ComparisonOffer;
  comparison: CreditComparison;
  /** «Precio a consultar»: el precio lo escribio el comprador y viaja con la solicitud. */
  hiddenPrice: boolean;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const navigate = useNavigate();
  const create = useCreateCreditApplication();
  const fixPath = create.error ? creditErrorFixPath(errorCode(create.error)) : null;
  const bank = offer.bankName;
  const profile = useProfile();
  const identityDone = profile.data ? profile.data.identityLevel !== 'LEVEL_1' : null;
  return (
    <Dialog
      open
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
              comparison.listingId &&
              comparison.listingDownPayment !== null &&
              create.mutate(
                {
                  listingId: comparison.listingId,
                  productId: offer.productId,
                  downPayment: comparison.listingDownPayment,
                  termMonths: comparison.termMonths,
                  price:
                    hiddenPrice && comparison.listingCurrency
                      ? Math.round(
                          toCurrency(comparison.price, comparison.currency, comparison.listingCurrency, comparison.exchangeRate),
                        )
                      : null,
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
      <p>
        <strong>
          {t('credit.apply.conditions', {
            downPayment: format.price(comparison.downPayment, comparison.currency),
            count: comparison.termMonths,
          })}
        </strong>
      </p>
      <ul>
        <li>{t('credit.apply.shareProfile')}</li>
        <li>{t('credit.apply.shareContact')}</li>
        <li>{t('credit.apply.shareSimulation')}</li>
      </ul>
      {/* Los requisitos van antes del botón: antes solo aparecían como error después de confirmar. */}
      <section className="m-cmp-requirements" aria-labelledby="m-cmp-requirements">
        <h3 id="m-cmp-requirements" className="m-cmp-detail__title">
          {t('credit.apply.requirementsTitle')}
        </h3>
        <ul>
          <li>
            {identityDone === null ? null : <RequirementMark done={identityDone} />}
            {t('credit.apply.requireIdentity')}{' '}
            {identityDone ? null : <Link to="/identity">{t('credit.apply.fixIdentity')}</Link>}
          </li>
          <li>
            <RequirementMark done={comparison.hasProfile} />
            {t('credit.apply.requireProfile')}{' '}
            {comparison.hasProfile ? null : <Link to="/credit/profile">{t('credit.apply.fixProfile')}</Link>}
          </li>
          <li>
            {t('credit.apply.requireConsent')} <Link to="/consents">{t('credit.apply.fixConsent')}</Link>
          </li>
        </ul>
      </section>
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

function DetailDialog({
  offer,
  comparison,
  current,
  signedIn,
  hiddenPrice,
  onClose,
}: {
  offer: ComparisonOffer;
  comparison: CreditComparison;
  /** Los resultados corresponden a los valores del formulario: se puede solicitar. */
  current: boolean;
  signedIn: boolean;
  /** «Precio a consultar»: el comprador escribio el precio acordado. */
  hiddenPrice: boolean;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const signIn = useSignIn();
  const format = useFormat(appConfig.currency);
  const [applying, setApplying] = useState(false);
  const canApply = offer.qualifies && current && signedIn && comparison.listingId !== null;
  let blocked: string | null = null;
  if (!offer.qualifies) blocked = t('creditCompare.detail.applyNotQualifies');
  else if (comparison.listingId === null) blocked = t('creditCompare.detail.applyNeedsCar');
  else if (!signedIn) blocked = t('creditCompare.detail.applySignIn');
  return (
    <>
      <Dialog
        open={!applying}
        size="wide"
        title={t('creditCompare.detail.title', { bank: offer.bankName, product: offer.productName })}
        onClose={onClose}
        footer={
          <>
            <Button variant="secondary" onClick={onClose}>
              {t('creditCompare.detail.close')}
            </Button>
            {canApply ? (
              <Button aria-haspopup="dialog" onClick={() => setApplying(true)}>
                {t('creditCompare.detail.apply', { bank: offer.bankName })}
              </Button>
            ) : null}
            {!signedIn && offer.qualifies && comparison.listingId !== null ? (
              <Button onClick={signIn}>{t('creditCompare.profilePrompt.signIn')}</Button>
            ) : null}
          </>
        }
      >
        <OfferDetail offer={offer} comparison={comparison} />
        {offer.capacity ? (
          <section className="m-cmp-detail__capacity" aria-labelledby="m-cmp-capacity">
            <h3 id="m-cmp-capacity" className="m-cmp-detail__title">
              {t('creditCompare.detail.capacityTitle')}
            </h3>
            <p>
              <CapacityBadge result={offer.capacity.result} />{' '}
              {t('credit.option.capacityRatio', {
                ratio: format.rate(offer.capacity.debtRatioPct),
                max: format.rate(offer.capacity.maxDebtRatioPct),
              })}
            </p>
          </section>
        ) : null}
        {canApply ? <p className="m-field__hint">{t('creditCompare.detail.applyOnce', { bank: offer.bankName })}</p> : null}
        {blocked ? <p className="m-cmp-detail__blocked">{blocked}</p> : null}
        {offer.qualifies && comparison.listingId === null ? (
          <p>
            <Link className="m-btn m-btn--secondary" to="/search">
              {t('creditCompare.car.choose')}
            </Link>
          </p>
        ) : null}
      </Dialog>
      {applying ? <ApplyDialog
          offer={offer}
          comparison={comparison}
          hiddenPrice={hiddenPrice}
          onClose={() => setApplying(false)}
        /> : null}
    </>
  );
}

/**
 * Comparador de credito (add-comparador-credito): las condiciones que publica cada banco en Motoria aplicadas al mismo
 * precio, prima, plazo y moneda. Desde la ficha (/listings/:id/financing) trae el carro; en /financiamiento se escribe
 * el precio. Todo el estado vive en la URL. Ningun banco paga por su posicion.
 */
export function CreditSimulatorPage() {
  const { id: routeId } = useParams();
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const format = useFormat(appConfig.currency);
  const [params, setParams] = useSearchParams();
  const listingId = routeId ?? params.get('anuncio') ?? undefined;
  const listing = useListing(listingId);
  const listingCurrency: LoanCurrency = listing.data?.currency === 'USD' ? 'USD' : 'CRC';
  const state = useMemo(() => readComparisonState(params, listingCurrency), [params, listingCurrency]);
  const signedIn = auth.isAuthenticated;

  // Valores en edicion (slider y precio): se llevan a la URL con una pausa corta.
  const [downDraft, setDownDraft] = useState<number | null>(null);
  const [priceText, setPriceText] = useState<string | null>(null);
  const downPct = downDraft ?? state.downPct;
  const priceValue = priceText === null ? state.price : parseAmount(priceText);

  const update = (patch: Partial<ComparisonState>, replace = true) => {
    const next = writeComparisonState({ ...state, ...patch }, listingCurrency);
    const anuncio = params.get('anuncio');
    if (anuncio) next.set('anuncio', anuncio);
    setParams(next, { replace });
  };

  useEffect(() => {
    if (downDraft === null && priceText === null) return undefined;
    const timer = window.setTimeout(() => {
      const patch: Partial<ComparisonState> = {};
      if (downDraft !== null) patch.downPct = downDraft;
      if (priceText !== null && priceValue !== null && priceValue > 0) patch.price = priceValue;
      update(patch);
      setDownDraft(null);
      if (priceValue !== null && priceValue > 0) setPriceText(null);
    }, COMPARE_DEBOUNCE_MS);
    return () => window.clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [downDraft, priceText]);

  const request = useMemo<CreditComparisonRequest | null>(() => {
    if (listingId) {
      if (!listing.data) return null;
      // «Precio a consultar»: el precio no es publico; el comprador escribe el acordado con el vendedor.
      if (listing.data.price == null) {
        if (!state.price) return null;
        return {
          listingId,
          price: state.price,
          currency: state.currency,
          downPaymentPct: state.downPct,
          termMonths: state.term,
          sort: state.sort,
        };
      }
      return { listingId, currency: state.currency, downPaymentPct: state.downPct, termMonths: state.term, sort: state.sort };
    }
    if (!state.price) return null;
    return { price: state.price, currency: state.currency, downPaymentPct: state.downPct, termMonths: state.term, sort: state.sort };
  }, [listingId, listing.data, state.currency, state.downPct, state.term, state.sort, state.price]);

  const comparison = useCreditComparison(auth.isLoading ? null : request, signedIn);
  const data = comparison.data;
  const current =
    data !== undefined &&
    !comparison.isPlaceholderData &&
    downDraft === null &&
    priceText === null &&
    Math.round(data.downPaymentPct) === Math.round(state.downPct) &&
    data.termMonths === state.term &&
    data.currency === state.currency;
  const detailOffer = data?.offers.find((offer) => offer.productId === state.product) ?? null;

  useEffect(() => {
    const title = t('creditCompare.metaTitle');
    document.title = title + ' · Motoria';
  }, [t]);

  if (listingId && listing.isLoading) return <Loading />;
  if (listingId && (listing.error || !listing.data)) {
    return (
      <>
        <ErrorAlert error={listing.error} />
        <Link to="/search">{t('listing.backToSearch')}</Link>
      </>
    );
  }

  const currency = state.currency;
  const hiddenPrice = Boolean(listing.data && listing.data.price == null);
  const money = (value: number) => format.price(value, currency);
  const price = data?.price ?? priceValue ?? null;
  const downAmount = price !== null ? Math.round((price * downPct) / 100) : null;
  const qualifying = data?.offers.filter((offer) => offer.qualifies) ?? [];
  const others = data?.offers.filter((offer) => !offer.qualifies) ?? [];
  const recalculate = (suggestion: ComparisonSuggestion) =>
    update(
      {
        downPct: Math.min(COMPARE_DOWN_MAX, Math.max(0, Math.round(suggestion.downPaymentPct))),
        term: suggestion.termMonths,
        currency: suggestion.currency,
        product: null,
      },
      false,
    );
  const disclaimer = data?.conditionsUpdatedAt
    ? t('creditCompare.disclaimer', { date: format.date(data.conditionsUpdatedAt) })
    : t('creditCompare.disclaimerNoDate');
  const termOptions = (COMPARE_TERM_SHORTCUTS as readonly number[]).includes(state.term)
    ? COMPARE_TERM_SHORTCUTS
    : [...COMPARE_TERM_SHORTCUTS, state.term].sort((a, b) => a - b);

  return (
    <article className="m-cmp">
      <Steps comparison={data} signedIn={signedIn} />
      {data ? <Summary comparison={data} className="m-cmp-summary--mobile" /> : null}
      <div className="m-cmp__grid">
        <aside className="m-cmp-panel" aria-label={t('creditCompare.steps.simulation')}>
          {listing.data ? (
            <CarSummary listing={listing.data} />
          ) : (
            <p className="m-cmp-panel__nocar">
              {t('creditCompare.car.noCar')} <Link to="/search">{t('creditCompare.car.choose')}</Link>
              <a className="m-cmp-panel__afford" href={'#' + AFFORDABILITY_ANCHOR}>
                {t('affordability.anchor')}
              </a>
            </p>
          )}
          {listing.data && !hiddenPrice ? (
            <p className="m-cmp-label">
              <span>{t('creditCompare.form.price')}</span>
              <strong>{price !== null ? money(price) : ''}</strong>
            </p>
          ) : (
            <label className="m-cmp-label m-cmp-label--input">
              <span>{t('creditCompare.form.price')}</span>
              <input
                className="m-cmp-price"
                inputMode="numeric"
                autoComplete="off"
                aria-label={t('creditCompare.form.priceInput', { currency })}
                aria-invalid={priceText !== null && !(priceValue !== null && priceValue > 0) ? true : undefined}
                value={priceText ?? (state.price !== null ? format.number(state.price) : '')}
                placeholder={currency === 'USD' ? '$' : '₡'}
                onChange={(event) => setPriceText(event.target.value)}
              />
              {hiddenPrice ? <small className="m-field__hint">{t('creditCompare.form.priceOnRequestHint')}</small> : null}
            </label>
          )}
          <p className="m-cmp-label">
            <span id="m-cmp-down-label">{t('creditCompare.form.downPayment')}</span>
            <strong>
              {t('creditCompare.form.downPaymentValue', {
                pct: format.rate(downPct),
                amount: downAmount !== null ? money(downAmount) : '',
              })}
            </strong>
          </p>
          <input
            type="range"
            className="m-cmp-slider"
            min={0}
            max={COMPARE_DOWN_MAX}
            step={1}
            value={downPct}
            aria-label={t('creditCompare.form.downPaymentSlider')}
            aria-valuetext={format.rate(downPct)}
            style={{ ['--m-cmp-fill' as string]: (downPct / COMPARE_DOWN_MAX) * 100 + '%' }}
            onChange={(event) => setDownDraft(Number(event.target.value))}
          />
          <Chips
            label={t('creditCompare.form.downPaymentShortcuts')}
            options={COMPARE_DOWN_SHORTCUTS}
            value={downPct}
            render={(value) => format.rate(value)}
            onChange={(value) => {
              setDownDraft(null);
              update({ downPct: value });
            }}
          />
          <p className="m-cmp-label">
            <span>{t('creditCompare.form.term')}</span>
            <strong>{t('creditCompare.form.termValue', { count: state.term })}</strong>
          </p>
          <Chips
            label={t('creditCompare.form.termShortcuts')}
            options={termOptions}
            value={state.term}
            render={(value) => String(value)}
            onChange={(value) => update({ term: value })}
          />
          <p className="m-cmp-label">
            <span>{t('creditCompare.form.currency')}</span>
          </p>
          <Chips
            label={t('creditCompare.form.currency')}
            options={['CRC', 'USD'] as const}
            value={currency}
            render={(value) => t('creditCompare.form.' + value)}
            onChange={(value) => {
              setPriceText(null);
              const converted =
                state.price !== null && value !== currency
                  ? Math.round(toCurrency(state.price, currency, value, data?.exchangeRate ?? 0))
                  : state.price;
              update({ currency: value, price: converted });
            }}
          />
          {data ? <Summary comparison={data} className="m-cmp-summary--desktop" /> : null}
          <p className="m-cmp-note">{disclaimer}</p>
        </aside>

        <section className="m-cmp-results" aria-labelledby="m-cmp-title" aria-busy={comparison.isFetching || undefined}>
          <header className="m-cmp-top">
            <div>
              <h1 id="m-cmp-title">{t('creditCompare.title')}</h1>
              <p>{t('creditCompare.subtitle.' + state.sort)}</p>
            </div>
            <Chips
              label={t('creditCompare.sortLabel')}
              options={COMPARISON_SORTS}
              value={state.sort}
              render={(value) => t('creditCompare.sort.' + value)}
              onChange={(value) => update({ sort: value })}
            />
          </header>
          {!request && (!listingId || hiddenPrice) ? <p className="m-cmp-empty">{t('creditCompare.priceNeeded')}</p> : null}
          <ErrorAlert error={comparison.error} />
          {comparison.isLoading ? <Loading label={t('creditCompare.updating')} /> : null}
          {data && data.savings > 0 ? (
            <div className="m-cmp-save">
              <span className="m-cmp-save__icon" aria-hidden="true">
                {currency === 'USD' ? '$' : '₡'}
              </span>
              <div>
                <strong>{t('creditCompare.savings.title', { amount: money(data.savings) })}</strong>
                <span>{t('creditCompare.savings.body')}</span>
              </div>
            </div>
          ) : null}
          {data && data.offers.length === 0 ? <p className="m-cmp-empty">{t('creditCompare.empty')}</p> : null}
          {data ? (
            <ul className={'m-cmp-offers' + (current ? '' : ' m-cmp-offers--stale')}>
              {qualifying.map((offer) => (
                <OfferCard
                  key={offer.productId}
                  offer={offer}
                  comparison={data}
                  onDetail={() => update({ product: offer.productId }, false)}
                  onRecalculate={recalculate}
                />
              ))}
            </ul>
          ) : null}
          {others.length > 0 && data ? (
            <>
              <h2 className="m-cmp-subtitle">{t('creditCompare.notQualifyingTitle')}</h2>
              <ul className="m-cmp-offers">
                {others.map((offer) => (
                  <OfferCard
                    key={offer.productId}
                    offer={offer}
                    comparison={data}
                    onDetail={() => update({ product: offer.productId }, false)}
                    onRecalculate={recalculate}
                  />
                ))}
              </ul>
            </>
          ) : null}
          {data && !data.hasProfile ? (
            <div className="m-cmp-profile">
              <div>
                <strong>{t('creditCompare.profilePrompt.title')}</strong>
                <p>{signedIn ? t('creditCompare.profilePrompt.noProfile') : t('creditCompare.profilePrompt.signedOut')}</p>
              </div>
              {signedIn ? (
                <Link className="m-btn m-btn--secondary" to="/credit/profile">
                  {t('creditCompare.profilePrompt.profile')}
                </Link>
              ) : (
                <Button variant="secondary" onClick={signIn}>
                  {t('creditCompare.profilePrompt.signIn')}
                </Button>
              )}
            </div>
          ) : null}
          <p className="m-cmp-neutral">{t('creditCompare.neutral')}</p>
        </section>
      </div>
      {/* add-que-carro-me-alcanza: sin carro elegido, el camino inverso: del presupuesto a los carros. */}
      {listingId ? null : (
        <AffordabilitySection
          signedIn={signedIn}
          authLoading={auth.isLoading}
          comparator={comparatorBudget(
            { currency: state.currency, price: state.price, downPct: state.downPct, termMonths: state.term },
            // Solo las ofertas de la comparación vigente: no las de un resultado anterior que se sigue mostrando.
            current && data ? data.offers : [],
            data?.exchangeRate ?? 0,
          )}
        />
      )}
      {detailOffer && data ? (
        <DetailDialog
          key={detailOffer.productId}
          offer={detailOffer}
          comparison={data}
          current={current}
          signedIn={signedIn}
          hiddenPrice={hiddenPrice}
          onClose={() => update({ product: null }, false)}
        />
      ) : null}
    </article>
  );
}
