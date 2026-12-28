import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { safeCheckoutUrl, useMyPartsOrderAction, useMyPartsOrders, type PartsOrder } from '@motoria/api';
import { Badge, Button, EmptyState, ErrorAlert, Loading, PageTitle, TextAreaField, useFormat } from '@motoria/ui';
import { rememberPaymentReturn } from '../payments/paymentReturn';
import { ConditionBadge, usePartsFormat } from './partsUi';
import './accesorios.css';

export function orderTone(status: PartsOrder['status']): 'info' | 'success' | 'warning' | 'error' | 'neutral' {
  if (status === 'COMPLETED' || status === 'DELIVERED' || status === 'CONFIRMED') return 'success';
  if (status === 'PENDING_PAYMENT' || status === 'PAID' || status === 'RESERVED') return 'warning';
  if (status === 'REJECTED' || status === 'CANCELLED' || status === 'EXPIRED') return 'error';
  return 'neutral';
}

/** Productos, montos y entrega de un pedido (comprador, tienda y backoffice). */
export function OrderLines({ order }: { order: PartsOrder }) {
  const { t } = useTranslation();
  const format = usePartsFormat();
  const date = useFormat('CRC');
  return (
    <>
      <ul className="m-parts-lines">
        {order.items.map((item) => (
          <li key={item.id} className="m-parts-line">
            <div className="m-parts-line__main">
              <span>
                {item.quantity} × {item.title}
              </span>{' '}
              <ConditionBadge condition={item.condition} />
              {item.install ? <span className="m-parts-chip">{t('parts.cart.install')}</span> : null}
              {item.alignment ? <span className="m-parts-chip">{t('parts.cart.alignment')}</span> : null}
            </div>
            <span className="m-parts-line__price">{format.price(item.lineProducts + item.lineServices)}</span>
          </li>
        ))}
      </ul>
      <dl className="m-parts-totals">
        <dt>{t('parts.orders.delivery')}</dt>
        <dd>
          {t('parts.deliveryOption.' + order.delivery)}
          {order.workshopName ? ' · ' + order.workshopName : ''}
        </dd>
        <dt>{t('parts.orders.preferredDate')}</dt>
        <dd>{date.date(order.preferredDate)}</dd>
        {order.shippingTotal > 0 ? (
          <>
            <dt>{t('parts.cart.shipping')}</dt>
            <dd>{format.price(order.shippingTotal)}</dd>
          </>
        ) : null}
        <dt className="m-parts-totals__total">{t('parts.orders.total')}</dt>
        <dd className="m-parts-totals__total">{format.price(order.total)}</dd>
      </dl>
    </>
  );
}

