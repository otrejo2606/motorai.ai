import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  PROVINCES,
  cartByStore,
  commonDeliveries,
  kitPurchaseStores,
  orderTotals,
  removeFromCart,
  safeCheckoutUrl,
  updateCartEntry,
  useCart,
  usePartners,
  usePartsProducts,
  usePlacePartsOrder,
  type CartEntry,
  type CartLine,
  type DeliveryOption,
  type PartsOffer,
  type PartsOrder,
} from '@motoria/api';
import {
  Alert,
  Button,
  ComboboxField,
  ErrorAlert,
  Loading,
  PageTitle,
  SelectField,
  TextAreaField,
  TextField,
  useSignIn,
} from '@motoria/ui';
import { rememberPaymentReturn, withReturnTo } from '../payments/paymentReturn';
import { ConditionBadge, LegalNote, usePartsFormat } from './partsUi';
import { KitCheckout } from './KitCheckout';
import { CartProductsRetry, cartProductState } from './cartProducts';
import './accesorios.css';

const MINE = '/accesorios/pedidos';

function tomorrow(): string {
  const date = new Date(Date.now() + 24 * 3600 * 1000);
  return date.getFullYear() + '-' + String(date.getMonth() + 1).padStart(2, '0') + '-' + String(date.getDate()).padStart(2, '0');
}

/** Lo que el comprador necesita conservar de una reserva con pago en la tienda. */
interface PlacedOrder {
  id: string;
  code: string;
  storeName: string | null;
}

/**
 * Confirmación de las reservas con pago en la tienda (F14). Vive en la página, no en el pedido de cada tienda: al
 * reservar se vacían esas líneas del carrito y su StoreCheckout se desmonta, así que el resultado no puede ser suyo.
 */
function PlacedOrders({ orders }: { orders: PlacedOrder[] }) {
  const { t } = useTranslation();
  return (
    <>
      {orders.map((order) => (
        <Alert key={order.id} tone="success" title={t('parts.cart.placedTitle', { code: order.code })}>
          {order.storeName ? <p>{t('parts.cart.placedStore', { store: order.storeName })}</p> : null}
          <p>{t('parts.cart.placedNext')}</p>
          <p>
            {t('parts.cart.placedTrack')} <Link to={MINE}>{t('parts.navOrders')}</Link>.
          </p>
        </Alert>
      ))}
    </>
  );
}

