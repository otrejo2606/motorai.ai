import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  AFFORDABLE_FETCH_SIZE,
  affordabilityRequestReady,
  affordableListings,
  estimatedMonthlyPayment,
  parseAmount,
  useAffordability,
  useListings,
  type Affordability,
  type AffordabilityRequest,
  type LoanCurrency,
} from '@motoria/api';
import { Button, ErrorAlert, Loading, useFormat, useSignIn } from '@motoria/ui';
import { appConfig } from '../../config';
import type { ComparatorBudget } from './comparatorBudget';
import { ListingCard } from '../../components/ListingCard';
import { emptySearch, serializeSearch, toQuery } from '../search/searchState';
import { readSavedBudget, saveBudget } from './savedBudget';
import './affordability.css';

/** Ancla de la sección en /financiamiento («Vea qué carro le alcanza»). */
export const AFFORDABILITY_ANCHOR = 'que-me-alcanza';

/** Espera antes de consultar mientras la persona escribe, la misma del comparador. */
const AFFORDABILITY_DEBOUNCE_MS = 350;

/**
 * Búsqueda de los carros del presupuesto: desde el más barato hasta el tope, en la moneda del presupuesto, y solo de los
 * años que el banco elegido financia por antigüedad (`minModelYear`, null sin límite).
 */
export function affordableSearch(currency: LoanCurrency, maxPrice: number, minModelYear: number | null) {
  return { ...emptySearch(currency), maxPrice, yearFrom: minModelYear, sort: 'PRICE_ASC' as const };
}

function AffordableCars({ result, maxPrice }: { result: Affordability; maxPrice: number }) {
  const { t } = useTranslation();
  const format = useFormat(result.currency);
  // `?? null`: una respuesta sin el campo (versión anterior del backend) se trata como sin límite.
  const minModelYear = result.minModelYear ?? null;
  const state = useMemo(
    () => affordableSearch(result.currency, maxPrice, minModelYear),
    [result.currency, maxPrice, minModelYear],
  );
  const query = useMemo(() => toQuery(state, AFFORDABLE_FETCH_SIZE), [state]);
  const listings = useListings(query);
  const items = affordableListings(listings.data?.items ?? []);
  const href = '/search?' + serializeSearch(state, appConfig.currency).toString();
  return (
    <section className="m-afford-cars" aria-labelledby="m-afford-cars-title" aria-busy={listings.isFetching || undefined}>
      <div className="m-afford-cars__header">
        <h3 id="m-afford-cars-title">{t('affordability.cars.title')}</h3>
        {minModelYear !== null ? (
          <p className="m-afford-cars__years">
            {t('affordability.cars.fromYear', { year: minModelYear, count: result.termMonths })}
          </p>
        ) : null}
        <Link className="m-afford-cars__more" to={href}>
          {t('affordability.cars.seeAll')} <span aria-hidden="true">→</span>
        </Link>
      </div>
      {listings.isLoading ? <Loading /> : null}
      <ErrorAlert error={listings.error} />
      {listings.data && items.length === 0 ? <p className="m-cmp-empty">{t('affordability.cars.empty')}</p> : null}
      {items.length > 0 ? (
        <ul className="m-afford-cars__list">
          {items.map((listing) => {
            const payment = estimatedMonthlyPayment(listing, result);
            return (
              <li key={listing.id} className="m-afford-cars__item">
                <ListingCard listing={listing} />
                {payment === null ? null : (
                  <p className="m-afford-cars__payment">
                    {payment > 0
                      ? t('affordability.cars.payment', { amount: format.price(payment, result.currency) })
                      : t('affordability.cars.covered')}
                  </p>
                )}
              </li>
            );
          })}
        </ul>
      ) : null}
    </section>
  );
}

/**
 * «¿Qué carro me alcanza?» (add-que-carro-me-alcanza), en /financiamiento sin carro elegido. No vuelve a pedir lo que
 * el comparador de arriba ya tiene: la prima, el plazo y la moneda salen de él, y la cuota es la de su mejor oferta.
 * Con sesión y perfil financiero manda la capacidad del perfil. La persona solo escribe una cuota si quiere probar
 * otra, o si no hay ni perfil ni precio en el comparador. Los carros salen solos, del más barato hasta el tope.
 */
