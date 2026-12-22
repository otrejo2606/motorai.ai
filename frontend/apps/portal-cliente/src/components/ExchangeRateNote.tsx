import { useTranslation } from 'react-i18next';
import { fxEquivalent, useCurrentExchangeRate, type CurrentExchangeRate } from '@motoria/api';
import { useFormat } from '@motoria/ui';
import { appConfig } from '../config';
import './exchange-rate-note.css';

/**
 * Equivalente del precio con el tipo de cambio diario (add-tipo-cambio-bccr). Precio en dólares: colones de hoy y cuánto
 * cambió ese monto frente a hace 30 días SOLO por el tipo de cambio (aparte de una rebaja del vendedor, que muestra
 * «Bajó de precio»). Precio en colones: dólares de hoy, sin frase de fluctuación. Siempre con la fecha y la fuente; la
 * fuente DEMO se presenta como tipo de cambio de ejemplo, nunca como del BCCR.
 */
export function ExchangeRateNoteView({
  price,
  currency,
  rate,
}: {
  price: number | null | undefined;
  currency: string | null | undefined;
  rate: CurrentExchangeRate | null | undefined;
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const equivalent = fxEquivalent(price, currency, rate);
  if (!equivalent || !rate) return null;
  const amount = format.price(equivalent.amount, equivalent.currency);
  const change = equivalent.change30;
  const changeText =
    change === null
      ? null
      : Math.abs(change) < 1
        ? t('exchangeRate.listing.same30')
        : t(change < 0 ? 'exchangeRate.listing.less30' : 'exchangeRate.listing.more30', {
            amount: format.price(Math.abs(change), 'CRC'),
          });
  const side = t('exchangeRate.side.' + (rate.side ?? 'SELL'));
  const date = format.date(rate.date);
  const source =
    rate.source === 'DEMO'
      ? t('exchangeRate.listing.sourceDemo', { date })
      : rate.source === 'MANUAL'
        ? t('exchangeRate.listing.sourceManual', { date, side })
        : t('exchangeRate.listing.sourceBccr', { date, side });
  return (
    <p className="m-fx-note">
      <span className="m-fx-note__amount">
        {t(equivalent.currency === 'CRC' ? 'exchangeRate.listing.equivalentCrc' : 'exchangeRate.listing.equivalentUsd', {
          amount,
        })}
      </span>
      {changeText ? (
        <>
          <span aria-hidden="true"> · </span>
          <span className="m-fx-note__change">{changeText}</span>
        </>
      ) : null}{' '}
      <small className="m-fx-note__source">
        {source} {t('exchangeRate.listing.approximate')}
      </small>
    </p>
  );
}

export function ExchangeRateNote({ price, currency }: { price: number | null | undefined; currency: string | null | undefined }) {
  const rate = useCurrentExchangeRate();
  if (price == null || (currency !== 'USD' && currency !== 'CRC')) return null;
  return <ExchangeRateNoteView price={price} currency={currency} rate={rate.data} />;
}
