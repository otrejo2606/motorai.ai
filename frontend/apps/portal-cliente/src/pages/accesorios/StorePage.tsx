import { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  ORDER_STATUSES,
  OFFER_CSV_TEMPLATE,
  PROVINCES,
  STORE_KINDS,
  saveBlob,
  useApplyStore,
  useImportStoreOffers,
  useMyPartsStore,
  useMyStoreApplications,
  usePauseStoreOffer,
  useSaveMyPartsStore,
  useStoreOffers,
  useStoreOrderAction,
  useStoreOrders,
  useStorePendingAccount,
  useStoreSettlementCsv,
  useStoreSettlements,
  type LedgerLine,
  type OrderStatus,
  type PartsOffer,
  type PartsOrder,
  type PartsStore,
  type StoreKind,
  type StoreOrderAction,
  type StoreProfileRequest,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  CheckboxField,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  SelectField,
  TextAreaField,
  TextField,
  useFormat,
} from '@motoria/ui';
import { OrderLines, orderTone } from './MyOrdersPage';
import { ConditionBadge, usePartsFormat } from './partsUi';
import { StoreProductForm } from './StoreProductForm';
import './accesorios.css';

const TABS = ['summary', 'products', 'orders', 'account', 'settings'] as const;
type Tab = (typeof TABS)[number];

function profileOf(store: PartsStore | null): StoreProfileRequest {
  return {
    name: store?.name ?? '',
    legalName: store?.legalName ?? '',
    legalId: store?.legalId ?? '',
    kind: store?.kind ?? 'MIXED',
    province: store?.province ?? 'SAN_JOSE',
    canton: store?.canton ?? '',
    address: store?.address ?? '',
    phone: store?.phone ?? '',
    email: store?.email ?? '',
    bankAccount: store?.bankAccount ?? '',
  };
}

/** Datos de la tienda (solicitud y ajustes). */
export function StoreProfileFields({ value, onChange }: { value: StoreProfileRequest; onChange: (value: StoreProfileRequest) => void }) {
  const { t } = useTranslation();
  const set = (patch: Partial<StoreProfileRequest>) => onChange({ ...value, ...patch });
  return (
    <div className="m-parts-form">
      <div className="m-parts-form__row">
        <TextField label={t('parts.storeForm.name')} required maxLength={120} value={value.name} onChange={(event) => set({ name: event.target.value })} />
        <TextField label={t('parts.storeForm.legalName')} required maxLength={200} value={value.legalName} onChange={(event) => set({ legalName: event.target.value })} />
        <TextField label={t('parts.storeForm.legalId')} required maxLength={40} value={value.legalId} onChange={(event) => set({ legalId: event.target.value })} />
        <SelectField
          label={t('parts.storeForm.kind')}
          value={value.kind}
          options={STORE_KINDS.map((kind) => ({ value: kind, label: t('parts.storeKind.' + kind) }))}
          onChange={(event) => set({ kind: event.target.value as StoreKind })}
        />
      </div>
      <div className="m-parts-form__row">
        <SelectField
          label={t('parts.storeForm.province')}
          value={value.province}
          options={PROVINCES.map((province) => ({ value: province, label: t('province.' + province) }))}
          onChange={(event) => set({ province: event.target.value })}
        />
        <TextField label={t('parts.storeForm.canton')} required maxLength={60} value={value.canton} onChange={(event) => set({ canton: event.target.value })} />
        <TextField label={t('parts.storeForm.address')} required maxLength={300} value={value.address} onChange={(event) => set({ address: event.target.value })} />
      </div>
      <div className="m-parts-form__row">
        <TextField label={t('parts.storeForm.phone')} required maxLength={30} value={value.phone} onChange={(event) => set({ phone: event.target.value })} />
        <TextField label={t('parts.storeForm.email')} required type="email" maxLength={200} value={value.email} onChange={(event) => set({ email: event.target.value })} />
        <TextField
          label={t('parts.storeForm.bankAccount')}
          hint={t('parts.storeForm.bankAccountHint')}
          maxLength={34}
          value={value.bankAccount ?? ''}
          onChange={(event) => set({ bankAccount: event.target.value.toUpperCase().replace(/\s/g, '') })}
        />
      </div>
    </div>
  );
}