/** El pedido de una tienda: entrega, fecha, taller aliado, forma de pago, totales y «Pagar». */
function StoreCheckout({
  storeName,
  entries,
  onPlaced,
}: {
  storeName: string | null;
  entries: CartEntry[];
  onPlaced: (order: PartsOrder) => void;
}) {
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const navigate = useNavigate();
  const format = usePartsFormat();
  const products = usePartsProducts(entries.map((entry) => entry.offerId));
  const place = usePlacePartsOrder();
  const [delivery, setDelivery] = useState<DeliveryOption | ''>('');
  const [date, setDate] = useState(tomorrow());
  const [province, setProvince] = useState('SAN_JOSE');
  const [workshopId, setWorkshopId] = useState('');
  const [payInStore, setPayInStore] = useState(false);
  const [note, setNote] = useState('');
  const partners = usePartners(province, '');

  if (products.some((query) => query.isLoading)) return <Loading />;
  // Cada producto: disponible, retirado (404 o inactivo) o sin consultar por un fallo temporal (F15).
  const states = products.map(cartProductState);
  const failed = states.includes('failed');
  const offers = products.map((query) => query.data ?? null);
  const lines: CartLine[] = entries.flatMap((entry, index) => {
    const offer = offers[index];
    return offer && offer.status === 'ACTIVE'
      ? [
          {
            offer,
            quantity: entry.quantity,
            install: entry.install,
            alignment: entry.alignment,
            kitId: entry.kitId,
            kitQuantity: entry.kitQuantity,
            kitDiscountPct: entry.kitDiscountPct,
          },
        ]
      : [];
  });
  const available = lines.map((line) => line.offer);
  const deliveries = commonDeliveries(available);
  const chosen: DeliveryOption | '' = delivery && deliveries.includes(delivery) ? delivery : deliveries[0] ?? '';
  const totals = chosen ? orderTotals(lines, chosen) : null;
  const storeAllowsInStore = available.some((offer) => offer.storePayInStore);
  const blocked = failed || lines.length !== entries.length || lines.some((line) => line.quantity > line.offer.stock);

  const submit = () => {
    if (!chosen) return;
    place.mutate(
      {
        items: lines.map((line) => ({
          offerId: line.offer.id,
          quantity: line.quantity,
          install: chosen === 'STORE_INSTALL' && line.install && line.offer.installAtStore,
          alignment: chosen === 'STORE_INSTALL' && line.install && line.alignment && line.offer.tireSize !== null,
          kitId: line.kitId ?? null,
        })),
        delivery: chosen,
        paymentMode: payInStore && storeAllowsInStore ? 'IN_STORE' : 'ONLINE',
        workshopId: chosen === 'PARTNER_WORKSHOP' ? workshopId || null : null,
        preferredDate: date,
        note: note.trim() || null,
      },
      {
        onSuccess: (order) => {
          // La confirmación se entrega a la página ANTES de vaciar las líneas: al vaciarlas este componente se desmonta.
          if (order.paymentMode === 'IN_STORE') onPlaced(order);
          removeFromCart(
            entries.map((entry) => entry.offerId),
            true,
          );
          if (order.paymentMode === 'IN_STORE') return;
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
    <section className="m-parts-box m-parts-checkout" aria-label={storeName ?? ''}>
      <h2>
        {t('parts.cart.store')}: {storeName}
      </h2>
      <ul className="m-parts-lines">
        {entries.map((entry, index) => {
          const offer: PartsOffer | null = offers[index];
          const ok = offer && offer.status === 'ACTIVE';
          const state = states[index];
          return (
            <li key={entry.offerId} className="m-parts-line">
              <div className="m-parts-line__main">
                <Link to={'/accesorios/producto/' + entry.offerId}>{offer?.title ?? entry.title}</Link>
                {offer ? <ConditionBadge condition={offer.condition} /> : null}
                {entry.kitId ? (
                  <span className="m-parts-chip m-parts-chip--fit">
                    {t('parts.fit.cartKit', { name: entry.kitName ?? '', pct: entry.kitDiscountPct ?? 0 })}
                  </span>
                ) : null}
                {state === 'gone' ? <p className="m-parts-card__nofit">{t('parts.cart.unavailable')}</p> : null}
                {state === 'failed' ? <p className="m-parts-card__nofit">{t('parts.cart.loadFailedLine')}</p> : null}
                {ok && offer.installAtStore && chosen === 'STORE_INSTALL' ? (
                  <div className="m-parts-line__opts">
                    <label className="m-parts-filter__check">
                      <input type="checkbox" checked={entry.install} onChange={() => updateCartEntry(entry.offerId, { install: !entry.install })} />
                      <span>
                        {t('parts.cart.install')} (+{format.price(offer.installPrice)})
                      </span>
                    </label>
                    {offer.tireSize && entry.install ? (
                      <label className="m-parts-filter__check">
                        <input type="checkbox" checked={entry.alignment} onChange={() => updateCartEntry(entry.offerId, { alignment: !entry.alignment })} />
                        <span>
                          {t('parts.cart.alignment')} (+{format.price(offer.alignmentPrice)})
                        </span>
                      </label>
                    ) : null}
                  </div>
                ) : null}
              </div>
              <input
                className="m-parts-line__qty"
                type="number"
                min={1}
                max={20}
                aria-label={t('parts.product.quantity')}
                value={entry.quantity}
                onChange={(event) => updateCartEntry(entry.offerId, { quantity: Number(event.target.value) || 1 })}
              />
              <span className="m-parts-line__price">{ok ? format.price(offer.price * entry.quantity) : ''}</span>
              <button type="button" className="m-btn m-btn--link" onClick={() => removeFromCart([entry.offerId])}>
                {t('parts.cart.remove')}
              </button>
            </li>
          );
        })}
      </ul>

      <CartProductsRetry products={products} />
      {deliveries.length === 0 ? (
        // Sin entregas conocidas por un fallo de consulta no se puede afirmar que «no hay entrega en común».
        failed ? null : (
          <Alert tone="warning">{t('parts.cart.noDelivery')}</Alert>
        )
      ) : (
        <div className="m-parts-checkout__form">
          <fieldset className="m-parts-filter">
            <legend>{t('parts.cart.delivery')}</legend>
            {deliveries.map((option) => (
              <label key={option} className="m-parts-filter__check">
                <input type="radio" name={'delivery-' + storeName} checked={chosen === option} onChange={() => setDelivery(option)} />
                <span>{t('parts.deliveryOption.' + option)}</span>
              </label>
            ))}
          </fieldset>
          <div className="m-parts-checkout__fields">
            <TextField label={t('parts.cart.date')} type="date" min={tomorrow()} value={date} onChange={(event) => setDate(event.target.value)} />
            {chosen === 'PARTNER_WORKSHOP' ? (
              <>
                <SelectField
                  label={t('parts.cart.workshopProvince')}
                  value={province}
                  options={PROVINCES.map((value) => ({ value, label: t('province.' + value) }))}
                  onChange={(event) => {
                    setProvince(event.target.value);
                    setWorkshopId('');
                  }}
                />
                <ComboboxField
                  label={t('parts.cart.workshop')}
                  value={workshopId}
                  hint={t('parts.cart.workshopHint')}
                  placeholder={partners.data?.items.length ? t('combobox.placeholder') : t('parts.cart.workshopNone')}
                  loading={partners.isLoading}
                  options={(partners.data?.items ?? []).map((partner) => ({ value: partner.id, label: partner.name + ' · ' + partner.address }))}
                  onChange={(event) => setWorkshopId(event.target.value)}
                />
              </>
            ) : null}
            <TextAreaField label={t('parts.cart.note')} maxLength={500} rows={2} value={note} onChange={(event) => setNote(event.target.value)} />
          </div>
          <fieldset className="m-parts-filter">
            <legend>{t('parts.cart.payment')}</legend>
            <label className="m-parts-filter__check">
              <input type="radio" name={'pay-' + storeName} checked={!payInStore || !storeAllowsInStore} onChange={() => setPayInStore(false)} />
              <span>{t('parts.cart.payOnline')}</span>
            </label>
            {storeAllowsInStore ? (
              <label className="m-parts-filter__check">
                <input type="radio" name={'pay-' + storeName} checked={payInStore} onChange={() => setPayInStore(true)} />
                <span>{t('parts.cart.payInStore')}</span>
              </label>
            ) : null}
            {!payInStore || !storeAllowsInStore ? <p className="m-parts__sub">{t('parts.cart.payOnlineHint')}</p> : null}
          </fieldset>
          {totals ? (
            <dl className="m-parts-totals">
              <dt>{t('parts.cart.products')}</dt>
              <dd>{format.price(totals.products)}</dd>
              {totals.services > 0 ? (
                <>
                  <dt>{t('parts.cart.services')}</dt>
                  <dd>{format.price(totals.services)}</dd>
                </>
              ) : null}
              {chosen === 'SHIPPING' ? (
                <>
                  <dt>{t('parts.cart.shipping')}</dt>
                  <dd>{format.price(totals.shipping)}</dd>
                </>
              ) : null}
              {totals.discount > 0 ? (
                <>
                  <dt>{t('parts.fit.cartDiscount')}</dt>
                  <dd>−{format.price(totals.discount)}</dd>
                </>
              ) : null}
              <dt className="m-parts-totals__total">{t('parts.cart.total')}</dt>
              <dd className="m-parts-totals__total">{format.price(totals.total)}</dd>
            </dl>
          ) : null}
          <p className="m-parts__sub">{t('parts.product.returnPolicy')}</p>
          <ErrorAlert error={place.error} />
          {auth.isAuthenticated ? (
            <Button
              className="m-btn--pill m-btn--lg m-btn--accent"
              loading={place.isPending}
              disabled={blocked || !chosen || (chosen === 'PARTNER_WORKSHOP' && !workshopId)}
              onClick={submit}
            >
              {payInStore && storeAllowsInStore ? t('parts.cart.reserve') : t('parts.cart.pay', { total: totals ? format.price(totals.total) : '' })}
            </Button>
          ) : (
            <Button className="m-btn--pill m-btn--lg" onClick={() => signIn()}>
              {t('parts.cart.signIn')}
            </Button>
          )}
        </div>
      )}
    </section>
  );
}

export function CartPage() {
  const { t } = useTranslation();
  const cart = useCart();
  const groups = cartByStore(cart);
  // add-accesorios-compatibles: las tiendas de un kit de varias tiendas se pagan juntas (un cobro).
  const together = kitPurchaseStores(cart);
  const kitGroups = groups.filter((group) => together.has(group.storeId));
  const single = groups.filter((group) => !together.has(group.storeId));
  const [placed, setPlaced] = useState<PlacedOrder[]>([]);
  const onPlaced = (order: PartsOrder) =>
    setPlaced((current) => [...current, { id: order.id, code: order.code, storeName: order.storeName }]);
  return (
    <div className="m-parts m-parts--narrow">
      <PageTitle subtitle={groups.length > 1 ? t('parts.cart.perStore') : undefined}>{t('parts.cart.title')}</PageTitle>
      <PlacedOrders orders={placed} />
      {groups.length === 0 ? (
        <div className="m-parts-box">
          <p>{placed.length > 0 ? t('parts.cart.emptyAfterOrder') : t('parts.cart.empty')}</p>
          <Link className="m-btn m-btn--primary m-btn--pill" to="/accesorios">
            {t('parts.cart.browse')}
          </Link>
        </div>
      ) : (
        <>
          {kitGroups.length > 0 ? <KitCheckout groups={kitGroups} /> : null}
          {single.map((group) => (
            <StoreCheckout key={group.storeId} storeName={group.storeName} entries={group.entries} onPlaced={onPlaced} />
          ))}
        </>
      )}
      <LegalNote />
    </div>
  );
}