function OrderCard({ order }: { order: PartsOrder }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const action = useMyPartsOrderAction();
  const [returning, setReturning] = useState(false);
  const [reason, setReason] = useState('');
  const payUrl = order.status === 'PENDING_PAYMENT' ? safeCheckoutUrl(order.checkoutUrl, window.location.origin) : null;
  const cancellable = ['PENDING_PAYMENT', 'PAID', 'RESERVED'].includes(order.status);
  return (
    <article className="m-parts-box m-parts-order">
      <header className="m-parts-order__head">
        <div>
          <h2>
            {t('parts.orders.code')} {order.code}
          </h2>
          <p className="m-parts__sub">
            {t('parts.orders.placedAt', { date: format.dateTime(order.createdAt) })} · {order.storeName} ·{' '}
            {t('parts.orders.paymentMode.' + order.paymentMode)}
          </p>
        </div>
        <Badge tone={orderTone(order.status)}>{t('parts.orderStatus.' + order.status)}</Badge>
      </header>
      <OrderLines order={order} />
      {order.confirmBy && (order.status === 'PAID' || order.status === 'RESERVED') ? (
        <p className="m-parts__sub">{t('parts.orders.confirmBy', { date: format.dateTime(order.confirmBy) })}</p>
      ) : null}
      {order.storeNote ? (
        <p>
          <b>{t('parts.orders.storeNote')}:</b> {order.storeNote}
        </p>
      ) : null}
      {order.reason ? (
        <p>
          <b>{t('parts.orders.reason')}:</b> {order.reason}
        </p>
      ) : null}
      {order.refundRequested ? <p className="m-parts__sub">{t('parts.orders.refund')}</p> : null}
      {order.refundAmount !== null && order.refundAmount !== undefined ? (
        <p className="m-parts__sub" data-testid="order-refund-amount">
          {t('parts.orders.refundAmount', { amount: format.price(order.refundAmount) })}
        </p>
      ) : null}
      {order.packDiscountLost ? (
        <p className="m-parts__sub" data-testid="order-pack-discount-lost">
          {t('parts.orders.packDiscountLost', { amount: format.price(order.packDiscountLost) })}
        </p>
      ) : null}
      {order.returnRequestedAt ? (
        <p className="m-parts__sub">{t('parts.orders.returnRequested', { date: format.date(order.returnRequestedAt) })}</p>
      ) : order.returnable && order.returnUntil ? (
        <p className="m-parts__sub">{t('parts.orders.returnUntil', { date: format.dateTime(order.returnUntil) })}</p>
      ) : null}
      {['CONFIRMED', 'DELIVERED'].includes(order.status) && order.storePhone ? (
        <p className="m-parts__sub">
          {t('parts.orders.contactStore')}: {order.storePhone} · {order.storeAddress}
        </p>
      ) : null}
      <ErrorAlert error={action.error} />
      {returning ? (
        <div className="m-parts-order__return">
          <TextAreaField label={t('parts.orders.returnReason')} minLength={5} maxLength={500} rows={2} value={reason} onChange={(event) => setReason(event.target.value)} />
          <Button
            variant="secondary"
            loading={action.isPending}
            disabled={reason.trim().length < 5}
            onClick={() => action.mutate({ id: order.id, action: 'return', reason: reason.trim() }, { onSuccess: () => setReturning(false) })}
          >
            {t('parts.orders.requestReturn')}
          </Button>
        </div>
      ) : null}
      <div className="m-parts-card__actions">
        {payUrl ? (
          <a
            className="m-btn m-btn--primary m-btn--pill"
            href={payUrl}
            onClick={() => {
              if (order.chargeId) rememberPaymentReturn(order.chargeId, '/accesorios/pedidos');
            }}
          >
            {t('parts.orders.pay')}
          </a>
        ) : null}
        {cancellable ? (
          <Button
            variant="secondary"
            loading={action.isPending}
            onClick={() => {
              if (window.confirm(t('parts.orders.cancelConfirm'))) action.mutate({ id: order.id, action: 'cancel' });
            }}
          >
            {t('parts.orders.cancel')}
          </Button>
        ) : null}
        {order.returnable && !order.returnRequestedAt && !returning ? (
          <Button variant="secondary" onClick={() => setReturning(true)}>
            {t('parts.orders.requestReturn')}
          </Button>
        ) : null}
      </div>
    </article>
  );
}

export function MyOrdersPage() {
  const { t } = useTranslation();
  const orders = useMyPartsOrders();
  return (
    <div className="m-parts m-parts--narrow">
      <PageTitle subtitle={t('parts.product.returnPolicy')}>{t('parts.orders.title')}</PageTitle>
      {orders.isLoading ? (
        <Loading />
      ) : orders.error ? (
        <ErrorAlert error={orders.error} />
      ) : orders.data && orders.data.length > 0 ? (
        orders.data.map((order) => <OrderCard key={order.id} order={order} />)
      ) : (
        <EmptyState>
          {t('parts.orders.empty')} <Link to="/accesorios">{t('parts.cart.browse')}</Link>
        </EmptyState>
      )}
    </div>
  );
}
