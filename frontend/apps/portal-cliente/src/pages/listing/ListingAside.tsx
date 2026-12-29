import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  DEFAULT_DOWN_PAYMENT_PCT,
  financeableByAge,
  shareTitle,
  useCreditComparison,
  type CreditComparisonRequest,
  type ListingDetail,
} from '@motoria/api';
import { ErrorAlert, costaRicaDateKey, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { useOpenSellerWhatsapp } from '../../components/ContactButtons';
import { ExchangeRateNote } from '../../components/ExchangeRateNote';
import { FavoriteButton } from '../../components/FavoriteButton';
import { PriceDropBadge } from '../../components/PriceDrop';
import { SafetyTipsNote } from '../../components/SafetyTips';
import { ShareButtons } from '../../components/ShareButtons';
import { CompareToggle } from '../pricing/CompareToggle';
import './listingLayout.css';

/** Plazo con el que se calcula la «cuota desde»: el mismo valor inicial del simulador de financiamiento. */
const MONTHLY_TERM_MONTHS = 72;

/**
 * «Cuota desde»: la menor cuota del comparador de crédito que ya existe, con su prima y plazo iniciales. Sin precio
 * público, sin ofertas o si el cálculo falla, no se muestra nada (nunca un monto inventado).
 */
export function useListingCredit(listing: Pick<ListingDetail, 'id' | 'price' | 'currency' | 'status' | 'modelYear'>) {
  const auth = useAuth();
  const currency = listing.currency === 'USD' ? 'USD' : 'CRC';
  const request: CreditComparisonRequest | null =
    listing.status === 'PUBLISHED' && listing.price != null && !auth.isLoading
      ? { listingId: listing.id, currency, downPaymentPct: DEFAULT_DOWN_PAYMENT_PCT, termMonths: MONTHLY_TERM_MONTHS, sort: 'TOTAL_COST' }
      : null;
  const comparison = useCreditComparison(request, auth.isAuthenticated);
  // Solo la comparación de este anuncio: no la de otro que se siga mostrando mientras carga la nueva.
  const data = request !== null && comparison.data?.listingId === listing.id ? comparison.data : null;
  // Ningún banco lo financia por antigüedad, ni con el plazo más corto de cada producto: el botón se inactiva.
  const tooOld =
    data !== null && !financeableByAge(data.offers, listing.modelYear, Number(costaRicaDateKey(new Date().toISOString()).slice(0, 4)));
  const amount = data?.lowestMonthlyPayment ?? null;
  const monthly =
    data === null || amount === null || amount <= 0
      ? null
      : { amount, currency: data.currency, down: DEFAULT_DOWN_PAYMENT_PCT, months: MONTHLY_TERM_MONTHS };
  return { monthly, tooOld };
}

export interface ListingAsideProps {
  listing: ListingDetail;
  name: string;
  priceText: string;
  /** El vendedor atiende por WhatsApp (y el anuncio no es «solo compradores verificados»). */
  sellerWhatsapp: boolean;
}

/**
 * Panel lateral de la ficha (fijo al desplazarse en escritorio; en el celular va debajo de las fotos): precio grande,
 * equivalencia discreta en la otra moneda, «cuota desde», UNA acción principal de contacto, financiamiento, guardar,
 * compartir y la tarjeta del vendedor. El teléfono y el correo del vendedor nunca se muestran.
 */
export function ListingAside({ listing, name, priceText, sellerWhatsapp }: ListingAsideProps) {
  const { t } = useTranslation();
  const auth = useAuth();
  const format = useFormat(appConfig.currency);
  const { open, whatsapp } = useOpenSellerWhatsapp(listing.id);
  const { monthly, tooOld } = useListingCredit(listing);
  const [sharing, setSharing] = useState(false);
  const published = listing.status === 'PUBLISHED';
  const financingHref = '/listings/' + encodeURIComponent(listing.id) + '/financing';
  const place = listing.place
    ? listing.place.cantonName + (listing.province ? ', ' + t('province.' + listing.province) : '')
    : listing.province
      ? t('province.' + listing.province)
      : null;
  return (
    <aside className="m-listing-aside" aria-label={t('ronda2.aside.label')}>
      <div className="m-listing-aside__panel">
        <p className="m-listing-aside__price">
          <span className="m-visually-hidden">{t('ronda2.aside.price')}: </span>
          <strong className="m-listing-price" data-testid="listing-price">
            {priceText}
          </strong>
        </p>
        <ExchangeRateNote price={listing.price} currency={listing.currency} />
        {published ? (
          <p className="m-listing-aside__badges">
            <PriceDropBadge listing={listing} />
          </p>
        ) : null}
        {monthly ? (
          <p className="m-listing-aside__monthly" data-testid="monthly-from">
            <Link to={financingHref}>
              <strong>{t('ronda2.aside.monthlyFrom', { amount: format.price(monthly.amount, monthly.currency) })}</strong>
            </Link>
            <small>{t('ronda2.aside.monthlyNote', { down: monthly.down, months: monthly.months })}</small>
          </p>
        ) : null}
        {published ? (
          <>
            <div className="m-listing-aside__actions">
              {sellerWhatsapp ? (
                <>
                  <button
                    type="button"
                    className="m-btn m-btn--primary m-btn--lg m-listing-aside__main"
                    onClick={open}
                    disabled={whatsapp.isPending}
                    aria-label={t('ronda2.aside.contactWhatsappLabel')}
                  >
                    {t('ronda2.aside.contactWhatsapp')}
                  </button>
                  <a className="m-btn m-btn--secondary" href="#agendar">
                    {t('ronda2.aside.booking')}
                  </a>
                </>
              ) : (
                <a className="m-btn m-btn--primary m-btn--lg m-listing-aside__main" href="#agendar">
                  {t('ronda2.aside.contactBooking')}
                </a>
              )}
              {tooOld ? (
                <button
                  type="button"
                  className="m-btn m-btn--secondary"
                  disabled
                  aria-describedby="ficha-financiar-antiguedad"
                >
                  {t('ronda2.aside.finance')}
                </button>
              ) : (
                <Link className="m-btn m-btn--secondary" to={financingHref}>
                  {t('ronda2.aside.finance')}
                </Link>
              )}
            </div>
            {tooOld ? (
              <p className="m-listing-aside__hint" id="ficha-financiar-antiguedad">
                {t('ronda2.aside.financeTooOld', { year: listing.modelYear })}
              </p>
            ) : null}
            <p className="m-listing-aside__hint">
              {!sellerWhatsapp
                ? t('ronda2.aside.bookingHint')
                : auth.isAuthenticated
                  ? t('ronda2.aside.whatsappHint')
                  : t('ronda2.aside.signInHint')}
            </p>
            {whatsapp.error ? <ErrorAlert error={whatsapp.error} /> : null}
            <div className="m-listing-aside__tools">
              <FavoriteButton listingId={listing.id} name={name} />
              <button
                type="button"
                className="m-listing-aside__tool"
                aria-expanded={sharing}
                aria-controls="ficha-compartir"
                onClick={() => setSharing((value) => !value)}
              >
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
                  <circle cx="18" cy="5" r="2.5" />
                  <circle cx="6" cy="12" r="2.5" />
                  <circle cx="18" cy="19" r="2.5" />
                  <path d="M8.2 10.8l7.6-4.4M8.2 13.2l7.6 4.4" />
                </svg>
                <span>{t('ronda2.aside.share')}</span>
              </button>
              <CompareToggle listingId={listing.id} name={name} />
            </div>
            <div id="ficha-compartir" hidden={!sharing}>
              {sharing ? <ShareButtons listingId={listing.id} title={shareTitle(name, priceText, listing.publicCode)} /> : null}
            </div>
          </>
        ) : null}
      </div>
      <section className="m-listing-aside__seller" aria-labelledby="ficha-vendedor">
        <h2 id="ficha-vendedor" className="m-listing-aside__seller-title">
          {t('ronda2.seller.title')}
        </h2>
        <p className="m-listing-aside__seller-kind">
          <strong>{t('ronda2.seller.kind.' + (listing.sellerKind ?? 'PRIVATE'))}</strong>
          {listing.sellerKind === 'DEALER' && listing.stock ? <span> · {t('ronda2.seller.stock.' + listing.stock)}</span> : null}
        </p>
        <ul className="m-listing-aside__seller-facts">
          {listing.publishedAt ? (
            <li data-testid="seller-identity">
              <span className="m-listing-aside__ok" aria-hidden="true">
                ✓
              </span>{' '}
              {t('ronda2.seller.identityVerified')}
            </li>
          ) : null}
          {place ? <li>{t('ronda2.seller.location', { place })}</li> : null}
          {listing.publishedAt ? <li>{t('ronda2.seller.publishedAt', { date: format.date(listing.publishedAt) })}</li> : null}
        </ul>
        <p className="m-listing-aside__hint">{t('ronda2.seller.privacy')}</p>
        {published ? <SafetyTipsNote /> : null}
      </section>
    </aside>
  );
}
