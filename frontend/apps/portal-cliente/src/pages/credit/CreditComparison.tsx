import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import {
  costBarPct,
  offerFlags,
  type ComparisonOffer,
  type ComparisonSuggestion,
  type CreditComparison as Comparison,
} from '@motoria/api';
import { useFormat } from '@motoria/ui';
import { appConfig } from '../../config';

// Comparador de credito (add-comparador-credito): tarjetas por producto, etiquetas y detalle con la tabla resumida.

/** Colores de las iniciales del banco: siempre el mismo para el mismo banco, sin significado de rango. */
const LOGO_COLORS = ['#2F5D8A', '#1F7A4D', '#7A3E65', '#9A7B2F', '#3E5C76', '#5B4B8A', '#8A4B3E', '#2E6F6A'];

export function bankInitials(name: string | null | undefined): string {
  const words = (name ?? '')
    .replace(/\(.*?\)/g, '')
    .split(/\s+/)
    .filter((word) => word.length > 0 && word[0] === word[0].toUpperCase() && /\p{L}/u.test(word[0]));
  const letters = words.length > 1 ? words[0][0] + words[1][0] : (words[0] ?? '?').slice(0, 2);
  return letters.toUpperCase();
}

function logoColor(id: string): string {
  let hash = 0;
  for (const char of id) hash = (hash * 31 + char.charCodeAt(0)) >>> 0;
  return LOGO_COLORS[hash % LOGO_COLORS.length];
}

export function BankLogo({ offer }: { offer: Pick<ComparisonOffer, 'bankId' | 'bankName'> }) {
  return (
    <span className="m-cmp-logo" style={{ background: logoColor(offer.bankId) }} aria-hidden="true">
      {bankInitials(offer.bankName)}
    </span>
  );
}

/** «9,25 % fija 3 años», «10,50 % variable» o «11,75 % fija». */
export function useRateText() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  return (offer: ComparisonOffer) => {
    const rate = format.rate(offer.annualRate);
    if (offer.rateType === 'VARIABLE') return t('creditCompare.facts.rateVariable', { rate });
    if (offer.fixedRateYears) return t('creditCompare.facts.rateFixedYears', { rate, count: offer.fixedRateYears });
    return t('creditCompare.facts.rateFixed', { rate });
  };
}

/** Lo que pasa con la tasa despues: referencia + margen, o «Todo el plazo». */
export function useAfterText() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  return (offer: ComparisonOffer) => {
    if (offer.referenceRate && offer.referenceMargin !== null) {
      return t('creditCompare.facts.referenceValue', {
        reference: t('creditCompare.reference.' + offer.referenceRate),
        margin: format.rate(offer.referenceMargin),
      });
    }
    return offer.rateType === 'VARIABLE' ? t('creditCompare.facts.noReference') : t('creditCompare.facts.wholeTerm');
  };
}

function useFlagText() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  return (offer: ComparisonOffer, flag: ReturnType<typeof offerFlags>[number]) => {
    const values = flag.values ?? {};
    const money = (value: unknown) => format.price(Number(value), offer.currency);
    return t('creditCompare.flag.' + flag.key, {
      ...values,
      pct: values.pct !== undefined ? format.rate(Number(values.pct)) : undefined,
      amount: values.amount !== undefined ? money(values.amount) : undefined,
      minAmount: values.minAmount !== undefined ? money(values.minAmount) : undefined,
      maxAmount: values.maxAmount !== undefined ? money(values.maxAmount) : undefined,
      currencyName: t('creditCompare.currencyName.' + offer.currency),
      count: flag.key === 'penaltyYears' ? Number(values.years) : undefined,
    });
  };
}

