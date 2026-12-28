import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  cheapestOption,
  insuranceQuoteTone,
  quoteHasPolicy,
  quotesForPlate,
  useMyInsuranceQuotes,
  type InsuranceQuote,
} from '@motoria/api';
import { Badge, Card, ErrorAlert, useFormat } from '@motoria/ui';
import { QuoteResult } from './InsuranceQuoteFlow';
import './coverage.css';

/** Una linea de cotizacion: estado, carro, opciones (desde la mas barata), eleccion y vencimiento. */
function QuoteSummary({ quote }: { quote: InsuranceQuote }) {
  const { t } = useTranslation();
  const format = useFormat(quote.vehicle.currency ?? 'CRC');
  const cheapest = cheapestOption(quote);
  const chosen = quote.options.find((option) => option.chosen);
  const vehicle = [quote.vehicle.brand, quote.vehicle.model, quote.vehicle.year].filter(Boolean).join(' ');
  return (
    <>
      <div className="m-coverage-item__head">
        <strong>
          {quote.code} · {vehicle || quote.vehicle.plate}
        </strong>
        <span>
          <Badge tone={insuranceQuoteTone(quote.status)}>{t('coverage.quoteStatus.' + quote.status)}</Badge>{' '}
          {quoteHasPolicy(quote) ? <Badge tone="success">{t('coverage.quote.policyInForce')}</Badge> : null}
        </span>
      </div>
      <p className="m-field__hint">
        {t('coverage.myQuotes.requested', { date: format.date(quote.requestedAt) })}
        {quote.validUntil && (quote.status === 'QUOTED' || quote.status === 'QUOTING')
          ? ' · ' + t('coverage.myQuotes.validUntil', { date: format.date(quote.validUntil) })
          : ''}
      </p>
      {cheapest && quote.status === 'QUOTED' ? (
        <p>
          {t('coverage.myQuotes.options', {
            count: quote.options.length,
            price: format.price(cheapest.annualPremium, cheapest.currency),
          })}
        </p>
      ) : null}
      {chosen ? <p>{t('coverage.myQuotes.chosen', { insurer: chosen.insurer })}</p> : null}
      {quote.formalization ? (
        <p className="m-field__hint">
          {t('coverage.myQuotes.formalizing', { advisor: quote.advisorName, code: quote.formalization.requestCode })}
        </p>
      ) : null}
      {quote.status === 'QUOTING' ? <p className="m-field__hint">{t('coverage.quote.slow')}</p> : null}
      {quote.status === 'FAILED' && quote.failureReason ? <p className="m-field__hint">{quote.failureReason}</p> : null}
    </>
  );
}

/** «Mis respaldos»: mis cotizaciones con estado, opciones y vencimiento; se puede elegir una opción desde aquí. */
export function MyInsuranceQuotesCard() {
  const { t } = useTranslation();
  const quotes = useMyInsuranceQuotes();
  const list = quotes.data ?? [];
  if (!quotes.error && list.length === 0) return null;
  return (
    <Card title={t('coverage.myQuotes.title')}>
      <ErrorAlert error={quotes.error} />
      <ul className="m-coverage-list">
        {list.map((quote) => (
          <li key={quote.id} id={'cotizacion-' + quote.id} className="m-coverage-item">
            <QuoteSummary quote={quote} />
            {quote.options.length > 0 ? (
              <details open={quote.status === 'QUOTED'}>
                <summary>{t('coverage.myQuotes.view')}</summary>
                <QuoteResult quote={quote} />
              </details>
            ) : null}
          </li>
        ))}
      </ul>
    </Card>
  );
}

/** «Mi Garaje»: las cotizaciones de este carro (por placa), con enlace a «Mis respaldos». */
export function GarageQuotes({ plate }: { plate: string }) {
  const { t } = useTranslation();
  const quotes = useMyInsuranceQuotes();
  const list = quotesForPlate(quotes.data ?? [], plate).slice(0, 3);
  if (list.length === 0) return null;
  return (
    <section className="m-garage-quotes" aria-label={t('coverage.myQuotes.garageTitle')}>
      <h3 className="m-garage-quotes__title">{t('coverage.myQuotes.garageTitle')}</h3>
      <ul className="m-coverage-list">
        {list.map((quote) => (
          <li key={quote.id} className="m-coverage-item">
            <QuoteSummary quote={quote} />
            <Link to={'/mis-respaldos#cotizacion-' + quote.id}>{t('coverage.myQuotes.view')}</Link>
          </li>
        ))}
      </ul>
    </section>
  );
}
