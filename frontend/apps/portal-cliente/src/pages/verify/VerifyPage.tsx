import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { appConfig } from '../../config';
import { usePageMeta } from '../../seo';
import { normalizePlate, validateVerify, whatsappHref, type VerifyPlan } from './verifyRequest';
import './verify.css';

// Verificar un carro visto en cualquier plataforma (modelo comercial, punto 6). Explica las tres revisiones y los dos
// niveles del piloto, y abre WhatsApp con la solicitud lista para el numero oficial de Motoria.

const CHECKS = ['registry', 'body', 'mech'] as const;

export function VerifyPage() {
  const { t } = useTranslation();
  usePageMeta({ title: t('seo.verifyTitle'), description: t('seo.verifyDescription'), canonicalPath: '/verificar' });
  const [link, setLink] = useState('');
  const [plate, setPlate] = useState('');
  const [plan, setPlan] = useState<VerifyPlan>('DIGITAL');
  const [submitted, setSubmitted] = useState(false);
  const error = validateVerify({ link, plate });
  const enabled = whatsappHref(appConfig.whatsappNumber, ['x']) !== null;

  const plans: { key: VerifyPlan; name: string; price: string; body: string }[] = [
    { key: 'DIGITAL', name: t('verify.planDigitalName'), price: t('verify.planDigitalPrice'), body: t('verify.planDigitalBody') },
    { key: 'FULL', name: t('verify.planFullName'), price: t('verify.planFullPrice'), body: t('verify.planFullBody') },
  ];
  const planName = plans.find((item) => item.key === plan)?.name ?? '';

  return (
    <div className="m-verify">
      <header className="m-verify__intro">
        <p className="m-verify__eyebrow">{t('verify.eyebrow')}</p>
        <h1 className="m-verify__title">{t('verify.title')}</h1>
        <p className="m-verify__body">{t('verify.body')}</p>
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
            {t('verify.formTitle')}
          </h2>
          <form
            className="m-form"
            noValidate
            onSubmit={(event) => {
              event.preventDefault();
              setSubmitted(true);
              if (error) return;
              const href = whatsappHref(appConfig.whatsappNumber, [
                t('verify.message', { plan: planName }),
                link.trim() ? t('verify.messageLink', { value: link.trim() }) : '',
                normalizePlate(plate) ? t('verify.messagePlate', { value: normalizePlate(plate) }) : '',
              ]);
              if (href) window.open(href, '_blank', 'noopener,noreferrer');
            }}
          >
            <fieldset className="m-verify__plans">
              <legend className="m-field__label">{t('verify.planLabel')}</legend>
              {plans.map((item) => (
                <label key={item.key} className={'m-verify__plan' + (plan === item.key ? ' m-verify__plan--on' : '')}>
                  <input type="radio" name="plan" value={item.key} checked={plan === item.key} onChange={() => setPlan(item.key)} />
                  <span className="m-verify__plan-text">
                    <span className="m-verify__plan-name">{item.name}</span>
                    <span className="m-verify__plan-body">{item.body}</span>
                  </span>
                  <span className="m-verify__plan-price">{item.price}</span>
                </label>
              ))}
              <p className="m-field__hint">{t('verify.pilotNote')}</p>
            </fieldset>
            <label className={'m-field' + (submitted && error === 'invalidLink' ? ' m-field--error' : '')}>
              <span className="m-field__label">{t('verify.linkLabel')}</span>
              <input
                className="m-input"
                type="url"
                inputMode="url"
                maxLength={500}
                placeholder="https://"
                value={link}
                onChange={(event) => setLink(event.target.value)}
                aria-describedby="verify-link-hint"
              />
              <span id="verify-link-hint" className="m-field__hint">
                {t('verify.linkHint')}
              </span>
            </label>
            <label className="m-field">
              <span className="m-field__label">{t('verify.plateLabel')}</span>
              <input
                className="m-input"
                maxLength={12}
                autoCapitalize="characters"
                value={plate}
                onChange={(event) => setPlate(normalizePlate(event.target.value))}
                aria-describedby="verify-plate-hint"
              />
              <span id="verify-plate-hint" className="m-field__hint">
                {t('verify.plateHint')}
              </span>
            </label>
            {submitted && error ? (
              <p className="m-field__error" role="alert">
                {t('verify.' + error)}
              </p>
            ) : null}
            {enabled ? (
              <>
                <button type="submit" className="m-btn m-btn--accent m-btn--lg m-btn--pill">
                  {t('verify.submit')}
                </button>
                <p className="m-field__hint">{t('verify.whatsappNote')}</p>
              </>
            ) : (
              <p className="m-alert m-alert--warning" role="status">
                {t('verify.unavailable')}
              </p>
            )}
          </form>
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
