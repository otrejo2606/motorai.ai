import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { httpsUrl, usePromotionCredits, useReferral, type PromotionCreditStatus } from '@motoria/api';
import { Badge, Card, EmptyState, ErrorAlert, Loading, PageTitle, useFormat, type Tone } from '@motoria/ui';
import { appConfig } from '../../config';
import { normalizeReferralCode, whatsappShareUrl } from './referral';
import './market.css';

export const CREDIT_TONE: Record<PromotionCreditStatus, Tone | 'neutral'> = {
  AVAILABLE: 'success',
  USED: 'neutral',
  EXPIRED: 'neutral',
};

/** Enlace de referido: el del backend si es https (o localhost); si no, el del portal con ?ref=. */
export function referralLink(link: string | null | undefined, code: string, origin: string): string {
  const fromApi = httpsUrl(link);
  if (fromApi) return fromApi;
  const safeCode = normalizeReferralCode(code) ?? '';
  return origin + '/?ref=' + encodeURIComponent(safeCode);
}

/** Referidos (add-captacion-mercado, design D7): codigo, enlace, contadores y destacados ganados. */
export function ReferralsPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const referral = useReferral();
  const credits = usePromotionCredits();
  const [copy, setCopy] = useState<'idle' | 'copied' | 'failed'>('idle');
  const timer = useRef<number | undefined>(undefined);
  useEffect(() => () => window.clearTimeout(timer.current), []);

  if (referral.isLoading) return <Loading />;
  if (!referral.data) return <ErrorAlert error={referral.error} />;
  const data = referral.data;
  const link = referralLink(data.link, data.code, window.location.origin);
  const message = t('market.referrals.shareText', { link });
  const items = credits.data ?? [];

  const copyLink = async () => {
    try {
      await navigator.clipboard.writeText(link);
      setCopy('copied');
    } catch {
      setCopy('failed');
    }
    window.clearTimeout(timer.current);
    timer.current = window.setTimeout(() => setCopy('idle'), 2500);
  };

  return (
    <>
      <PageTitle subtitle={t('market.referrals.subtitle')}>{t('market.referrals.title')}</PageTitle>
      <div className="m-referral">
        <Card title={t('market.referrals.yourCode')}>
          <p className="m-referral__code">{data.code}</p>
          <p className="m-referral__link">
            <span className="m-visually-hidden">{t('market.referrals.yourLink')}: </span>
            <code>{link}</code>
          </p>
          <div className="m-actions">
            <button type="button" className="m-btn m-btn--secondary" onClick={() => void copyLink()}>
              {t('market.referrals.copy')}
            </button>
            <a
              className="m-btn m-btn--accent"
              href={whatsappShareUrl(message)}
              target="_blank"
              rel="noopener noreferrer"
              aria-label={t('market.referrals.whatsappLabel')}
            >
              {t('market.referrals.whatsapp')}
            </a>
            <span role="status" aria-live="polite">
              {copy === 'copied' ? t('market.referrals.copied') : copy === 'failed' ? t('market.referrals.copyFailed') : ''}
            </span>
          </div>
        </Card>
        <Card title={t('market.referrals.howTitle')}>
          <p>{t('market.referrals.how', { max: data.maxRewardsPerMonth })}</p>
          <dl className="m-referral__stats">
            <div>
              <dt>{t('market.referrals.invited')}</dt>
              <dd>{format.number(data.invited)}</dd>
            </div>
            <div>
              <dt>{t('market.referrals.rewarded')}</dt>
              <dd>{format.number(data.rewarded)}</dd>
            </div>
          </dl>
        </Card>
      </div>

      <section aria-labelledby="referral-credits">
        <h2 id="referral-credits">{t('market.credits.title')}</h2>
        <p>{t('market.credits.body')}</p>
        {credits.isLoading ? <Loading /> : null}
        <ErrorAlert error={credits.error} />
        {credits.data && items.length === 0 ? <EmptyState>{t('market.credits.empty')}</EmptyState> : null}
        {items.length > 0 ? (
          <div className="m-table-wrap">
            <table className="m-table">
              <caption className="m-visually-hidden">{t('market.credits.title')}</caption>
              <thead>
                <tr>
                  <th scope="col">{t('market.credits.columns.source')}</th>
                  <th scope="col">{t('market.credits.columns.days')}</th>
                  <th scope="col">{t('market.credits.columns.status')}</th>
                  <th scope="col">{t('market.credits.columns.expiresAt')}</th>
                </tr>
              </thead>
              <tbody>
                {items.map((credit) => (
                  <tr key={credit.id}>
                    <td>{t('promotionCreditSource.' + credit.source)}</td>
                    <td>{t('promote.planDays', { days: credit.days })}</td>
                    <td>
                      <Badge tone={CREDIT_TONE[credit.status] ?? 'neutral'}>{t('promotionCreditStatus.' + credit.status)}</Badge>
                    </td>
                    <td>{format.date(credit.expiresAt)}</td>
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
