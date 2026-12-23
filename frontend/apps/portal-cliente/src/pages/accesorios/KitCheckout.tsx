import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  commonDeliveries,
  orderTotals,
  removeFromCart,
  safeCheckoutUrl,
  usePartsProducts,
  usePlacePartsPurchase,
  type CartEntry,
  type CartLine,
  type DeliveryOption,
} from '@motoria/api';
import { Alert, Button, ErrorAlert, Loading, TextAreaField, TextField, useSignIn } from '@motoria/ui';
import { rememberPaymentReturn, withReturnTo } from '../payments/paymentReturn';
import { ConditionBadge, usePartsFormat } from './partsUi';
import { CartProductsRetry, cartProductState } from './cartProducts';

// add-accesorios-compatibles (diseño D5): un kit de Motoria con productos de varias tiendas se paga en UNA compra: un
// pedido por tienda y un solo cobro. Así el descuento del kit solo existe si el kit se compra completo.

const MINE = '/accesorios/pedidos';

function tomorrow(): string {
  const date = new Date(Date.now() + 24 * 3600 * 1000);
  return date.getFullYear() + '-' + String(date.getMonth() + 1).padStart(2, '0') + '-' + String(date.getDate()).padStart(2, '0');
}

export interface StoreGroup {
  storeId: string;
  storeName: string | null;
  entries: CartEntry[];
}

