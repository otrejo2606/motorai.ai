import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  reportShareUrl,
  safeCheckoutUrl,
  useCancelVerificationOrder,
  useMyVerificationOrders,
  useRevokeVerificationShare,
  useShareVerificationReport,
  verificationOrderActions,
  verificationSteps,
  type VerificationOrder,
  type VerificationShareLink,
} from '@motoria/api';
import { Badge, Button, Card, EmptyState, ErrorAlert, Loading, PageTitle, Pagination, useFormat } from '@motoria/ui';
import { usePageMeta } from '../../seo';
import { rememberPaymentReturn, withReturnTo } from '../payments/paymentReturn';
import './verify.css';

// «Mis verificaciones» (add-orden-verificacion): estado de cada orden, pago pendiente, informe y enlace para compartir.

const MINE = '/mis-verificaciones';

function Steps({ order }: { order: VerificationOrder }) {
  const { t } = useTranslation();
  if (order.status === 'CANCELLED' || order.status === 'REFUNDED') return null;
  const steps = verificationSteps(order.level);
  const current = steps.indexOf(order.status);
  return (
    <ol className="m-verify-orders__steps" aria-label={t('verifyOrder.stepsLabel')}>
      {steps.map((step, index) => (
        <li
          key={step}
          className={
            'm-verify-orders__step' +
            (index < current ? ' m-verify-orders__step--done' : index === current ? ' m-verify-orders__step--current' : '')
          }
          aria-current={index === current ? 'step' : undefined}
        >
          {t('verificationStatus.' + step)}
        </li>
      ))}
    </ol>
  );
}

function OrderCard({ order }: { order: VerificationOrder }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const format = useFormat(order.currency);
  const cancel = useCancelVerificationOrder();
  const share = useShareVerificationReport();
  const revoke = useRevokeVerificationShare();
  const [link, setLink] = useState<VerificationShareLink | null>(null);
  const [copied, setCopied] = useState(false);
  const actions = verificationOrderActions(order);
  const shareUrl = link ? reportShareUrl(window.location.origin, link.path) : null;

  const pay = () => {
    if (order.chargeId) rememberPaymentReturn(order.chargeId, MINE);
    const url = safeCheckoutUrl(order.checkoutUrl, window.location.origin);
    if (url && url.startsWith('/')) navigate(withReturnTo(url, MINE));
    else if (url) window.location.assign(url);
  };

  return (
    <Card
      title={
        <>
          {order.code} · {order.plate}
        </>
      }
    >
      <p>
        <Badge tone={order.status === 'DELIVERED' ? 'success' : order.status === 'CANCELLED' || order.status === 'REFUNDED' ? 'neutral' : 'info'}>
          {t('verificationStatus.' + order.status)}
        </Badge>{' '}
        {t('verificationLevel.' + order.level)} · {format.price(order.amount, order.currency)}
      </p>
      {order.createdAt ? <p className="m-field__hint">{t('verifyOrder.created', { date: format.date(order.createdAt) })}</p> : null}
      <Steps order={order} />
      {order.closeReason && order.status !== 'DELIVERED' ? (
        <p className="m-field__hint">{t('verifyOrder.closeReason', { reason: order.closeReason })}</p>
      ) : null}
      <ErrorAlert error={cancel.error ?? share.error ?? revoke.error} />
      <div className="m-verify-orders__actions">
        {actions.pay ? <Button onClick={pay}>{t('verifyOrder.pay')}</Button> : null}
        {actions.cancel ? (
          <Button
            variant="secondary"
            loading={cancel.isPending}
            onClick={() => {
              if (window.confirm(t('verifyOrder.cancelConfirm'))) cancel.mutate(order.id);
            }}
          >
            {t('verifyOrder.cancel')}
          </Button>
        ) : null}
        {actions.viewReport ? (
          <Link className="m-btn m-btn--primary" to={MINE + '/' + encodeURIComponent(order.id) + '/informe'}>
            {t('verifyOrder.viewReport')}
          </Link>
        ) : null}
        {actions.share ? (
          <Button
            variant="secondary"
            loading={share.isPending}
            onClick={() =>
              share.mutate(order.id, {
                onSuccess: (created) => {
                  setLink(created);
                  setCopied(false);
                },
              })
            }
          >
            {order.shareActive || link ? t('verifyOrder.shareRenew') : t('verifyOrder.share')}
          </Button>
        ) : null}
        {actions.share && (order.shareActive || link) ? (
          <Button
            variant="link"
            loading={revoke.isPending}
            onClick={() => revoke.mutate(order.id, { onSuccess: () => setLink(null) })}
          >
            {t('verifyOrder.shareRevoke')}
          </Button>
        ) : null}
      </div>
      {shareUrl && link ? (
        <div className="m-verify-orders__share">
          <input className="m-input" readOnly value={shareUrl} aria-label={t('verifyOrder.shareCopy')} onFocus={(event) => event.target.select()} />
          <Button
            variant="secondary"
            onClick={() => {
              void navigator.clipboard?.writeText(shareUrl).then(() => setCopied(true));
            }}
          >
            {t('verifyOrder.shareCopy')}
          </Button>
          <p className="m-field__hint" aria-live="polite">
            {copied ? t('verifyOrder.shareCopied') : t('verifyOrder.shareHint', { date: format.date(link.expiresAt) })}
          </p>
        </div>
      ) : order.shareActive && order.reportExpiresAt ? (
        <p className="m-field__hint">{t('verifyOrder.shareActive', { date: format.date(order.reportExpiresAt) })}</p>
      ) : null}
    </Card>
  );
}

export function MyVerificationsPage() {
  const { t } = useTranslation();
  usePageMeta({ title: t('verifyOrder.mineTitle'), noindex: true });
  const [page, setPage] = useState(0);
  const orders = useMyVerificationOrders(page);
  return (
    <>
      <PageTitle>{t('verifyOrder.mineTitle')}</PageTitle>
      <p>
        <Link className="m-btn m-btn--secondary" to="/verificar">
          {t('verifyOrder.newOrder')}
        </Link>
      </p>
      <ErrorAlert error={orders.error} />
      {orders.isLoading ? <Loading /> : null}
      {orders.data && orders.data.items.length === 0 ? <EmptyState>{t('verifyOrder.mineEmpty')}</EmptyState> : null}
      <div className="m-verify-orders">
        {orders.data?.items.map((order) => <OrderCard key={order.id} order={order} />)}
      </div>
      {orders.data && orders.data.total > orders.data.size ? (
        <Pagination page={page} size={orders.data.size} total={orders.data.total} onChange={setPage} />
      ) : null}
    </>
  );
}
