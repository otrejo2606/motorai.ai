import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  LISTING_CODE,
  safeCheckoutUrl,
  useCreateVerificationOrder,
  useVerificationOffers,
  type VerificationLevel,
  type VerificationOffer,
} from '@motoria/api';
import { Alert, Button, CheckboxField, ErrorAlert, TextField, useFormat, useSignIn } from '@motoria/ui';
import { appConfig } from '../../config';
import { usePageMeta } from '../../seo';
import { rememberPaymentReturn, withReturnTo } from '../payments/paymentReturn';
import { normalizePlate, validateOrder, validateVerify, whatsappHref, type OrderField } from './verifyRequest';
import './verify.css';

// Verificar un carro visto en cualquier plataforma (add-orden-verificacion). La via principal es una orden pagada:
// se paga primero y el servicio empieza cuando el proveedor confirma el pago. WhatsApp queda como alternativa.

const CHECKS = ['registry', 'body', 'mech'] as const;
const MINE = '/mis-verificaciones';

export function VerifyPage() {
  const { t } = useTranslation();
  usePageMeta({ title: t('seo.verifyTitle'), description: t('seo.verifyDescription'), canonicalPath: '/verificar' });
  const auth = useAuth();
  const signIn = useSignIn();
  const navigate = useNavigate();
  const format = useFormat('USD');
  const offers = useVerificationOffers();
  const create = useCreateVerificationOrder();

  const [link, setLink] = useState('');
  // add-mi-garaje: «Verificar este carro» llega con ?placa= prellenada.
  const [searchParams] = useSearchParams();
  const [plate, setPlate] = useState(() => normalizePlate(searchParams.get('placa') ?? ''));
  // add-plan-maestro-comercial: «Pedir verificación» desde una ficha llega con ?anuncio=MOT-2587; la placa la pone el
  // backend a partir del anuncio (nunca se publica).
  const rawListingCode = (searchParams.get('anuncio') ?? '').trim().toUpperCase();
  const listingCode = LISTING_CODE.test(rawListingCode) ? rawListingCode : null;
  const [level, setLevel] = useState<VerificationLevel>('BASIC');
  const [contactName, setContactName] = useState('');
  const [contactPhone, setContactPhone] = useState('');
  const [contactEmail, setContactEmail] = useState('');
  const [ownerConsent, setOwnerConsent] = useState(false);
  const [submitted, setSubmitted] = useState(false);

  const errors = validateOrder({ plate, link, level, contactName, contactPhone, contactEmail, ownerConsent }).filter(
    (field) => !(listingCode && field === 'plate'),
  );
  const fieldError = (field: OrderField) => (submitted && errors.includes(field) ? t('verifyOrder.errors.' + field) : undefined);

  const offerOf = (key: VerificationLevel): VerificationOffer | undefined =>
    offers.data?.levels.find((item) => item.level === key);
  const priceLabel = (key: VerificationLevel) => {
    const offer = offerOf(key);
    if (offer?.price != null) return format.price(offer.price, offer.currency);
    return t(key === 'FULL' ? 'verify.planFullPrice' : 'verify.planDigitalPrice');
  };
  const plans: { key: VerificationLevel; body: string }[] = [
    { key: 'BASIC', body: t('verify.planDigitalBody') },
    { key: 'FULL', body: t('verify.planFullBody') },
  ];
  const selected = offerOf(level);
  const online = Boolean(offers.data?.available && selected?.available && selected.price != null);

  const whatsappLines = [
    t('verify.message', { plan: t('verificationLevel.' + level) }),
    link.trim() ? t('verify.messageLink', { value: link.trim() }) : '',
    normalizePlate(plate) ? t('verify.messagePlate', { value: normalizePlate(plate) }) : '',
    listingCode ?? '',
  ];
  const whatsapp =
    listingCode || validateVerify({ link, plate }) === null ? whatsappHref(appConfig.whatsappNumber, whatsappLines) : null;
  const whatsappEnabled = whatsappHref(appConfig.whatsappNumber, ['x']) !== null;

  const submit = () => {
    setSubmitted(true);
    if (errors.length > 0 || !selected || selected.price == null) return;
    create.mutate(
      {
        plate: listingCode ? '' : normalizePlate(plate),
        listingCode,
        listingUrl: link.trim() || null,
        level,
        acceptedPrice: selected.price,
        contactName: contactName.trim(),
        contactPhone: contactPhone.trim(),
        contactEmail: contactEmail.trim() || null,
        ownerConsent: level === 'FULL' ? ownerConsent : false,
      },
      {
        // Como el destacado y la certificacion: se lleva a pagar y, al volver, a «Mis verificaciones».
        onSuccess: (order) => {
          if (order.chargeId) rememberPaymentReturn(order.chargeId, MINE);
          const url = safeCheckoutUrl(order.checkoutUrl, window.location.origin);
          if (url && url.startsWith('/')) navigate(withReturnTo(url, MINE));
          else if (url) window.location.assign(url);
          else navigate(MINE);
        },
      },
    );
  };

  return (
    <div className="m-verify">
      <header className="m-verify__intro">
        <p className="m-verify__eyebrow">{t('verify.eyebrow')}</p>
        <h1 className="m-verify__title">{t('verify.title')}</h1>
        <p className="m-verify__body">{t('verify.body')}</p>
        {auth.isAuthenticated ? (
          <p>
            <Link to={MINE}>{t('verifyOrder.mineTitle')}</Link>
          </p>
        ) : null}
      </header>

      <section aria-labelledby="verify-checks-title">
        <h2 id="verify-checks-title" className="m-verify__h2">
          {t('verify.checksTitle')}
        </h2>
        <ol className="m-verify__checks">
          {CHECKS.map((key, index) => (
            <li key={key} className="m-verify__check">
              <span className="m-verify__index" aria-hidden="true">
                {index + 1}
              </span>
              <h3 className="m-verify__check-title">{t('verify.' + key + 'Title')}</h3>
              <p className="m-verify__check-body">{t('verify.' + key + 'Body')}</p>
            </li>
          ))}
        </ol>
      </section>

      <div className="m-verify__grid">
        <section className="m-verify__panel" aria-labelledby="verify-form-title">
          <h2 id="verify-form-title" className="m-verify__h2">
            {t('verifyOrder.formTitle')}
          </h2>
          <p className="m-field__hint">{t('verifyOrder.formBody')}</p>
          <form
            className="m-form"
            noValidate
            onSubmit={(event) => {
              event.preventDefault();
              submit();
            }}
          >
            <fieldset className="m-verify__plans">
              <legend className="m-field__label">{t('verify.planLabel')}</legend>
              {plans.map((item) => (
                <label key={item.key} className={'m-verify__plan' + (level === item.key ? ' m-verify__plan--on' : '')}>
                  <input type="radio" name="plan" value={item.key} checked={level === item.key} onChange={() => setLevel(item.key)} />
                  <span className="m-verify__plan-text">
                    <span className="m-verify__plan-name">{t('verificationLevel.' + item.key)}</span>
                    <span className="m-verify__plan-body">{item.body}</span>
                  </span>
                  <span className="m-verify__plan-price">{priceLabel(item.key)}</span>
                </label>
              ))}
            </fieldset>
            {listingCode ? (
              <Alert tone="info">{t('commercial.verifyFromListing', { code: listingCode })}</Alert>
            ) : (
              <TextField
                label={t('verifyOrder.plateLabel')}
                hint={t('verifyOrder.plateHint')}
                error={fieldError('plate')}
                maxLength={12}
                autoCapitalize="characters"
                autoComplete="off"
                required
                value={plate}
                onChange={(event) => setPlate(normalizePlate(event.target.value))}
              />
            )}
            <TextField
              label={t('verifyOrder.linkLabel')}
              hint={t('verifyOrder.linkHint')}
              error={fieldError('link')}
              type="url"
              inputMode="url"
              maxLength={500}
              placeholder="https://"
              value={link}
              onChange={(event) => setLink(event.target.value)}
            />
            <fieldset className="m-verify__contact">
              <legend className="m-field__label">{t('verifyOrder.contactTitle')}</legend>
              <TextField
                label={t('verifyOrder.contactName')}
                error={fieldError('name')}
                autoComplete="name"
                maxLength={120}
                required
                value={contactName}
                onChange={(event) => setContactName(event.target.value)}
              />
              <TextField
                label={t('verifyOrder.contactPhone')}
                error={fieldError('phone')}
                type="tel"
                autoComplete="tel"
                maxLength={30}
                required
                value={contactPhone}
                onChange={(event) => setContactPhone(event.target.value)}
              />
              <TextField
                label={t('verifyOrder.contactEmail')}
                error={fieldError('email')}
                type="email"
                autoComplete="email"
                maxLength={254}
                value={contactEmail}
                onChange={(event) => setContactEmail(event.target.value)}
              />
              <p className="m-field__hint">{t('verifyOrder.contactHint')}</p>
            </fieldset>
            {level === 'FULL' ? (
              <>
                <CheckboxField
                  label={t('verifyOrder.ownerConsent')}
                  error={fieldError('consent')}
                  checked={ownerConsent}
                  onChange={(event) => setOwnerConsent(event.target.checked)}
                />
                <p className="m-field__hint">{t('verifyOrder.ownerConsentHint')}</p>
              </>
            ) : null}

            <ErrorAlert error={create.error} />
            {!auth.isAuthenticated ? (
              <>
                <p className="m-field__hint">{t('verifyOrder.signInHint')}</p>
                <Button type="button" variant="primary" onClick={signIn}>
                  {t('verifyOrder.signIn')}
                </Button>
              </>
            ) : online ? (
              <>
                <p className="m-verify__total">{t('verifyOrder.price', { price: priceLabel(level) })}</p>
                <Button type="submit" variant="primary" loading={create.isPending}>
                  {create.isPending ? t('verifyOrder.submitting') : t('verifyOrder.submit')}
                </Button>
                <p className="m-field__hint">{t('payment.secure')}</p>
              </>
            ) : offers.isLoading ? null : (
              <Alert tone="warning">{t('verifyOrder.unavailable')}</Alert>
            )}
          </form>

          {whatsappEnabled ? (
            <div className="m-verify__alt">
              <p className="m-field__hint">{t('verifyOrder.whatsappAlternative')}</p>
              {whatsapp ? (
                <a className="m-btn m-btn--secondary" href={whatsapp} target="_blank" rel="noopener noreferrer">
                  {t('verifyOrder.whatsappLink')}
                </a>
              ) : (
                <p className="m-field__hint">{t('verify.needOne')}</p>
              )}
              <p className="m-field__hint">{t('verify.whatsappNote')}</p>
            </div>
          ) : null}
        </section>

        <aside className="m-verify__panel m-verify__seal" aria-labelledby="verify-seal-title">
          <svg width="36" height="36" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
            <path d="M12 3l8 3.5v5c0 4.7-3.4 8.6-8 9.5-4.6-.9-8-4.8-8-9.5v-5z" />
            <path d="M8.5 12l2.5 2.5 4.5-5" />
          </svg>
          <h2 id="verify-seal-title" className="m-verify__h2">
            {t('verify.sealTitle')}
          </h2>
          <p>{t('verify.sealBody')}</p>
        </aside>
      </div>
    </div>
  );
}
