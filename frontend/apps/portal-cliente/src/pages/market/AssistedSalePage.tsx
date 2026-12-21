import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  assistedSaleCommission,
  safeCheckoutUrl,
  saleForListing,
  useAssistedSaleTerms,
  useCancelMyAssistedSale,
  useListing,
  useMyAssistedSales,
  useRequestAssistedSale,
  type AssistedSale,
  type AssistedSaleRate,
  type AssistedSaleTerms,
} from '@motoria/api';
import { Alert, Badge, Button, Card, CheckboxField, ErrorAlert, Loading, PageTitle, TextField, useFormat } from '@motoria/ui';
import './market.css';

/** Montos con centavos cuando los hay (USD 100,01), a diferencia de format.price que redondea. */
function useMoney() {
  const { i18n } = useTranslation();
  const locale = i18n.language === 'en' ? 'en-US' : 'es-CR';
  return {
    money: (value: number, currency: string) =>
      new Intl.NumberFormat(locale, {
        style: 'currency',
        currency,
        minimumFractionDigits: Number.isInteger(value) ? 0 : 2,
        maximumFractionDigits: 2,
      }).format(value),
    percent: (rate: number) => new Intl.NumberFormat(locale, { maximumFractionDigits: 2 }).format(rate * 100),
  };
}

/**
 * Calculadora de la comision (add-plan-maestro-comercial D6): las condiciones vienen del backend; el ejemplo arranca en
 * USD 20.000. Muestra el resultado con y sin la verificacion ya pagada.
 */
export function CommissionCalculator({ terms, rate }: { terms: AssistedSaleTerms; rate: AssistedSaleRate }) {
  const { t } = useTranslation();
  const { money, percent } = useMoney();
  const [price, setPrice] = useState('20000');
  const [paid, setPaid] = useState(false);
  const amount = Number(price.replace(/[^0-9.]/g, ''));
  const quote = assistedSaleCommission(amount, rate, terms.credit, paid);
  return (
    <Card title={t('commercial.assisted.calculator.title')}>
      <TextField
        label={t('commercial.assisted.calculator.price', { currency: terms.currency })}
        inputMode="decimal"
        value={price}
        onChange={(event) => setPrice(event.target.value)}
      />
      <CheckboxField
        label={t('commercial.assisted.calculator.paid', { credit: money(terms.credit, terms.currency) })}
        checked={paid}
        onChange={(event) => setPaid(event.target.checked)}
      />
      <dl className="m-dl" aria-live="polite">
        <div className="m-dl__row">
          <dt>{t('commercial.assisted.calculator.gross', { percent: percent(rate.rate) })}</dt>
          <dd>{money(quote.gross, terms.currency)}</dd>
        </div>
        {quote.credit > 0 ? (
          <div className="m-dl__row">
            <dt>{t('commercial.assisted.calculator.credit')}</dt>
            <dd>− {money(quote.credit, terms.currency)}</dd>
          </div>
        ) : null}
        <div className="m-dl__row">
          <dt>
            <strong>{t('commercial.assisted.calculator.total')}</strong>
          </dt>
          <dd>
            <strong>{money(quote.commission, terms.currency)}</strong>
          </dd>
        </div>
      </dl>
      <p className="m-text-muted">{t('commercial.assisted.calculator.note')}</p>
    </Card>
  );
}

/** Las condiciones con su version y fecha, en lenguaje claro. */
export function AssistedSaleTermsCard({ terms, rate, dealer }: { terms: AssistedSaleTerms; rate: AssistedSaleRate; dealer: boolean }) {
  const { t } = useTranslation();
  const format = useFormat(terms.currency);
  const { money: formatMoney, percent } = useMoney();
  const money = (value: number) => formatMoney(value, terms.currency);
  return (
    <Card title={t('commercial.assisted.terms.title', { version: terms.version })}>
      <ul>
        <li>
          {t(dealer ? 'commercial.assisted.terms.rateDealer' : 'commercial.assisted.terms.ratePrivate', {
            percent: percent(rate.rate),
            min: money(rate.minFee),
            max: money(rate.maxFee),
          })}
        </li>
        <li>{t('commercial.assisted.terms.when')}</li>
        <li>{t('commercial.assisted.terms.attribution', { days: terms.attributionDays })}</li>
        <li>{t('commercial.assisted.terms.credit', { credit: money(terms.credit) })}</li>
        <li>{t('commercial.assisted.terms.direct')}</li>
        <li>{t('commercial.assisted.terms.cancel')}</li>
        <li>{t('commercial.assisted.terms.notary')}</li>
        <li>{t('commercial.assisted.terms.exchange', { rate: format.number(terms.usdCrcRate) })}</li>
      </ul>
    </Card>
  );
}

