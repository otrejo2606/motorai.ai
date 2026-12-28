import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  safeCheckoutUrl,
  useCreatePromotion,
  useListing,
  usePromotionCredits,
  useRedeemPromotionCredit,
  useListingPromotions,
  usePromotionOptions,
  type PromotionPlan,
  type PromotionStatus,
} from '@motoria/api';
import { Alert, Badge, Button, Card, CheckboxField, EmptyState, ErrorAlert, Loading, PageTitle, useFormat, type Tone } from '@motoria/ui';
import { appConfig } from '../../config';
import './promote.css';

const STATUS_TONE: Record<PromotionStatus, Tone | 'neutral'> = {
  AWAITING_PAYMENT: 'warning',
  ACTIVE: 'success',
  EXPIRED: 'neutral',
  CANCELLED: 'neutral',
};

/**
 * Destacar un anuncio publicado (add-promocion-redes, design D2): planes con su tarifa, que incluye, historial y pago.
 * El vendedor acepta la tarifa que ve; el backend la compara con la configurada y abre el cobro.
 */
export function PromotePage() {
  const { listingId } = useParams();
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const navigate = useNavigate();
  const listing = useListing(listingId);
  const options = usePromotionOptions();
  const history = useListingPromotions(listingId);
  const create = useCreatePromotion();
  const [plan, setPlan] = useState<PromotionPlan | ''>('');
  const [accepted, setAccepted] = useState(false);
  const credits = usePromotionCredits();
  const redeem = useRedeemPromotionCredit();

  if (listing.isLoading || options.isLoading) return <Loading />;
  if (!listing.data || !options.data) return <ErrorAlert error={listing.error ?? options.error} />;
  const data = listing.data;
  const opts = options.data;
  const name = data.title || [data.brand, data.model, data.modelYear].filter(Boolean).join(' ') || t('listing.untitled');
  const selected = opts.plans.find((item) => item.plan === plan) ?? null;
  const promotions = history.data ?? [];
  const pending = promotions.find((item) => item.status === 'AWAITING_PAYMENT' && item.chargeId) ?? null;
  const available = (credits.data ?? []).filter((credit) => credit.status === 'AVAILABLE');
  const networks = opts.socialNetworks.map((network) => t('socialNetwork.' + network)).join(', ');

  const submit = () => {
    if (!selected || !listingId) return;
    create.mutate(
      { listingId, body: { plan: selected.plan, acceptedFee: selected.fee } },
      {
        // Igual que la certificacion y el informe registral: se lleva al vendedor a pagar.
        onSuccess: (created) => {
          const url = safeCheckoutUrl(created.checkoutUrl, window.location.origin);
          if (url && url.startsWith('/')) navigate(url);
          else if (url) window.location.assign(url);
          else if (created.chargeId) navigate('/payments/' + encodeURIComponent(created.chargeId));
        },
      },
    );
  };

  return (
    <>
      <p>
        <Link to="/my-listings">{t('promote.back')}</Link>
      </p>
      <PageTitle subtitle={t('promote.subtitle')}>
        {t('promote.title')}: {name}
      </PageTitle>
      <ErrorAlert error={create.error ?? redeem.error} />
      {redeem.isSuccess ? <Alert tone="success" title={t('market.credits.redeemed')} /> : null}

      {data.featuredUntil ? (
        <Alert tone="success" title={t('promote.featuredNow', { date: format.date(data.featuredUntil) })} />
      ) : null}

      {pending && pending.chargeId ? (
        <Alert tone="warning" title={t('promote.pendingTitle')}>
          <p>
            {t('promotionPlan.' + pending.plan)} · {format.price(pending.fee, pending.currency)}
          </p>
          <Link className="m-btn m-btn--primary" to={'/payments/' + encodeURIComponent(pending.chargeId)}>
            {t('payment.payNow')}
          </Link>
        </Alert>
      ) : null}

      {data.status === 'PUBLISHED' && available.length > 0 ? (
        <Card title={t('market.credits.freeTitle')}>
          <p>{t('market.credits.freeBody')}</p>
          <ul className="m-credit-list">
            {available.map((credit) => (
              <li key={credit.id}>
                <span>
                  <strong>{t('promote.planDays', { days: credit.days })}</strong> · {t('promotionCreditSource.' + credit.source)} ·{' '}
                  {t('market.credits.expires', { date: format.date(credit.expiresAt) })}
                </span>
                <Button
                  loading={redeem.isPending && redeem.variables?.creditId === credit.id}
                  disabled={redeem.isPending}
                  onClick={() => listingId && redeem.mutate({ listingId, creditId: credit.id })}
                >
                  {t('market.credits.use')}
                </Button>
              </li>
            ))}
          </ul>
        </Card>
      ) : null}

      {!opts.available ? (
        <Alert tone="info" title={t('promote.unavailableTitle')}>
          <p>{t('promote.unavailableBody')}</p>
        </Alert>
      ) : data.status !== 'PUBLISHED' ? (
        <Alert tone="warning" title={t('promote.notPublished')} />
      ) : (
        <div className="m-promote">
          <Card title={t('promote.includesTitle')}>
            <ul className="m-promote__includes">
              <li>{t('promote.includesStrip')}</li>
              <li>{t('promote.includesBadge')}</li>
              {networks ? <li>{t('promote.includesSocial', { networks })}</li> : null}
            </ul>
          </Card>

          {!pending ? (
            <Card title={t('promote.plansTitle')}>
              <fieldset className="m-promote__plans">
                <legend className="m-visually-hidden">{t('promote.plansTitle')}</legend>
                {opts.plans.map((item) => (
                  <label key={item.plan} className={'m-promote__plan' + (plan === item.plan ? ' m-promote__plan--selected' : '')}>
                    <input
                      type="radio"
                      name="promotion-plan"
                      value={item.plan}
                      checked={plan === item.plan}
                      onChange={() => {
                        setPlan(item.plan);
                        setAccepted(false);
                      }}
                    />
                    <span className="m-promote__plan-name">{t('promotionPlan.' + item.plan)}</span>
                    <span className="m-promote__plan-days">{t('promote.planDays', { days: item.days })}</span>
                    <span className="m-promote__plan-fee">{format.price(item.fee, opts.currency)}</span>
                  </label>
                ))}
              </fieldset>
              {selected ? (
                <CheckboxField
                  label={t('promote.acceptFee', { fee: format.price(selected.fee, opts.currency) })}
                  checked={accepted}
                  onChange={(event) => setAccepted(event.target.checked)}
                />
              ) : null}
              <Button disabled={!selected || !accepted} loading={create.isPending} onClick={submit}>
                {t('promote.pay')}
              </Button>
            </Card>
          ) : null}
        </div>
      )}

      <section aria-labelledby="promote-history">
        <h2 id="promote-history">{t('promote.historyTitle')}</h2>
        {history.isLoading ? <Loading /> : null}
        <ErrorAlert error={history.error} />
        {history.data && promotions.length === 0 ? <EmptyState>{t('promote.historyEmpty')}</EmptyState> : null}
        {promotions.length > 0 ? (
          <div className="m-table-wrap">
            <table className="m-table">
              <caption className="m-visually-hidden">{t('promote.historyTitle')}</caption>
              <thead>
                <tr>
                  <th scope="col">{t('promote.columns.plan')}</th>
                  <th scope="col">{t('market.credits.columns.source')}</th>
                  <th scope="col">{t('promote.columns.status')}</th>
                  <th scope="col">{t('promote.columns.fee')}</th>
                  <th scope="col">{t('promote.columns.period')}</th>
                  <th scope="col">{t('promote.columns.createdAt')}</th>
                </tr>
              </thead>
              <tbody>
                {promotions.map((item) => (
                  <tr key={item.id}>
                    <td>{t('promotionPlan.' + item.plan)}</td>
                    <td>{t('promotionSource.' + (item.source ?? 'PAID'))}</td>
                    <td>
                      <Badge tone={STATUS_TONE[item.status] ?? 'neutral'}>{t('promotionStatus.' + item.status)}</Badge>
                    </td>
                    <td>{format.price(item.fee, item.currency)}</td>
                    <td>
                      {item.startsAt && item.endsAt
                        ? t('promote.period', { start: format.date(item.startsAt), end: format.date(item.endsAt) })
                        : '—'}
                    </td>
                    <td>{format.date(item.createdAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : null}
      </section>
    </>
  );
}