/** Texto del arreglo sugerido: «Subir prima a 30 %», «Plazo de 60 meses»… y lo que cambia para recalcular. */
export function useFixText() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  return (offer: ComparisonOffer, suggestion: ComparisonSuggestion, comparison: Comparison) => {
    const pct = format.rate(suggestion.downPaymentPct);
    const downChanged = Math.round(suggestion.downPaymentPct) !== Math.round(comparison.downPaymentPct);
    const termChanged = suggestion.termMonths !== comparison.termMonths;
    const currencyChanged = suggestion.currency !== comparison.currency;
    const currencyName = t('creditCompare.currencyName.' + suggestion.currency);
    let title: string;
    let what: string;
    if (currencyChanged) {
      title = t('creditCompare.fix.title.currency', { currencyName });
      what = t('creditCompare.fix.whatCurrency', { currencyName });
    } else if (downChanged && termChanged) {
      title = t('creditCompare.fix.title.combined');
      what = t('creditCompare.fix.whatBoth', { pct, count: suggestion.termMonths });
    } else if (termChanged) {
      title = t('creditCompare.fix.title.term', { count: suggestion.termMonths });
      what = t('creditCompare.fix.whatTerm', { count: suggestion.termMonths });
    } else {
      title = t(
        suggestion.downPaymentPct < comparison.downPaymentPct
          ? 'creditCompare.fix.title.downPaymentLower'
          : 'creditCompare.fix.title.downPayment',
        { pct },
      );
      what = t('creditCompare.fix.whatPct', { pct });
    }
    return {
      title,
      payment: t('creditCompare.fix.payment', {
        what,
        amount: format.price(suggestion.monthlyPayment, offer.currency),
      }),
      action: t('creditCompare.fix.recalculate', { what }),
    };
  };
}

export interface OfferCardProps {
  offer: ComparisonOffer;
  comparison: Comparison;
  onDetail: () => void;
  onRecalculate: (suggestion: ComparisonSuggestion) => void;
}

export function OfferCard({ offer, comparison, onDetail, onRecalculate }: OfferCardProps) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const rateText = useRateText();
  const afterText = useAfterText();
  const flagText = useFlagText();
  const fixText = useFixText();
  const flags = offerFlags(offer);
  const price = (value: number) => format.price(value, offer.currency);
  const titleId = 'm-cmp-offer-' + offer.productId;
  const fix = !offer.qualifies && offer.suggestion ? fixText(offer, offer.suggestion, comparison) : null;
  const bar = costBarPct(offer, comparison.offers);
  const afterLabel =
    offer.rateType === 'VARIABLE' ? t('creditCompare.facts.reference') : t('creditCompare.facts.after');

  return (
    <li
      className={[
        'm-cmp-offer',
        offer.lowestTotalCost ? 'm-cmp-offer--best' : '',
        offer.qualifies ? '' : 'm-cmp-offer--no',
      ]
        .filter(Boolean)
        .join(' ')}
      aria-labelledby={titleId}
    >
      {offer.lowestTotalCost ? <span className="m-cmp-offer__tag">{t('creditCompare.bestTag')}</span> : null}
      <div className="m-cmp-offer__bank">
        <BankLogo offer={offer} />
        <div>
          <h3 id={titleId} className="m-cmp-offer__name">
            {offer.bankName}
          </h3>
          <span className="m-cmp-offer__product">{offer.productName}</span>
        </div>
      </div>
      <div className="m-cmp-offer__body">
        <dl className="m-cmp-facts">
          <div>
            <dt>{t('creditCompare.facts.rate')}</dt>
            <dd>{rateText(offer)}</dd>
          </div>
          <div>
            <dt>{afterLabel}</dt>
            <dd>{afterText(offer)}</dd>
          </div>
          <div>
            <dt>{t('creditCompare.facts.minDown')}</dt>
            <dd>{format.rate(offer.minDownPaymentPct)}</dd>
          </div>
          <div>
            <dt>{t('creditCompare.facts.fee')}</dt>
            <dd>{offer.originationFeePct > 0 ? format.rate(offer.originationFeePct) : t('creditCompare.facts.noFee')}</dd>
          </div>
        </dl>
        <ul className="m-cmp-flags">
          {flags.map((flag) => (
            <li key={flag.key} className={'m-cmp-flag m-cmp-flag--' + flag.tone}>
              {flag.tone === 'ok' ? (
                <span aria-hidden="true" className="m-cmp-flag__check">
                  ✓
                </span>
              ) : null}
              {flagText(offer, flag)}
            </li>
          ))}
        </ul>
      </div>
      <div className="m-cmp-offer__pay">
        {offer.qualifies ? (
          <>
            <p className="m-cmp-offer__payment">
              {price(offer.monthlyPayment)} <small>{t('creditCompare.pay.perMonth')}</small>
            </p>
            <div
              className="m-cmp-bar"
              role="img"
              aria-label={t('creditCompare.pay.totalCost', { amount: price(offer.totalCost) })}
            >
              <i style={{ width: bar + '%' }} />
            </div>
            <p className="m-cmp-offer__total">{t('creditCompare.pay.totalCost', { amount: price(offer.totalCost) })}</p>
            <button type="button" className="m-cmp-btn" aria-haspopup="dialog" onClick={onDetail}>
              {t('creditCompare.pay.detail')}
            </button>
          </>
        ) : (
          <>
            {fix ? (
              <>
                <p className="m-cmp-offer__fix">{fix.title}</p>
                <p className="m-cmp-offer__total">{fix.payment}</p>
                <button
                  type="button"
                  className="m-cmp-btn m-cmp-btn--ghost"
                  onClick={() => offer.suggestion && onRecalculate(offer.suggestion)}
                >
                  {fix.action}
                </button>
              </>
            ) : (
              <p className="m-cmp-offer__fix">{t('creditCompare.fix.none')}</p>
            )}
            <button type="button" className="m-cmp-link" aria-haspopup="dialog" onClick={onDetail}>
              {t('creditCompare.pay.detailOnly')}
            </button>
          </>
        )}
      </div>
    </li>
  );
}