function Summary({ store, onTab }: { store: PartsStore; onTab: (tab: Tab) => void }) {
  const { t } = useTranslation();
  const format = usePartsFormat();
  const orders = useStoreOrders('');
  const pending = useStorePendingAccount();
  const open = orders.data ?? [];
  const toConfirm = open.filter((order) => order.status === 'PAID' || order.status === 'RESERVED').length;
  const toDeliver = open.filter((order) => order.status === 'CONFIRMED').length;
  return (
    <div className="m-parts-stats">
      <button type="button" className="m-parts-stat" onClick={() => onTab('products')}>
        <span>{t('parts.store.activeOffers')}</span>
        <b>{store.activeOffers}</b>
      </button>
      <button type="button" className="m-parts-stat" onClick={() => onTab('orders')}>
        <span>{t('parts.store.toConfirm')}</span>
        <b>{toConfirm}</b>
      </button>
      <button type="button" className="m-parts-stat" onClick={() => onTab('orders')}>
        <span>{t('parts.store.toDeliver')}</span>
        <b>{toDeliver}</b>
      </button>
      <button type="button" className="m-parts-stat" onClick={() => onTab('account')}>
        <span>{t('parts.store.pendingNet')}</span>
        <b>{format.price(pending.data?.netAmount ?? 0)}</b>
      </button>
    </div>
  );
}