export function KitCheckout({ groups }: { groups: StoreGroup[] }) {
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const navigate = useNavigate();
  const format = usePartsFormat();
  const entries = groups.flatMap((group) => group.entries);
  const products = usePartsProducts(entries.map((entry) => entry.offerId));
  const place = usePlacePartsPurchase();
  const [chosen, setChosen] = useState<Record<string, DeliveryOption>>({});
  const [date, setDate] = useState(tomorrow());
  const [note, setNote] = useState('');

  if (products.some((query) => query.isLoading)) return <Loading />;
  // F15: un fallo temporal de consulta no es un producto retirado; se reintenta y solo bloquea el pago.
  const stateOf = new Map(entries.map((entry, index) => [entry.offerId, cartProductState(products[index]!)] as const));
  const failed = [...stateOf.values()].includes('failed');
  const offerOf = new Map(products.flatMap((query) => (query.data ? [[query.data.id, query.data] as const] : [])));
  const stores = groups.map((group) => {
    const lines: CartLine[] = group.entries.flatMap((entry) => {
      const offer = offerOf.get(entry.offerId);
      return offer && offer.status === 'ACTIVE'
        ? [{ offer, quantity: entry.quantity, install: entry.install, alignment: entry.alignment, kitId: entry.kitId, kitQuantity: entry.kitQuantity, kitDiscountPct: entry.kitDiscountPct }]
        : [];
    });
    // Sin taller aliado: esa opción pide elegir taller por tienda; se puede usar comprando suelto.
    const deliveries: DeliveryOption[] = commonDeliveries(lines.map((line) => line.offer)).filter((option) => option !== 'PARTNER_WORKSHOP');
    const delivery = chosen[group.storeId] && deliveries.includes(chosen[group.storeId]) ? chosen[group.storeId] : deliveries[0];
    return { group, lines, deliveries, delivery, totals: delivery ? orderTotals(lines, delivery) : null };
  });
  const blocked = failed || stores.some(
    (store) => !store.delivery || store.lines.length !== store.group.entries.length || store.lines.some((line) => line.quantity > line.offer.stock),
  );
  const total = stores.reduce((sum, store) => sum + (store.totals?.total ?? 0), 0);
  const discount = stores.reduce((sum, store) => sum + (store.totals?.discount ?? 0), 0);
  const kitName = entries.find((entry) => entry.kitName)?.kitName ?? '';

  const submit = () =>
    place.mutate(
      {
        orders: stores.map((store) => ({
          items: store.lines.map((line) => ({
            offerId: line.offer.id,
            quantity: line.quantity,
            install: store.delivery === 'STORE_INSTALL' && line.install && line.offer.installAtStore,
            alignment: store.delivery === 'STORE_INSTALL' && line.install && line.alignment && line.offer.tireSize !== null,
            kitId: line.kitId ?? null,
          })),
          delivery: store.delivery!,
          paymentMode: 'ONLINE' as const,
          preferredDate: date,
          note: note.trim() || null,
        })),
      },
      {
        onSuccess: (purchase) => {
          removeFromCart(
            entries.map((entry) => entry.offerId),
            true,
          );
          const chargeId = purchase.orders[0]?.chargeId;
          if (chargeId) rememberPaymentReturn(chargeId, MINE);
          const url = safeCheckoutUrl(purchase.checkoutUrl, window.location.origin);
          if (url && url.startsWith('/')) navigate(withReturnTo(url, MINE));
          else if (url) window.location.assign(url);
          else navigate(MINE);
        },
      },
    );

  return (
    <section className="m-parts-box m-parts-checkout m-fit-purchase" aria-label={t('parts.fit.purchase.title', { name: kitName })}>
      <h2>{t('parts.fit.purchase.title', { name: kitName })}</h2>
      <Alert tone="info">{t('parts.fit.purchase.hint', { count: groups.length })}</Alert>
      <CartProductsRetry products={products} />
      {stores.map((store) => (
        <div key={store.group.storeId} className="m-fit-purchase__store">
          <h3>
            {t('parts.cart.store')}: {store.group.storeName}
          </h3>
          <ul className="m-parts-lines">
            {store.group.entries.map((entry) => {
              const offer = offerOf.get(entry.offerId);
              return (
                <li key={entry.offerId} className="m-parts-line">
                  <div className="m-parts-line__main">
                    <Link to={'/accesorios/producto/' + entry.offerId}>{offer?.title ?? entry.title}</Link>
                    {offer ? <ConditionBadge condition={offer.condition} /> : null}
                    {stateOf.get(entry.offerId) === 'gone' ? <p className="m-parts-card__nofit">{t('parts.cart.unavailable')}</p> : null}
                    {stateOf.get(entry.offerId) === 'failed' ? <p className="m-parts-card__nofit">{t('parts.cart.loadFailedLine')}</p> : null}
                  </div>
                  <span>× {entry.quantity}</span>
                  <span className="m-parts-line__price">{offer ? format.price(offer.price * entry.quantity) : ''}</span>
                  <button type="button" className="m-btn m-btn--link" onClick={() => removeFromCart([entry.offerId])}>
                    {t('parts.cart.remove')}
                  </button>
                </li>
              );
            })}
          </ul>
          {store.deliveries.length === 0 ? (
            failed ? null : (
              <Alert tone="warning">{t('parts.cart.noDelivery')}</Alert>
            )
          ) : (
            <fieldset className="m-parts-filter">
              <legend>{t('parts.cart.delivery')}</legend>
              {store.deliveries.map((option) => (
                <label key={option} className="m-parts-filter__check">
                  <input
                    type="radio"
                    name={'kit-delivery-' + store.group.storeId}
                    checked={store.delivery === option}
                    onChange={() => setChosen((current) => ({ ...current, [store.group.storeId]: option }))}
                  />
                  <span>{t('parts.deliveryOption.' + option)}</span>
                </label>
              ))}
            </fieldset>
          )}
          {store.totals ? (
            <p className="m-parts__sub">
              {t('parts.fit.purchase.storeTotal', { total: format.price(store.totals.total) })}
              {store.totals.discount > 0 ? ' · ' + t('parts.fit.cartDiscount') + ' −' + format.price(store.totals.discount) : ''}
            </p>
          ) : null}
        </div>
      ))}
      <div className="m-parts-checkout__fields">
        <TextField label={t('parts.cart.date')} type="date" min={tomorrow()} value={date} onChange={(event) => setDate(event.target.value)} />
        <TextAreaField label={t('parts.cart.note')} maxLength={500} rows={2} value={note} onChange={(event) => setNote(event.target.value)} />
      </div>
      <dl className="m-parts-totals">
        {discount > 0 ? (
          <>
            <dt>{t('parts.fit.cartDiscount')}</dt>
            <dd>−{format.price(discount)}</dd>
          </>
        ) : null}
        <dt className="m-parts-totals__total">{t('parts.cart.total')}</dt>
        <dd className="m-parts-totals__total">{format.price(total)}</dd>
      </dl>
      <p className="m-parts__sub">{t('parts.cart.payOnlineHint')}</p>
      <ErrorAlert error={place.error} />
      {auth.isAuthenticated ? (
        <Button className="m-btn--pill m-btn--lg m-btn--accent" loading={place.isPending} disabled={blocked} onClick={submit}>
          {t('parts.fit.purchase.pay', { total: format.price(total) })}
        </Button>
      ) : (
        <Button className="m-btn--pill m-btn--lg" onClick={() => signIn()}>
          {t('parts.cart.signIn')}
        </Button>
      )}
    </section>
  );
}