/** Una fila «etiqueta: valor» del detalle. */
function Row({ label, children, strong }: { label: ReactNode; children: ReactNode; strong?: boolean }) {
  return (
    <div className={'m-dl__row' + (strong ? ' m-cmp-detail__total' : '')}>
      <dt>{label}</dt>
      <dd>{children}</dd>
    </div>
  );
}

/** Detalle de un producto: costo total desglosado, traspaso, condiciones y tabla de amortizacion por año. */
export function OfferDetail({ offer, comparison }: { offer: ComparisonOffer; comparison: Comparison }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const rateText = useRateText();
  const afterText = useAfterText();
  const price = (value: number | null | undefined) => format.price(value ?? 0, offer.currency);
  const crc = (value: number) => format.price(value, 'CRC');
  const fixedYears = offer.laterRate !== null && offer.fixedRateYears ? offer.fixedRateYears : null;
  const transfer = comparison.transfer;
  const reference = offer.referenceRate ? t('creditCompare.reference.' + offer.referenceRate) : '';
  const downPct = offer.price > 0 ? (offer.downPayment * 100) / offer.price : 0;
  const amounts =
    offer.minAmount !== null && offer.maxAmount !== null
      ? t('creditCompare.detail.amountsRange', { min: price(offer.minAmount), max: price(offer.maxAmount) })
      : offer.minAmount !== null
        ? t('creditCompare.detail.amountsFrom', { min: price(offer.minAmount) })
        : offer.maxAmount !== null
          ? t('creditCompare.detail.amountsUpTo', { max: price(offer.maxAmount) })
          : null;

  return (
    <div className="m-cmp-detail">
      <div className="m-cmp-detail__head">
        <div>
          <p className="m-cmp-detail__label">{fixedYears ? t('creditCompare.detail.paymentInitial', { count: fixedYears }) : t('creditCompare.detail.payment')}</p>
          <p className="m-cmp-detail__payment">
            {price(offer.monthlyPayment)} <small>{t('creditCompare.pay.perMonth')}</small>
          </p>
        </div>
        {offer.laterMonthlyPayment !== null ? (
          <div>
            <p className="m-cmp-detail__label">{t('creditCompare.detail.paymentLater')}</p>
            <p className="m-cmp-detail__payment m-cmp-detail__payment--later">
              ≈ {price(offer.laterMonthlyPayment)} <small>{t('creditCompare.pay.perMonth')}</small>
            </p>
          </div>
        ) : null}
      </div>
      {offer.laterRate !== null && offer.referenceMargin !== null ? (
        <p className="m-cmp-detail__note">
          {offer.referenceValue !== null
            ? t('creditCompare.detail.laterNote', {
                reference,
                margin: format.rate(offer.referenceMargin),
                rate: format.rate(offer.laterRate),
                value: format.rate(offer.referenceValue),
              })
            : t('creditCompare.detail.laterNoValue', { margin: format.rate(offer.referenceMargin) })}
        </p>
      ) : null}
      {offer.rateType === 'VARIABLE' ? <p className="m-cmp-detail__note">{t('creditCompare.detail.variableNote')}</p> : null}

      <div className="m-cmp-detail__cols">
        <section aria-labelledby="m-cmp-detail-cost">
          <h3 id="m-cmp-detail-cost" className="m-cmp-detail__title">
            {t('creditCompare.detail.breakdown')}
          </h3>
          <dl className="m-dl">
            <Row label={t('creditCompare.detail.downPayment', { pct: format.rate(Math.round(downPct * 100) / 100) })}>
              {price(offer.downPayment)}
            </Row>
            <Row label={t('creditCompare.detail.loanAmount')}>{price(offer.loanAmount)}</Row>
            <Row label={t('creditCompare.detail.installments', { count: offer.termMonths })}>
              {price(offer.installmentsTotal)}
            </Row>
            <Row label={t('creditCompare.detail.interest')}>{price(offer.totalInterest)}</Row>
            <Row label={t('creditCompare.detail.fee', { pct: format.rate(offer.originationFeePct) })}>
              {price(offer.originationFee)}
            </Row>
            {offer.transferIncluded ? (
              <Row label={t('creditCompare.detail.transferIncluded')}>{t('creditCompare.detail.transferIncludedValue')}</Row>
            ) : (
              <Row label={t('creditCompare.detail.transfer')}>{price(offer.transferAdded)}</Row>
            )}
            {offer.purchaseOption > 0 ? (
              <Row label={t('creditCompare.detail.purchaseOption', { pct: format.rate(offer.purchaseOptionPct) })}>
                {price(offer.purchaseOption)}
              </Row>
            ) : null}
            <Row label={t('creditCompare.detail.total')} strong>
              {price(offer.totalCost)}
            </Row>
          </dl>
          {!offer.transferIncluded && transfer ? (
            <details className="m-cmp-transfer">
              <summary>{t('creditCompare.detail.transferTitle')}</summary>
              <dl className="m-dl">
                <Row label={t('creditCompare.detail.transferBase')}>{crc(transfer.base)}</Row>
                <Row label={t('creditCompare.detail.notaryFees')}>{crc(transfer.notaryFees)}</Row>
                <Row label={t('creditCompare.detail.notaryVat')}>{crc(transfer.notaryVat)}</Row>
                <Row label={t('creditCompare.detail.transferTax')}>{crc(transfer.transferTax)}</Row>
                <Row label={t('creditCompare.detail.registryAndStamps')}>{crc(transfer.registryAndStamps)}</Row>
                <Row label={t('creditCompare.detail.transferTotal')} strong>
                  {crc(transfer.total)}
                </Row>
              </dl>
              <p className="m-field__hint">{t('creditCompare.detail.transferNote')}</p>
            </details>
          ) : null}
        </section>

        <section aria-labelledby="m-cmp-detail-conditions">
          <h3 id="m-cmp-detail-conditions" className="m-cmp-detail__title">
            {t('creditCompare.detail.conditionsTitle')}
          </h3>
          <dl className="m-dl">
            <Row label={t('creditCompare.detail.kind')}>{t('credit.productKind.' + offer.kind)}</Row>
            <Row label={t('creditCompare.detail.rate')}>{rateText(offer)}</Row>
            <Row label={t('creditCompare.detail.after')}>{afterText(offer)}</Row>
            <Row label={t('creditCompare.detail.minDown')}>{format.rate(offer.minDownPaymentPct)}</Row>
            <Row label={t('creditCompare.detail.term')}>
              {t('creditCompare.detail.termRange', { min: offer.minTermMonths, max: offer.maxTermMonths })}
            </Row>
            {amounts ? <Row label={t('creditCompare.detail.amounts')}>{amounts}</Row> : null}
            {offer.maxVehicleAgeYears !== null ? (
              <Row label={t('creditCompare.detail.maxAge')}>
                {t('creditCompare.detail.maxAgeValue', { years: offer.maxVehicleAgeYears })}
              </Row>
            ) : null}
            {offer.minEmploymentMonths ? (
              <Row label={t('creditCompare.detail.employment')}>
                {t('creditCompare.detail.employmentValue', { months: offer.minEmploymentMonths })}
              </Row>
            ) : null}
            {offer.insurance ? (
              <Row label={t('creditCompare.detail.insurance')}>{t('creditCompare.flag.insurance.' + offer.insurance)}</Row>
            ) : null}
            {offer.prepaymentPenaltyPct !== null ? (
              <Row label={t('creditCompare.detail.penalty')}>
                {offer.prepaymentPenaltyPct > 0
                  ? offer.prepaymentPenaltyYears
                    ? t('creditCompare.detail.penaltyYearsValue', {
                        pct: format.rate(offer.prepaymentPenaltyPct),
                        years: offer.prepaymentPenaltyYears,
                      })
                    : t('creditCompare.detail.penaltyValue', { pct: format.rate(offer.prepaymentPenaltyPct) })
                  : t('creditCompare.detail.noPenalty')}
              </Row>
            ) : null}
            {offer.kind === 'LEASING' && offer.purchaseOptionPct !== null ? (
              <Row label={t('creditCompare.detail.purchaseOptionLabel')}>{format.rate(offer.purchaseOptionPct)}</Row>
            ) : null}
            {offer.notes ? <Row label={t('creditCompare.detail.notes')}>{offer.notes}</Row> : null}
          </dl>
          <p className="m-field__hint">
            {t('creditCompare.detail.updated', { date: format.date(offer.conditionsUpdatedAt) })}
            {offer.validUntil ? ' · ' + t('creditCompare.detail.validUntil', { date: format.date(offer.validUntil) }) : null}
          </p>
        </section>
      </div>

      <section aria-labelledby="m-cmp-detail-schedule">
        <h3 id="m-cmp-detail-schedule" className="m-cmp-detail__title">
          {t('creditCompare.detail.scheduleTitle')}
        </h3>
        <div className="m-table-wrap m-credit-schedule">
          <table className="m-table">
            <thead>
              <tr>
                <th scope="col">{t('creditCompare.detail.year')}</th>
                <th scope="col">{t('creditCompare.detail.yearRate')}</th>
                <th scope="col">{t('creditCompare.detail.yearPayment')}</th>
                <th scope="col">{t('creditCompare.detail.yearPaid')}</th>
                <th scope="col">{t('creditCompare.detail.yearInterest')}</th>
                <th scope="col">{t('creditCompare.detail.yearPrincipal')}</th>
                <th scope="col">{t('creditCompare.detail.yearBalance')}</th>
              </tr>
            </thead>
            <tbody>
              {offer.years.map((year) => (
                <tr key={year.year}>
                  <th scope="row">{year.year}</th>
                  <td>
                    {format.rate(year.annualRate)}
                    {year.estimated ? <span className="m-cmp-estimated"> · {t('creditCompare.detail.estimated')}</span> : null}
                  </td>
                  <td>{price(year.monthlyPayment)}</td>
                  <td>{price(year.paid)}</td>
                  <td>{price(year.interest)}</td>
                  <td>{price(year.principal)}</td>
                  <td>{price(year.balance)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <p className="m-field__hint">{t('creditCompare.detail.scheduleNote')}</p>
      </section>
    </div>
  );
}