function SaleStatusCard({ sale }: { sale: AssistedSale }) {
  const { t } = useTranslation();
  const format = useFormat(sale.currency);
  const { money } = useMoney();
  const cancel = useCancelMyAssistedSale();
  const [reason, setReason] = useState('');
  const open = sale.status === 'REQUESTED' || sale.status === 'ACTIVE';
  const pay = sale.chargeStatus === 'PENDING' ? safeCheckoutUrl(sale.checkoutUrl, window.location.origin) : null;
  return (
    <Card title={t('commercial.assisted.status.title')}>
      <p>
        <Badge tone={sale.status === 'CANCELLED' ? 'neutral' : sale.status === 'CLOSED' ? 'success' : 'info'}>
          {t('commercial.assisted.statusShort.' + sale.status)}
        </Badge>
      </p>
      <p>{t('commercial.assisted.status.' + sale.status)}</p>
      <p className="m-text-muted">
        {t('commercial.assisted.status.accepted', { version: sale.termsVersion, date: format.date(sale.termsAcceptedAt) })}
      </p>
      {sale.status === 'CLOSED' && sale.commission !== null ? (
        <p>
          {sale.attributed
            ? t('commercial.assisted.status.commission', { amount: money(sale.commission, sale.currency) })
            : t('commercial.assisted.status.noCommission')}
        </p>
      ) : null}
      {sale.chargeStatus && sale.chargeStatus !== 'NONE' ? (
        <p>{t('commercial.assisted.charge.' + sale.chargeStatus)}</p>
      ) : null}
      {pay ? (
        <p>
          <a className="m-btn m-btn--primary" href={pay}>
            {t('commercial.assisted.status.pay')}
          </a>
        </p>
      ) : null}
      {sale.status === 'CANCELLED' && sale.cancelReason ? (
        <p className="m-text-muted">{t('commercial.assisted.status.reason', { reason: sale.cancelReason })}</p>
      ) : null}
      {open ? (
        <form
          className="m-form"
          onSubmit={(event) => {
            event.preventDefault();
            if (reason.trim()) cancel.mutate({ id: sale.id, reason: reason.trim() });
          }}
        >
          <TextField
            label={t('commercial.assisted.cancel.reason')}
            maxLength={300}
            value={reason}
            onChange={(event) => setReason(event.target.value)}
          />
          <Button type="submit" variant="secondary" loading={cancel.isPending} disabled={!reason.trim()}>
            {t('commercial.assisted.cancel.submit')}
          </Button>
          <ErrorAlert error={cancel.error} />
        </form>
      ) : null}
    </Card>
  );
}

/** «Venta asistida» desde «Mis anuncios» (add-plan-maestro-comercial D6): servicio voluntario. */
export function AssistedSalePage() {
  const { listingId } = useParams();
  const { t } = useTranslation();
  const listing = useListing(listingId);
  const terms = useAssistedSaleTerms();
  const sales = useMyAssistedSales();
  const request = useRequestAssistedSale();
  const [accepted, setAccepted] = useState(false);

  if (listing.isLoading || terms.isLoading || sales.isLoading) return <Loading />;
  const detail = listing.data;
  if (!detail || !terms.data) {
    return (
      <>
        <ErrorAlert error={listing.error ?? terms.error} />
        <Link to="/my-listings">{t('promote.back')}</Link>
      </>
    );
  }
  const dealer = detail.sellerKind === 'DEALER';
  const rate = dealer ? terms.data.dealer : terms.data.privateSeller;
  const name = detail.title || [detail.brand, detail.model, detail.modelYear].filter(Boolean).join(' ') || t('listing.untitled');
  const current = saleForListing(sales.data, detail.id);
  const canAsk =
    terms.data.enabled &&
    detail.status === 'PUBLISHED' &&
    (!current || current.status === 'CANCELLED' || current.status === 'CLOSED');

  return (
    <>
      <p>
        <Link to="/my-listings">{t('promote.back')}</Link>
      </p>
      <PageTitle subtitle={detail.publicCode ? t('commercial.code', { code: detail.publicCode }) : undefined}>
        {t('commercial.assisted.title', { name })}
      </PageTitle>
      <p>{t('commercial.assisted.intro')}</p>
      <p className="m-text-muted">{t('commercial.assisted.voluntary')}</p>

      {current ? <SaleStatusCard sale={current} /> : null}

      <div className="m-grid">
        <AssistedSaleTermsCard terms={terms.data} rate={rate} dealer={dealer} />
        <CommissionCalculator terms={terms.data} rate={rate} />
      </div>

      {!terms.data.enabled ? <Alert tone="info">{t('commercial.assisted.disabled')}</Alert> : null}
      {terms.data.enabled && detail.status !== 'PUBLISHED' ? (
        <Alert tone="info">{t('commercial.assisted.onlyPublished')}</Alert>
      ) : null}
      {canAsk ? (
        <Card title={t('commercial.assisted.ask.title')}>
          <CheckboxField
            label={t('commercial.assisted.ask.accept', { version: terms.data.version })}
            checked={accepted}
            onChange={(event) => setAccepted(event.target.checked)}
          />
          <div className="m-actions">
            <Button
              loading={request.isPending}
              disabled={!accepted}
              onClick={() =>
                request.mutate({ listingId: detail.id, termsVersion: terms.data?.version ?? '', accepted })
              }
            >
              {t('commercial.assisted.ask.submit')}
            </Button>
          </div>
          {request.isSuccess ? <Alert tone="success" title={t('commercial.assisted.ask.done')} /> : null}
          <ErrorAlert error={request.error} />
        </Card>
      ) : null}
    </>
  );
}