export function AffordabilitySection({
  signedIn,
  authLoading,
  comparator,
}: {
  signedIn: boolean;
  authLoading: boolean;
  comparator: ComparatorBudget;
}) {
  const { t } = useTranslation();
  const signIn = useSignIn();
  const currency = comparator.currency;
  const format = useFormat(currency);
  const money = (value: number) => format.price(value, currency);

  const [saved] = useState(() => {
    const budget = readSavedBudget();
    return budget && budget.currency === currency ? budget : null;
  });
  const [paymentText, setPaymentText] = useState(saved?.monthlyPayment ? String(saved.monthlyPayment) : '');
  // Con sesión: «Escribir otra cuota» reemplaza la capacidad del perfil.
  const [typing, setTyping] = useState(Boolean(saved?.monthlyPayment));
  // Con sesión y sin perfil (la respuesta lo dice): la cuota es la del comparador o la escrita.
  const [profileMissing, setProfileMissing] = useState(false);

  const typedPayment = paymentText.trim() === '' ? null : parseAmount(paymentText);
  const wantsTyped = !signedIn || typing || profileMissing;
  // Sin cuota escrita vale la de la mejor oferta del comparador.
  const usingSuggested = wantsTyped && paymentText.trim() === '' && comparator.suggestedPayment !== null;
  const payment = typedPayment ?? (paymentText.trim() === '' ? comparator.suggestedPayment : null);
  const draft: AffordabilityRequest = {
    currency,
    downPayment: comparator.downPayment,
    termMonths: comparator.termMonths,
    monthlyPayment: wantsTyped ? (payment ?? 0) : null,
  };
  const ready = affordabilityRequestReady(draft, signedIn);
  const draftKey = JSON.stringify(draft);

  const [request, setRequest] = useState<AffordabilityRequest | null>(null);
  useEffect(() => {
    const next = ready ? draft : null;
    const timer = window.setTimeout(() => setRequest(next), AFFORDABILITY_DEBOUNCE_MS);
    return () => window.clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [draftKey, ready]);

  const query = useAffordability(authLoading ? null : request, signedIn);
  const data = request ? query.data : undefined;
  const stale = data !== undefined && (query.isPlaceholderData || JSON.stringify(request) !== draftKey);

  useEffect(() => {
    if (data && data.signedIn) setProfileMissing(!data.hasProfile);
  }, [data]);

  useEffect(() => {
    if (!data || typeof data.maxPrice !== 'number' || data.maxPrice <= 0) return;
    saveBudget({
      currency: data.currency,
      maxPrice: Math.floor(data.maxPrice),
      downPayment: data.downPayment,
      termMonths: data.termMonths,
      // Solo se recuerda la cuota que la persona escribió, no la que vino del comparador.
      monthlyPayment: data.basis === 'PAYMENT' && typedPayment !== null ? data.maxMonthlyPayment : null,
    });
  }, [data, typedPayment]);

  const symbol = currency === 'USD' ? '$' : '₡';
  const maxPrice = data && data.maxPrice !== null && data.maxPrice > 0 ? data.maxPrice : null;

  return (
    <section id={AFFORDABILITY_ANCHOR} className="m-afford" aria-labelledby="m-afford-title" tabIndex={-1}>
      <header className="m-afford__header">
        <h2 id="m-afford-title">{t('affordability.title')}</h2>
        <p>{t('affordability.subtitle')}</p>
      </header>
      <div className="m-afford__form">
        {wantsTyped ? (
          <label className="m-cmp-label m-cmp-label--input">
            <span>{t('affordability.form.monthlyPayment')}</span>
            <input
              className="m-cmp-price"
              inputMode="numeric"
              autoComplete="off"
              aria-label={t('affordability.form.monthlyPaymentInput', { currency })}
              aria-invalid={paymentText.trim() !== '' && !(typedPayment !== null && typedPayment > 0) ? true : undefined}
              value={paymentText}
              placeholder={
                comparator.suggestedPayment !== null ? format.number(Math.round(comparator.suggestedPayment)) : symbol
              }
              onChange={(event) => setPaymentText(event.target.value)}
            />
          </label>
        ) : null}
        {usingSuggested && comparator.suggestedPayment !== null ? (
          <p className="m-afford__profile">
            {t('affordability.form.suggested', { amount: money(comparator.suggestedPayment) })}
          </p>
        ) : null}
        <p className="m-afford__profile">
          {t('affordability.form.fromComparator', {
            down: money(comparator.downPayment),
            count: comparator.termMonths,
          })}
        </p>
        {!wantsTyped && data?.basis === 'PROFILE' && data.maxMonthlyPayment !== null ? (
          <p className="m-afford__profile">
            {t('affordability.profile.using', { amount: money(data.maxMonthlyPayment) })}{' '}
            <button type="button" className="m-afford__link" onClick={() => setTyping(true)}>
              {t('affordability.profile.typeOther')}
            </button>
          </p>
        ) : null}
        {signedIn && typing && !profileMissing ? (
          <p className="m-afford__profile">
            <button type="button" className="m-afford__link" onClick={() => setTyping(false)}>
              {t('affordability.profile.useProfile')}
            </button>
          </p>
        ) : null}
      </div>

      {!signedIn ? (
        <div className="m-cmp-profile">
          <p>{t('affordability.profile.signedOut')}</p>
          <Button variant="secondary" onClick={signIn}>
            {t('affordability.profile.signIn')}
          </Button>
        </div>
      ) : profileMissing ? (
        <div className="m-cmp-profile">
          <p>{t('affordability.profile.noProfile')}</p>
          <Link className="m-btn m-btn--secondary" to="/credit/profile">
            {t('affordability.profile.complete')}
          </Link>
        </div>
      ) : null}

      <ErrorAlert error={request ? query.error : null} />
      {request && query.isLoading ? <Loading label={t('affordability.updating')} /> : null}
      {!data && wantsTyped && !(payment !== null && payment > 0) ? (
        <p className="m-cmp-empty">{t('affordability.result.needPayment')}</p>
      ) : null}

      {data && data.basis !== 'NONE' ? (
        <div className={'m-afford__result' + (stale ? ' m-afford__result--stale' : '')} aria-live="polite">
          {maxPrice !== null && data.loanAmount !== null && data.monthlyPayment !== null ? (
            <>
              <p className="m-afford__big">{t('affordability.result.upTo', { amount: money(maxPrice) })}</p>
              <p>
                {t('affordability.result.detail', {
                  down: money(data.downPayment),
                  loan: money(data.loanAmount),
                  count: data.termMonths,
                  payment: money(data.monthlyPayment),
                })}
              </p>
              {data.bankName && data.productName && data.annualRate !== null ? (
                <p>
                  {t('affordability.result.product', {
                    product: data.productName,
                    bank: data.bankName,
                    rate: format.rate(data.annualRate),
                  })}
                </p>
              ) : null}
            </>
          ) : (
            <p>{t('affordability.result.none')}</p>
          )}
        </div>
      ) : null}

      {data && maxPrice !== null ? <AffordableCars result={data} maxPrice={maxPrice} /> : null}
      <p className="m-cmp-note">{t('affordability.disclaimer')}</p>
    </section>
  );
}
