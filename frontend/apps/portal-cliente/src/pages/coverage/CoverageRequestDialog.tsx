import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  ApiError,
  RV_SCOPES,
  availableWarrantyPlans,
  rvScopeMode,
  safePartnerUrl,
  useCoveragePartners,
  useCoverageSettings,
  useCreateCoverageRequest,
  type CoverageProduct,
  type CoverageRequest,
  type CoverageRequestOrigin,
  type RvScope,
  type Uuid,
} from '@motoria/api';
import { Alert, Button, CheckboxField, Dialog, ErrorAlert, Loading, useFormat, useSignIn } from '@motoria/ui';
import { WarrantyTerms } from './WarrantyTerms';

export interface CoverageTarget {
  listingId?: Uuid | null;
  verificationOrderId?: Uuid | null;
  upgradeContractId?: Uuid | null;
}

/**
 * Pedir una cotizacion a un aliado con el consentimiento especifico del producto y del aliado (add-respaldo-aliados,
 * design D2). Sin consentimiento no se envia nada. El resultado es un codigo MOT-XXXXX y, en el piloto, el enlace
 * para continuar con el aliado por WhatsApp o su portal. La garantia opcional (design D12) muestra antes que cubre, sus
 * exclusiones y condiciones, y pide el plan y, en casas rodantes, si se pide tambien el habitaculo.
 */