function Products({ store }: { store: PartsStore }) {
  const { t } = useTranslation();
  const format = usePartsFormat();
  const offers = useStoreOffers();
  const pause = usePauseStoreOffer();
  const importer = useImportStoreOffers();
  const [editing, setEditing] = useState<PartsOffer | null | undefined>(undefined);
  const [csv, setCsv] = useState('');
  const [showImport, setShowImport] = useState(false);
  return (
    <section>
      <div className="m-parts-toolbar">
        <Button onClick={() => setEditing(null)}>{t('parts.store.newProduct')}</Button>
        <Button variant="secondary" onClick={() => setShowImport(!showImport)}>
          {t('parts.store.importCsv')}
        </Button>
      </div>
      {showImport ? (
        <div className="m-parts-box m-parts-import">
          <Button variant="link" onClick={() => saveBlob(new Blob([OFFER_CSV_TEMPLATE], { type: 'text/csv' }), 'plantilla-productos.csv')}>
            {t('parts.store.template')}
          </Button>
          <input
            type="file"
            accept=".csv,text/csv"
            onChange={async (event) => {
              const file = event.target.files?.[0];
              if (file) setCsv(await file.text());
            }}
          />
          <div className="m-parts-card__actions">
            <Button variant="secondary" disabled={!csv} loading={importer.isPending} onClick={() => importer.mutate({ csv, apply: false })}>
              {t('parts.store.validate')}
            </Button>
            <Button disabled={!csv} loading={importer.isPending} onClick={() => importer.mutate({ csv, apply: true })}>
              {t('parts.store.apply')}
            </Button>
          </div>
          <ErrorAlert error={importer.error} />
          {importer.data ? (
            <>
              <Alert tone={importer.data.rejected ? 'warning' : 'success'} title={importer.data.applied ? t('parts.store.importApplied') : undefined}>
                {t('parts.store.importResult', { created: importer.data.created, updated: importer.data.updated, rejected: importer.data.rejected })}
              </Alert>
              <ul className="m-parts-import__rows">
                {importer.data.rows
                  .filter((row) => row.errors.length > 0)
                  .map((row) => (
                    <li key={row.line}>
                      #{row.line} {row.sku}: {row.errors.map((error) => t('errors.' + error.split(':')[0], error) + (error.includes(':') ? ' (' + error.split(':').slice(1).join(':') + ')' : '')).join('; ')}
                    </li>
                  ))}
              </ul>
            </>
          ) : null}
        </div>
      ) : null}
      {offers.isLoading ? (
        <Loading />
      ) : offers.error ? (
        <ErrorAlert error={offers.error} />
      ) : (
        <table className="m-parts-table">
          <thead>
            <tr>
              <th>{t('parts.store.form.line')}</th>
              <th>{t('parts.store.form.category')}</th>
              <th>{t('parts.store.form.condition')}</th>
              <th>{t('parts.store.form.price')}</th>
              <th>{t('parts.store.form.stock')}</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {(offers.data ?? []).map((offer) => (
              <tr key={offer.id}>
                <td>
                  <b>{offer.title}</b>
                  {offer.sku ? <div className="m-parts__sub">{offer.sku}</div> : null}
                  {offer.status === 'BLOCKED' ? <div className="m-parts-card__nofit">{t('parts.store.blocked', { note: offer.moderationNote ?? '' })}</div> : null}
                </td>
                <td>{offer.categoryName}</td>
                <td>
                  <ConditionBadge condition={offer.condition} />
                </td>
                <td>{format.price(offer.price)}</td>
                <td>{offer.stock}</td>
                <td className="m-parts-table__actions">
                  <Badge tone={offer.status === 'ACTIVE' ? 'success' : offer.status === 'BLOCKED' ? 'error' : 'neutral'}>{t('parts.store.status.' + offer.status)}</Badge>
                  <Button variant="link" onClick={() => setEditing(offer)}>
                    {t('parts.store.edit')}
                  </Button>
                  {offer.status !== 'BLOCKED' ? (
                    <Button variant="link" onClick={() => pause.mutate({ id: offer.id, paused: offer.status === 'ACTIVE' })}>
                      {offer.status === 'ACTIVE' ? t('parts.store.pause') : t('parts.store.activate')}
                    </Button>
                  ) : null}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {editing !== undefined ? <StoreProductForm offer={editing} store={store} onClose={() => setEditing(undefined)} /> : null}
    </section>
  );
}

function StoreOrderCard({ order }: { order: PartsOrder }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const action = useStoreOrderAction();
  const [mode, setMode] = useState<StoreOrderAction | null>(null);
  const [textValue, setTextValue] = useState('');
  const run = (name: StoreOrderAction, body?: unknown) => action.mutate({ id: order.id, action: name, body }, { onSuccess: () => setMode(null) });
  const waiting = order.status === 'PAID' || order.status === 'RESERVED';
  return (
    <article className="m-parts-box m-parts-order">
      <header className="m-parts-order__head">
        <div>
          <h3>
            {order.code} · {order.buyerName}
          </h3>
          <p className="m-parts__sub">
            {format.dateTime(order.createdAt)} · {t('parts.orders.paymentMode.' + order.paymentMode)} · {order.buyerPhone} · {order.buyerEmail}
          </p>
        </div>
        <Badge tone={orderTone(order.status)}>{t('parts.orderStatus.' + order.status)}</Badge>
      </header>
      <OrderLines order={order} />
      {order.buyerNote ? <p>«{order.buyerNote}»</p> : null}
      {waiting && order.confirmBy ? <Alert tone="warning">{t('parts.store.orders.confirmBy', { date: format.dateTime(order.confirmBy) })}</Alert> : null}
      {order.returnRequestedAt && order.status === 'DELIVERED' ? <Alert tone="warning">{t('parts.store.orders.returnRequested', { reason: order.returnReason ?? '' })}</Alert> : null}
      {mode ? (
        <div className="m-parts-order__return">
          <TextAreaField
            label={mode === 'reject' || mode === 'cancel' ? t('parts.store.orders.reason') : t('parts.store.orders.note')}
            maxLength={500}
            rows={2}
            value={textValue}
            onChange={(event) => setTextValue(event.target.value)}
          />
          <Button
            loading={action.isPending}
            disabled={(mode === 'reject' || mode === 'cancel') && textValue.trim().length < 5}
            onClick={() => run(mode, mode === 'reject' || mode === 'cancel' ? { reason: textValue.trim() } : { note: textValue.trim() || null })}
          >
            {t('parts.store.orders.' + mode)}
          </Button>
          <Button variant="secondary" onClick={() => setMode(null)}>
            {t('common.back')}
          </Button>
        </div>
      ) : null}
      <ErrorAlert error={action.error} />
      <div className="m-parts-card__actions">
        {waiting && !mode ? (
          <>
            <Button onClick={() => setMode('confirm')}>{t('parts.store.orders.confirm')}</Button>
            <Button variant="secondary" onClick={() => setMode('reject')}>
              {t('parts.store.orders.reject')}
            </Button>
          </>
        ) : null}
        {order.status === 'CONFIRMED' && !mode ? (
          <>
            <Button onClick={() => setMode('deliver')}>{t('parts.store.orders.deliver')}</Button>
            <Button variant="secondary" onClick={() => setMode('cancel')}>
              {t('parts.store.orders.cancel')}
            </Button>
          </>
        ) : null}
        {order.returnRequestedAt && order.status === 'DELIVERED' ? (
          <>
            <Button loading={action.isPending} onClick={() => run('return', { accept: true })}>
              {t('parts.store.orders.acceptReturn')}
            </Button>
            <Button variant="secondary" loading={action.isPending} onClick={() => run('return', { accept: false })}>
              {t('parts.store.orders.denyReturn')}
            </Button>
          </>
        ) : null}
      </div>
    </article>
  );
}

function Orders() {
  const { t } = useTranslation();
  const [status, setStatus] = useState<OrderStatus | ''>('');
  const orders = useStoreOrders(status);
  return (
    <section>
      <div className="m-parts-toolbar">
        <SelectField
          label={t('parts.store.orders.filter')}
          value={status}
          options={[{ value: '', label: t('parts.store.orders.all') }, ...ORDER_STATUSES.map((value) => ({ value, label: t('parts.orderStatus.' + value) }))]}
          onChange={(event) => setStatus(event.target.value as OrderStatus | '')}
        />
      </div>
      {orders.isLoading ? (
        <Loading />
      ) : orders.error ? (
        <ErrorAlert error={orders.error} />
      ) : orders.data?.length ? (
        orders.data.map((order) => <StoreOrderCard key={order.id} order={order} />)
      ) : (
        <EmptyState>{t('parts.store.orders.empty')}</EmptyState>
      )}
    </section>
  );
}

export function LedgerTable({ lines }: { lines: LedgerLine[] }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  return (
    <table className="m-parts-table">
      <thead>
        <tr>
          <th>{t('parts.settlement.order')}</th>
          <th>{t('parts.settlement.date')}</th>
          <th>{t('parts.settlement.movement')}</th>
          <th>{t('parts.settlement.base')}</th>
          <th>{t('parts.settlement.rate')}</th>
          <th>{t('parts.settlement.amount')}</th>
        </tr>
      </thead>
      <tbody>
        {lines.map((line) => (
          <tr key={line.id}>
            <td>{line.orderCode}</td>
            <td>{format.date(line.accruedAt)}</td>
            <td>{t('parts.ledgerKind.' + line.kind)}</td>
            <td>{format.price(line.baseAmount)}</td>
            <td>{line.ratePct === null ? '' : line.ratePct + ' %'}</td>
            <td className={line.amount < 0 ? 'm-parts-neg' : ''}>{format.price(line.amount)}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

function Account() {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const pending = useStorePendingAccount();
  const settlements = useStoreSettlements();
  const csv = useStoreSettlementCsv('store');
  return (
    <section>
      <Alert tone="info">{t('parts.store.account.policy')}</Alert>
      <h2 className="m-parts__h2">{t('parts.store.account.pending')}</h2>
      {pending.data && pending.data.lines.length > 0 ? (
        <>
          <LedgerTable lines={pending.data.lines} />
          <p>
            <b>
              {t('parts.settlement.net')}: {format.price(pending.data.netAmount)}
            </b>
          </p>
        </>
      ) : (
        <EmptyState>{t('parts.store.account.pendingEmpty')}</EmptyState>
      )}
      <h2 className="m-parts__h2">{t('parts.store.account.settlements')}</h2>
      {settlements.data?.length ? (
        <table className="m-parts-table">
          <thead>
            <tr>
              <th>{t('parts.settlement.period')}</th>
              <th>{t('parts.settlement.sales')}</th>
              <th>{t('parts.settlement.commission')}</th>
              <th>{t('parts.settlement.refunds')}</th>
              <th>{t('parts.settlement.net')}</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {settlements.data.map((settlement) => (
              <tr key={settlement.id}>
                <td>
                  {format.date(settlement.from)} – {format.date(settlement.to)}
                </td>
                <td>{format.price(settlement.salesTotal)}</td>
                <td>{format.price(-settlement.commissionTotal)}</td>
                <td>{format.price(-settlement.refundsTotal)}</td>
                <td>
                  <b>{format.price(settlement.netAmount)}</b>
                </td>
                <td className="m-parts-table__actions">
                  <Badge tone={settlement.status === 'PAID' || settlement.status === 'COLLECTED' ? 'success' : 'warning'}>{t('parts.settlement.status.' + settlement.status)}</Badge>
                  {settlement.transferReference ? (
                    <span className="m-parts__sub">{t('parts.settlement.transfer', { reference: settlement.transferReference, date: format.date(settlement.transferDate) })}</span>
                  ) : null}
                  <Button
                    variant="link"
                    onClick={() => csv.mutate(settlement.id, { onSuccess: (blob) => saveBlob(blob, 'liquidacion-tienda-' + settlement.period + '.csv') })}
                  >
                    {t('parts.store.account.download')}
                  </Button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : (
        <EmptyState>{t('parts.store.account.settlementsEmpty')}</EmptyState>
      )}
    </section>
  );
}

function Settings({ store }: { store: PartsStore }) {
  const { t } = useTranslation();
  const save = useSaveMyPartsStore();
  const [profile, setProfile] = useState(() => profileOf(store));
  const [payInStore, setPayInStore] = useState(store.payInStore);
  return (
    <section className="m-parts-box">
      <StoreProfileFields value={profile} onChange={setProfile} />
      <CheckboxField label={t('parts.store.settings.payInStore')} checked={payInStore} onChange={() => setPayInStore(!payInStore)} />
      <p className="m-parts__sub">{t('parts.store.settings.payInStoreHint')}</p>
      <ErrorAlert error={save.error} />
      {save.isSuccess ? <Alert tone="success">{t('parts.store.settings.saved')}</Alert> : null}
      <Button loading={save.isPending} onClick={() => save.mutate({ profile: { ...profile, bankAccount: profile.bankAccount || null }, payInStore })}>
        {t('parts.store.settings.save')}
      </Button>
    </section>
  );
}

/** Panel de una tienda aliada (rol STORE): productos, pedidos, cuenta con Motoria y datos. */
export function StorePage() {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const store = useMyPartsStore();
  const tabParam = params.get('tab');
  const tab: Tab = tabParam === 'pedidos' ? 'orders' : (TABS as readonly string[]).includes(tabParam ?? '') ? (tabParam as Tab) : 'summary';
  const go = (next: Tab) => setParams(next === 'summary' ? {} : { tab: next === 'orders' ? 'pedidos' : next });
  if (store.isLoading) return <Loading />;
  if (store.error || !store.data) {
    return (
      <div className="m-parts m-parts--narrow">
        <PageTitle>{t('parts.store.title')}</PageTitle>
        <ErrorAlert error={store.error} />
        <Link to="/tienda/solicitud">{t('parts.navApply')}</Link>
      </div>
    );
  }
  return (
    <div className="m-parts">
      <PageTitle subtitle={store.data.name + ' · ' + t('parts.storeStatus.' + store.data.status)}>{t('parts.store.title')}</PageTitle>
      {store.data.status === 'SUSPENDED' ? <Alert tone="error">{t('parts.store.suspended', { reason: store.data.suspensionReason ?? '' })}</Alert> : null}
      <nav className="m-parts-tabs" role="tablist">
        {TABS.map((item) => (
          <button key={item} type="button" role="tab" aria-selected={tab === item} className={'m-parts-tab' + (tab === item ? ' m-parts-tab--on' : '')} onClick={() => go(item)}>
            {t('parts.store.tabs.' + item)}
          </button>
        ))}
      </nav>
      {tab === 'summary' ? <Summary store={store.data} onTab={go} /> : null}
      {tab === 'products' ? <Products store={store.data} /> : null}
      {tab === 'orders' ? <Orders /> : null}
      {tab === 'account' ? <Account /> : null}
      {tab === 'settings' ? <Settings store={store.data} /> : null}
    </div>
  );
}

/** «Venda en Motoria»: solicitud de una tienda aliada (queda en revisión del backoffice). */
export function StoreApplyPage() {
  const { t } = useTranslation();
  const apply = useApplyStore();
  const mine = useMyStoreApplications();
  const [profile, setProfile] = useState(() => profileOf(null));
  return (
    <div className="m-parts m-parts--narrow">
      <PageTitle subtitle={t('parts.apply.subtitle')}>{t('parts.apply.title')}</PageTitle>
      <Alert tone="info">{t('parts.apply.commissions')}</Alert>
      {mine.data?.length ? (
        <section className="m-parts-box">
          <h2>{t('parts.apply.mine')}</h2>
          <ul>
            {mine.data.map((store) => (
              <li key={store.id}>
                {store.name} · {t('parts.storeStatus.' + store.status)}
                {store.status === 'ACTIVE' ? (
                  <>
                    {' · '}
                    <Link to="/tienda">{t('parts.navStore')}</Link>
                  </>
                ) : null}
              </li>
            ))}
          </ul>
        </section>
      ) : null}
      {apply.isSuccess ? (
        <Alert tone="success">{t('parts.apply.sent')}</Alert>
      ) : (
        <section className="m-parts-box">
          <StoreProfileFields value={profile} onChange={setProfile} />
          <ErrorAlert error={apply.error} />
          <Button loading={apply.isPending} onClick={() => apply.mutate({ ...profile, bankAccount: profile.bankAccount || null })}>
            {t('parts.apply.send')}
          </Button>
        </section>
      )}
    </div>
  );
}
