import { useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  CREDIT_COMPARE_SORTS,
  compareCreditOptions,
  type CreditCompareSort,
  type CreditSimulationOption,
} from '@motoria/api';
import { Badge, CapacityBadge, SelectField, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';

/**
 * Comparativa de financiamientos (add-estudio-crediticio): todas las lineas de credito lado a lado con la misma prima
 * y el mismo plazo, en la moneda del anuncio, ordenables y con la menor cuota y el menor costo total marcados.
 */
export function CreditComparison({
  options,
  listingCurrency,
  exchangeRate,
}: {
  options: CreditSimulationOption[];
  listingCurrency: string;
  exchangeRate: number;
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [sort, setSort] = useState<CreditCompareSort>('monthlyPayment');
  const rows = useMemo(
    () => compareCreditOptions(options, listingCurrency, exchangeRate, sort),
    [options, listingCurrency, exchangeRate, sort],
  );
  if (options.length < 2) return null;
  const money = (amount: number, converted: boolean) =>
    (converted ? '≈ ' : '') + format.price(amount, listingCurrency);
  const hasCapacity = rows.some((row) => row.option.capacity);

  return (
    <section className="m-credit-compare" aria-labelledby="credit-compare-title">
      <div className="m-credit-compare__header">
        <div>
          <h2 id="credit-compare-title" className="m-credit__section-title">
            {t('credit.compare.title')}
          </h2>
          <p className="m-text-muted">{t('credit.compare.subtitle', { currency: listingCurrency })}</p>
        </div>
        <SelectField
          label={t('credit.compare.sortBy')}
          value={sort}
          onChange={(event) => setSort(event.target.value as CreditCompareSort)}
          options={CREDIT_COMPARE_SORTS.map((value) => ({ value, label: t('credit.compare.sort.' + value) }))}
        />
      </div>
      <div className="m-table-wrap">
        <table className="m-table m-credit-compare__table">
          <caption className="m-visually-hidden">{t('credit.compare.title')}</caption>
          <thead>
            <tr>
              <th scope="col">{t('credit.compare.bank')}</th>
              <th scope="col">{t('credit.compare.rate')}</th>
              <th scope="col">{t('credit.option.monthlyPayment')}</th>
              <th scope="col">{t('credit.option.originationFee')}</th>
              <th scope="col">{t('credit.option.totalInterest')}</th>
              <th scope="col">{t('credit.compare.creditCost')}</th>
              <th scope="col">{t('credit.option.totalPaid')}</th>
              <th scope="col">{t('credit.compare.conditions')}</th>
              {hasCapacity ? <th scope="col">{t('credit.compare.capacity')}</th> : null}
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr key={row.option.productId} className={row.eligible ? undefined : 'm-credit-compare__row--muted'}>
                <th scope="row">
                  <strong>{row.option.bankName}</strong>
                  <br />
                  <span className="m-text-muted">
                    {row.option.productName} · {row.option.currency}
                  </span>
                </th>
                <td>
                  {format.rate(row.option.annualRate)}
                  <br />
                  <span className="m-text-muted">{t('credit.rateType.' + row.option.rateType)}</span>
                </td>
                <td>
                  <strong>{money(row.monthlyPayment, row.converted)}</strong>
                  {row.lowestPayment ? (
                    <>
                      <br />
                      <Badge tone="success">{t('credit.compare.lowestPayment')}</Badge>
                    </>
                  ) : null}
                </td>
                <td>{money(row.originationFee, row.converted)}</td>
                <td>{money(row.totalInterest, row.converted)}</td>
                <td>
                  <strong>{money(row.creditCost, row.converted)}</strong>
                  {row.lowestCost ? (
                    <>
                      <br />
                      <Badge tone="success">{t('credit.compare.lowestCost')}</Badge>
                    </>
                  ) : null}
                </td>
                <td>{money(row.totalPaid, row.converted)}</td>
                <td>
                  {row.eligible ? (
                    <Badge tone="success">{t('credit.compare.meets')}</Badge>
                  ) : (
                    <Badge tone="warning">{t('credit.compare.doesNotMeet')}</Badge>
                  )}
                </td>
                {hasCapacity ? (
                  <td>
                    <CapacityBadge result={row.option.capacity?.result} />
                  </td>
                ) : null}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p className="m-field__hint">{t('credit.compare.note')}</p>
    </section>
  );
}