export function CoverageRequestDialog({
  product,
  target,
  origin,
  category,
  open,
  onClose,
}: {
  product: CoverageProduct;
  target: CoverageTarget;
  origin?: CoverageRequestOrigin;
  category?: string | null;
  open: boolean;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const settings = useCoverageSettings();
  const partners = useCoveragePartners(product, open);
  const create = useCreateCoverageRequest();
  const [partnerId, setPartnerId] = useState<Uuid | ''>('');
  const [consent, setConsent] = useState(false);
  const [showConsentError, setShowConsentError] = useState(false);
  const [done, setDone] = useState<CoverageRequest | null>(null);
  const [planMonths, setPlanMonths] = useState<number | null>(null);
  const [rvScope, setRvScope] = useState<RvScope | ''>('');
  const [showPlanError, setShowPlanError] = useState(false);
  const [showRvError, setShowRvError] = useState(false);
  const catalog = settings.data?.warranty;
  const plans = availableWarrantyPlans(catalog);
  const rvMode = rvScopeMode(category);
  const isWarranty = product === 'WARRANTY';
  const format = useFormat(catalog?.currency ?? 'USD');

  const options = partners.data ?? [];
  useEffect(() => {
    if (!partnerId && options.length > 0) setPartnerId(options[0].id);
  }, [options, partnerId]);

  const partner = options.find((option) => option.id === partnerId) ?? null;
  const duplicate =
    create.error instanceof ApiError && create.error.code === 'COVERAGE_REQUEST_DUPLICATE' ? create.error.details[0] ?? '' : null;

  const close = () => {
    setDone(null);
    setConsent(false);
    setShowConsentError(false);
    setPlanMonths(null);
    setRvScope('');
    create.reset();
    onClose();
  };

  const submit = () => {
    if (!partner) return;
    if (isWarranty && planMonths === null) {
      setShowPlanError(true);
      return;
    }
    if (isWarranty && rvMode === 'required' && !rvScope) {
      setShowRvError(true);
      return;
    }
    if (!consent) {
      setShowConsentError(true);
      return;
    }
    create.mutate(
      {
        product,
        partnerId: partner.id,
        listingId: target.listingId ?? null,
        verificationOrderId: target.verificationOrderId ?? null,
        upgradeContractId: target.upgradeContractId ?? null,
        consentAccepted: true,
        consentVersion: settings.data?.consentVersion ?? '',
        planMonths: isWarranty ? planMonths : null,
        rvScope: isWarranty && rvScope ? rvScope : null,
        origin: origin ?? null,
      },
      { onSuccess: (request) => setDone(request) },
    );
  };

  const whatsapp = safePartnerUrl(done?.handoff?.whatsappUrl);
  const portal = safePartnerUrl(done?.handoff?.portalUrl);

  return (
    <Dialog
      open={open}
      title={t('coverage.dialog.title' + product)}
      onClose={close}
      footer={
        done ? (
          <Link className="m-btn m-btn--primary" to="/mis-respaldos" onClick={close}>
            {t('coverage.dialog.goMine')}
          </Link>
        ) : auth.isAuthenticated ? (
          <>
            <Button variant="secondary" onClick={close}>
              {t('common.cancel')}
            </Button>
            <Button onClick={submit} loading={create.isPending} disabled={!partner}>
              {t('coverage.dialog.submit')}
            </Button>
          </>
        ) : (
          <Button onClick={signIn}>{t('coverage.dialog.signIn')}</Button>
        )
      }
    >
      {done ? (
        <Alert tone="success" title={t('coverage.dialog.doneTitle', { code: done.code })}>
          <p>{t('coverage.dialog.doneBody')}</p>
          {whatsapp ? (
            <p>
              <a className="m-btn m-btn--secondary" href={whatsapp} target="_blank" rel="noopener noreferrer">
                {t('coverage.dialog.continueWhatsapp')}
              </a>
            </p>
          ) : null}
          {portal ? (
            <p>
              <a href={portal} target="_blank" rel="noopener noreferrer">
                {t('coverage.dialog.continuePortal')}
              </a>
            </p>
          ) : null}
        </Alert>
      ) : (
        <>
          <p>{t('coverage.dialog.intro')}</p>
          {settings.data && !settings.data.partnersLive ? <p className="m-field__hint">{t('coverage.cta.negotiating')}</p> : null}
          {isWarranty && catalog ? <WarrantyTerms catalog={catalog} /> : null}
          {isWarranty && plans.length > 0 ? (
            <fieldset className="m-coverage-partners">
              <legend>{t('coverage.warranty.plans')}</legend>
              {plans.map((plan) => (
                <label key={plan.months} className="m-coverage-partner">
                  <input
                    type="radio"
                    name="coverage-plan"
                    value={plan.months}
                    checked={planMonths === plan.months}
                    onChange={() => {
                      setPlanMonths(plan.months);
                      setShowPlanError(false);
                    }}
                  />{' '}
                  {t('coverage.warranty.plan', { months: plan.months, price: format.price(plan.startingPrice) })}
                </label>
              ))}
              <p className="m-field__hint">{t('coverage.warranty.startingPrice')}</p>
              {showPlanError ? <p className="m-field__error" role="alert">{t('coverage.warranty.planRequired')}</p> : null}
            </fieldset>
          ) : null}
          {isWarranty && rvMode !== 'none' ? (
            <fieldset className="m-coverage-partners">
              <legend>{rvMode === 'required' ? t('coverage.warranty.rvTitle') : t('coverage.warranty.rvOptional')}</legend>
              {rvMode === 'optional' ? (
                <label className="m-coverage-partner">
                  <input type="radio" name="coverage-rv" value="" checked={rvScope === ''} onChange={() => setRvScope('')} />{' '}
                  {t('coverage.warranty.rvNone')}
                </label>
              ) : null}
              {RV_SCOPES.map((scope) => (
                <label key={scope} className="m-coverage-partner">
                  <input
                    type="radio"
                    name="coverage-rv"
                    value={scope}
                    checked={rvScope === scope}
                    onChange={() => {
                      setRvScope(scope);
                      setShowRvError(false);
                    }}
                  />{' '}
                  {t('coverage.rvScope.' + scope)}
                </label>
              ))}
              <p className="m-field__hint">{t('coverage.warranty.rvHint')}</p>
              {showRvError ? <p className="m-field__error" role="alert">{t('coverage.warranty.rvRequired')}</p> : null}
            </fieldset>
          ) : null}
          <ErrorAlert error={partners.error} />
          {partners.isLoading ? <Loading /> : null}
          {partners.data && options.length === 0 ? <Alert tone="info">{t('coverage.dialog.noPartners')}</Alert> : null}
          {options.length > 0 ? (
            <fieldset className="m-coverage-partners">
              <legend>{t('coverage.dialog.partner')}</legend>
              {options.map((option) => (
                <label key={option.id} className="m-coverage-partner">
                  <input
                    type="radio"
                    name="coverage-partner"
                    value={option.id}
                    checked={partnerId === option.id}
                    onChange={() => {
                      setPartnerId(option.id);
                      setConsent(false);
                    }}
                  />{' '}
                  {option.name}
                  {option.demo ? <span className="m-field__hint"> ({t('coverage.dialog.demo')})</span> : null}
                </label>
              ))}
            </fieldset>
          ) : null}
          {partner ? (
            <>
              <CheckboxField
                label={t('coverage.dialog.consent', { partner: partner.name })}
                checked={consent}
                onChange={(event) => {
                  setConsent(event.target.checked);
                  setShowConsentError(false);
                }}
                error={showConsentError ? t('coverage.dialog.consentRequired') : undefined}
              />
              <p className="m-field__hint">{t('coverage.dialog.consentHint')}</p>
            </>
          ) : null}
          {duplicate !== null ? (
            <Alert tone="warning">{t('coverage.dialog.duplicate', { code: duplicate })}</Alert>
          ) : (
            <ErrorAlert error={create.error} />
          )}
        </>
      )}
    </Dialog>
  );
}
