import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  ATTRIBUTE_TYPES,
  CATEGORY_ICONS,
  OFFER_STATUSES,
  ORDER_STATUSES,
  PRODUCT_CONDITIONS,
  STORE_STATUSES,
  readFileBase64,
  recentSettlementPeriods,
  saveBlob,
  useAdminOfferAction,
  useAdminPartsBrands,
  useAdminPartsCategories,
  useAdminPartsOffers,
  useAdminPartsOrderAction,
  useAdminPartsOrders,
  useAdminPartsStores,
  useAdminStoreAction,
  useAdminStoreSettlement,
  useAdminStoreSettlements,
  useGenerateStoreSettlements,
  useMarkStoreSettlementPaid,
  usePartsSummary,
  useSavePartsBrand,
  useSavePartsCategory,
  useStoreSettlementCsv,
  useSwitchPartsBrandLogo,
  useUploadPartsBrandLogo,
  type AttributeDef,
  type AttributeType,
  type OfferStatus,
  type OrderStatus,
  type PartsBrand,
  type PartsCategory,
  type PartsStore,
  type ProductCondition,
  type SaveCategoryRequest,
  type StoreSettlement,
  type StoreStatus,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  CheckboxField,
  ComboboxField,
  Dialog,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  TextAreaField,
  TextField,
  useFormat,
} from '@motoria/ui';
import { FitAdmin } from './FitAdmin';
import './parts.css';

// Backoffice de «Accesorios y repuestos» (add-marketplace-accesorios): categorías con su esquema de características,
// tiendas aliadas y sus comisiones, productos (bloqueo y patrocinio), marcas con logo, pedidos (devolución y reembolso)
// y la liquidación quincenal con el registro de la transferencia a cada tienda.

const TABS = ['summary', 'categories', 'stores', 'offers', 'brands', 'orders', 'settlements', 'fit'] as const;
type Tab = (typeof TABS)[number];

function useName() {
  const { i18n } = useTranslation();
  return (category: Pick<PartsCategory, 'nameEs' | 'nameEn'> | undefined, fallback = '') =>
    category ? (i18n.language === 'en' ? category.nameEn : category.nameEs) : fallback;
}

function Summary() {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const summary = usePartsSummary();
  if (summary.isLoading) return <Loading />;
  if (!summary.data) return <ErrorAlert error={summary.error} />;
  const data = summary.data;
  const items: [string, string | number][] = [
    ['pendingStores', data.pendingStores],
    ['activeStores', data.activeStores],
    ['activeOffers', data.activeOffers],
    ['openOrders', data.openOrders],
    ['completedOrders', data.completedOrders],
    ['pendingCommission', format.price(data.pendingCommission)],
  ];
  return (
    <>
      <div className="m-bo-parts-stats">
        {items.map(([key, value]) => (
          <div key={key} className="m-bo-parts-stat">
            <span>{t('parts.admin.summary.' + key)}</span>
            <b>{value}</b>
          </div>
        ))}
      </div>
      <p className="m-text-muted">{t('parts.admin.summary.lastClosed', { period: data.lastClosedPeriod })}</p>
    </>
  );
}

function emptyCategory(): SaveCategoryRequest {
  return {
    code: '',
    parentCode: null,
    nameEs: '',
    nameEn: '',
    icon: 'box',
    sortOrder: 100,
    active: true,
    installable: false,
    tireSizing: false,
    conditions: ['NEW', 'REFURBISHED'],
    commissionPct: null,
    attributes: [],
    tiveMatch: null,
  };
}

function CategoryDialog({
  category,
  all,
  isAdmin,
  onClose,
}: {
  category: PartsCategory | null;
  all: PartsCategory[];
  isAdmin: boolean;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const name = useName();
  const save = useSavePartsCategory();
  const [draft, setDraft] = useState<SaveCategoryRequest>(() =>
    category
      ? {
          code: category.code,
          parentCode: category.parentCode,
          nameEs: category.nameEs,
          nameEn: category.nameEn,
          icon: category.icon,
          sortOrder: category.sortOrder,
          active: category.active,
          installable: category.installable,
          tireSizing: category.tireSizing,
          conditions: category.conditions,
          commissionPct: category.commissionPct,
          attributes: category.attributes,
          tiveMatch: category.tiveMatch,
        }
      : emptyCategory(),
  );
  const set = (patch: Partial<SaveCategoryRequest>) => setDraft((current) => ({ ...current, ...patch }));
  const setAttr = (index: number, patch: Partial<AttributeDef>) =>
    set({ attributes: draft.attributes.map((attr, item) => (item === index ? { ...attr, ...patch } : attr)) });
  return (
    <Dialog
      open
      size="wide"
      title={category ? t('parts.admin.categories.edit') : t('parts.admin.categories.new')}
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            {t('parts.store.form.cancel')}
          </Button>
          <Button loading={save.isPending} onClick={() => save.mutate({ id: category?.id, body: draft }, { onSuccess: onClose })}>
            {t('parts.admin.categories.save')}
          </Button>
        </>
      }
    >
      <div className="m-form">
        <div className="m-form-grid">
          <TextField label={t('parts.admin.categories.code')} disabled={Boolean(category)} maxLength={40} value={draft.code ?? ''} onChange={(event) => set({ code: event.target.value.toLowerCase() })} />
          <ComboboxField
            label={t('parts.admin.categories.parent')}
            value={draft.parentCode ?? ''}
            placeholder={t('parts.admin.categories.noParent')}
            options={all.filter((item) => item.parentCode === null && item.code !== draft.code).map((item) => ({ value: item.code, label: name(item) }))}
            onChange={(event) => set({ parentCode: event.target.value || null })}
          />
          <TextField label={t('parts.admin.categories.nameEs')} maxLength={80} value={draft.nameEs} onChange={(event) => set({ nameEs: event.target.value })} />
          <TextField label={t('parts.admin.categories.nameEn')} maxLength={80} value={draft.nameEn} onChange={(event) => set({ nameEn: event.target.value })} />
          <ComboboxField
            label={t('parts.admin.categories.icon')}
            value={draft.icon}
            options={CATEGORY_ICONS.map((icon) => ({ value: icon, label: t('parts.icon.' + icon) }))}
            onChange={(event) => set({ icon: event.target.value })}
          />
          <TextField label={t('parts.admin.categories.sortOrder')} inputMode="numeric" value={String(draft.sortOrder)} onChange={(event) => set({ sortOrder: Number(event.target.value.replace(/\D/g, '')) || 0 })} />
          <TextField
            label={t('parts.admin.categories.commission')}
            hint={t('parts.admin.categories.commissionHint', { pct: 10 })}
            inputMode="decimal"
            value={draft.commissionPct === null ? '' : String(draft.commissionPct)}
            disabled={!isAdmin}
            onChange={(event) => set({ commissionPct: event.target.value.trim() === '' ? null : Number(event.target.value.replace(',', '.')) })}
          />
          <TextField
            label={t('parts.admin.categories.tiveMatch')}
            hint={t('parts.admin.categories.tiveMatchHint')}
            maxLength={200}
            value={draft.tiveMatch ?? ''}
            onChange={(event) => set({ tiveMatch: event.target.value || null })}
          />
        </div>
        <div className="m-actions">
          <CheckboxField label={t('parts.admin.categories.active')} checked={draft.active} onChange={() => set({ active: !draft.active })} />
          <CheckboxField label={t('parts.admin.categories.installable')} checked={draft.installable} onChange={() => set({ installable: !draft.installable })} />
          <CheckboxField label={t('parts.admin.categories.tireSizing')} checked={draft.tireSizing} onChange={() => set({ tireSizing: !draft.tireSizing })} />
        </div>
        <fieldset className="m-bo-parts-fieldset">
          <legend>{t('parts.admin.categories.conditions')}</legend>
          {PRODUCT_CONDITIONS.map((condition) => (
            <CheckboxField
              key={condition}
              label={t('parts.condition.' + condition)}
              checked={draft.conditions.includes(condition)}
              onChange={() =>
                set({
                  conditions: draft.conditions.includes(condition)
                    ? draft.conditions.filter((item) => item !== condition)
                    : ([...draft.conditions, condition] as ProductCondition[]),
                })
              }
            />
          ))}
        </fieldset>
        <fieldset className="m-bo-parts-fieldset">
          <legend>{t('parts.admin.categories.attributes')}</legend>
          {draft.attributes.map((attr, index) => (
            <div key={index} className="m-bo-parts-attr">
              <TextField label={t('parts.admin.categories.attrKey')} maxLength={30} value={attr.key} onChange={(event) => setAttr(index, { key: event.target.value })} />
              <TextField label={t('parts.admin.categories.attrLabelEs')} maxLength={60} value={attr.labelEs} onChange={(event) => setAttr(index, { labelEs: event.target.value })} />
              <TextField label={t('parts.admin.categories.attrLabelEn')} maxLength={60} value={attr.labelEn} onChange={(event) => setAttr(index, { labelEn: event.target.value })} />
              <SelectField
                label={t('parts.admin.categories.attrType')}
                value={attr.type}
                options={ATTRIBUTE_TYPES.map((type) => ({ value: type, label: t('parts.admin.attrType.' + type) }))}
                onChange={(event) => setAttr(index, { type: event.target.value as AttributeType })}
              />
              {attr.type === 'ENUM' ? (
                <TextField
                  label={t('parts.admin.categories.attrOptions')}
                  value={attr.options.join(',')}
                  onChange={(event) => setAttr(index, { options: event.target.value.split(',').map((value) => value.trim()) })}
                />
              ) : null}
              {attr.type === 'NUMBER' || attr.type === 'INTEGER' ? (
                <>
                  <TextField label={t('parts.admin.categories.attrMin')} inputMode="decimal" value={attr.min === null ? '' : String(attr.min)} onChange={(event) => setAttr(index, { min: event.target.value === '' ? null : Number(event.target.value) })} />
                  <TextField label={t('parts.admin.categories.attrMax')} inputMode="decimal" value={attr.max === null ? '' : String(attr.max)} onChange={(event) => setAttr(index, { max: event.target.value === '' ? null : Number(event.target.value) })} />
                </>
              ) : null}
              <TextField label={t('parts.admin.categories.attrUnit')} maxLength={10} value={attr.unit ?? ''} onChange={(event) => setAttr(index, { unit: event.target.value || null })} />
              <CheckboxField label={t('parts.admin.categories.attrRequired')} checked={attr.required} onChange={() => setAttr(index, { required: !attr.required })} />
              <CheckboxField label={t('parts.admin.categories.attrFilterable')} checked={attr.filterable} onChange={() => setAttr(index, { filterable: !attr.filterable })} />
              <Button variant="link" onClick={() => set({ attributes: draft.attributes.filter((_, item) => item !== index) })}>
                {t('parts.admin.categories.remove')}
              </Button>
            </div>
          ))}
          <Button
            variant="secondary"
            onClick={() =>
              set({
                attributes: [
                  ...draft.attributes,
                  { key: '', labelEs: '', labelEn: '', type: 'TEXT', required: false, options: [], min: null, max: null, unit: null, filterable: false },
                ],
              })
            }
          >
            {t('parts.admin.categories.addAttribute')}
          </Button>
        </fieldset>
        <ErrorAlert error={save.error} />
      </div>
    </Dialog>
  );
}

function Categories({ isAdmin }: { isAdmin: boolean }) {
  const { t } = useTranslation();
  const name = useName();
  const categories = useAdminPartsCategories();
  const [editing, setEditing] = useState<PartsCategory | null | undefined>(undefined);
  const all = categories.data ?? [];
  return (
    <>
      <div className="m-actions">
        <Button onClick={() => setEditing(null)}>{t('parts.admin.categories.new')}</Button>
      </div>
      {categories.isLoading ? <Loading /> : <ErrorAlert error={categories.error} />}
      <div className="m-table-wrap">
        <table className="m-table">
          <thead>
            <tr>
              <th>{t('parts.admin.categories.nameEs')}</th>
              <th>{t('parts.admin.categories.code')}</th>
              <th>{t('parts.admin.categories.conditions')}</th>
              <th>{t('parts.admin.categories.commission')}</th>
              <th>{t('parts.admin.categories.attributes')}</th>
              <th>{t('parts.admin.categories.offers')}</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {all.map((category) => (
              <tr key={category.id}>
                <td>
                  {category.parentCode ? '— ' : ''}
                  <b>{name(category)}</b> {!category.active ? <Badge tone="neutral">{t('parts.store.status.PAUSED')}</Badge> : null}
                  {category.parentCode ? (
                    <div className="m-text-muted">{t('parts.admin.categories.inherits', { parent: name(all.find((item) => item.code === category.parentCode)) })}</div>
                  ) : null}
                </td>
                <td>{category.code}</td>
                <td>{category.conditions.map((condition) => t('parts.condition.' + condition)).join(', ')}</td>
                <td>{category.effectiveCommissionPct ?? '—'} %</td>
                <td>{category.attributes.map((attr) => attr.labelEs).join(', ')}</td>
                <td>{category.activeOffers}</td>
                <td>
                  <Button variant="link" onClick={() => setEditing(category)}>
                    {t('parts.store.edit')}
                  </Button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {editing !== undefined ? <CategoryDialog category={editing} all={all} isAdmin={isAdmin} onClose={() => setEditing(undefined)} /> : null}
    </>
  );
}

function StoreCard({ store, categories, isAdmin }: { store: PartsStore; categories: PartsCategory[]; isAdmin: boolean }) {
  const { t } = useTranslation();
  const name = useName();
  const action = useAdminStoreAction();
  const [reason, setReason] = useState('');
  const [storePct, setStorePct] = useState(store.commissionPct === null ? '' : String(store.commissionPct));
  const [perCategory, setPerCategory] = useState<Record<string, string>>(() =>
    Object.fromEntries(Object.entries(store.categoryCommissions).map(([key, value]) => [key, String(value)])),
  );
  const [email, setEmail] = useState('');
  const roots = categories.filter((category) => category.parentCode === null);
  return (
    <Card
      title={store.name + ' · ' + t('parts.storeKind.' + store.kind)}
      actions={<Badge tone={store.status === 'ACTIVE' ? 'success' : store.status === 'PENDING' ? 'warning' : 'error'}>{t('parts.storeStatus.' + store.status)}</Badge>}
    >
      <p className="m-text-muted">
        {store.legalName} · {store.legalId} · {store.canton}, {t('province.' + store.province, store.province)} · {store.phone} · {store.email}
        <br />
        IBAN: {store.bankAccount ?? '—'} · {store.payInStore ? t('parts.admin.stores.payInStore') : ''} · {t('parts.store.activeOffers')}: {store.activeOffers}
        {store.cancelledAfterConfirm90d > 0 ? ' · ' + t('parts.admin.stores.cancelledAfterConfirm', { count: store.cancelledAfterConfirm90d }) : ''}
      </p>
      {store.suspensionReason ? <Alert tone="error">{store.suspensionReason}</Alert> : null}
      <div className="m-actions">
        {store.status === 'PENDING' ? <Button loading={action.isPending} onClick={() => action.mutate({ id: store.id, action: 'approve', body: { commissionPct: null } })}>{t('parts.admin.stores.approve')}</Button> : null}
        {store.status === 'SUSPENDED' ? <Button loading={action.isPending} onClick={() => action.mutate({ id: store.id, action: 'reactivate' })}>{t('parts.admin.stores.reactivate')}</Button> : null}
        {store.status === 'ACTIVE' ? (
          <>
            <TextField label={t('parts.admin.stores.reason')} maxLength={500} value={reason} onChange={(event) => setReason(event.target.value)} />
            <Button variant="danger" disabled={reason.trim().length < 5} loading={action.isPending} onClick={() => action.mutate({ id: store.id, action: 'suspend', body: { reason: reason.trim() } })}>
              {t('parts.admin.stores.suspend')}
            </Button>
          </>
        ) : null}
      </div>
      {/* Comisiones: solo ADMIN (el backend responde 403 al BACKOFFICE). */}
      {isAdmin ? (
      <details>
        <summary>{t('parts.admin.stores.commission')}</summary>
        <div className="m-form-grid">
          <TextField label={t('parts.admin.stores.storePct')} hint={t('parts.admin.stores.storePctHint')} inputMode="decimal" value={storePct} onChange={(event) => setStorePct(event.target.value)} />
          {roots.map((category) => (
            <TextField
              key={category.code}
              label={name(category) + ' (' + (category.effectiveCommissionPct ?? '—') + ' %)'}
              inputMode="decimal"
              value={perCategory[category.code] ?? ''}
              onChange={(event) => setPerCategory({ ...perCategory, [category.code]: event.target.value })}
            />
          ))}
        </div>
        <Button
          variant="secondary"
          loading={action.isPending}
          onClick={() =>
            action.mutate({
              id: store.id,
              action: 'commission',
              body: {
                commissionPct: storePct.trim() === '' ? null : Number(storePct.replace(',', '.')),
                categories: Object.fromEntries(roots.map((category) => [category.code, perCategory[category.code]?.trim() ? Number(perCategory[category.code].replace(',', '.')) : null])),
              },
            })
          }
        >
          {t('parts.admin.stores.save')}
        </Button>
      </details>
      ) : null}
      <details>
        <summary>{t('parts.admin.stores.operators')}</summary>
        <ul>
          {store.operators.map((operator) => (
            <li key={operator}>{operator}</li>
          ))}
        </ul>
        <div className="m-actions">
          <TextField label={t('parts.admin.stores.addOperator')} type="email" value={email} onChange={(event) => setEmail(event.target.value)} />
          <Button variant="secondary" disabled={!email.includes('@')} onClick={() => action.mutate({ id: store.id, action: 'operators', body: { email } }, { onSuccess: () => setEmail('') })}>
            {t('parts.admin.stores.addOperator')}
          </Button>
        </div>
      </details>
      <ErrorAlert error={action.error} />
    </Card>
  );
}

function Stores({ isAdmin }: { isAdmin: boolean }) {
  const { t } = useTranslation();
  const [status, setStatus] = useState<StoreStatus | ''>('');
  const stores = useAdminPartsStores(status);
  const categories = useAdminPartsCategories();
  return (
    <>
      <SelectField
        label={t('parts.admin.stores.filter')}
        value={status}
        options={[{ value: '', label: t('parts.admin.stores.all') }, ...STORE_STATUSES.map((value) => ({ value, label: t('parts.storeStatus.' + value) }))]}
        onChange={(event) => setStatus(event.target.value as StoreStatus | '')}
      />
      {stores.isLoading ? <Loading /> : <ErrorAlert error={stores.error} />}
      {stores.data?.length === 0 ? <EmptyState>{t('parts.admin.stores.empty')}</EmptyState> : null}
      {(stores.data ?? []).map((store) => (
        <StoreCard key={store.id} store={store} categories={categories.data ?? []} isAdmin={isAdmin} />
      ))}
    </>
  );
}

function Offers() {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const name = useName();
  const categories = useAdminPartsCategories();
  const [filters, setFilters] = useState({ storeId: '', status: '' as OfferStatus | '', sponsored: false, category: '', page: 0 });
  const offers = useAdminPartsOffers(filters);
  const action = useAdminOfferAction();
  const today = new Date().toISOString().slice(0, 10);
  const inMonth = new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10);
  return (
    <>
      <div className="m-form-grid">
        <ComboboxField
          label={t('parts.filters.category')}
          value={filters.category}
          placeholder={t('parts.admin.stores.all')}
          options={(categories.data ?? []).map((category) => ({ value: category.code, label: name(category) }))}
          onChange={(event) => setFilters({ ...filters, category: event.target.value, page: 0 })}
        />
        <SelectField
          label={t('parts.admin.stores.filter')}
          value={filters.status}
          options={[{ value: '', label: t('parts.admin.stores.all') }, ...OFFER_STATUSES.map((value) => ({ value, label: t('parts.store.status.' + value) }))]}
          onChange={(event) => setFilters({ ...filters, status: event.target.value as OfferStatus | '', page: 0 })}
        />
        <CheckboxField label={t('parts.admin.offers.sponsored')} checked={filters.sponsored} onChange={() => setFilters({ ...filters, sponsored: !filters.sponsored, page: 0 })} />
      </div>
      {offers.isLoading ? <Loading /> : <ErrorAlert error={offers.error ?? action.error} />}
      {offers.data?.items.length === 0 ? <EmptyState>{t('parts.admin.offers.empty')}</EmptyState> : null}
      <div className="m-table-wrap">
        <table className="m-table">
          <tbody>
            {(offers.data?.items ?? []).map((offer) => (
              <tr key={offer.id}>
                <td>
                  <b>{offer.title}</b>
                  <div className="m-text-muted">
                    {offer.categoryName} · {t('parts.condition.' + offer.condition)} · {t('parts.admin.offers.store')}: {offer.storeName}
                  </div>
                  {offer.moderationNote ? <div className="m-text-muted">{offer.moderationNote}</div> : null}
                </td>
                <td>{format.price(offer.price)}</td>
                <td>{offer.stock}</td>
                <td>
                  <Badge tone={offer.status === 'ACTIVE' ? 'success' : offer.status === 'BLOCKED' ? 'error' : 'neutral'}>{t('parts.store.status.' + offer.status)}</Badge>
                  {offer.sponsoredUntil ? (
                    <div className="m-text-muted">
                      {t('parts.card.sponsored')} {format.date(offer.sponsoredFrom)} – {format.date(offer.sponsoredUntil)}
                    </div>
                  ) : null}
                </td>
                <td className="m-bo-parts-actions">
                  {offer.status === 'BLOCKED' ? (
                    <Button variant="link" onClick={() => action.mutate({ id: offer.id, action: 'unblock' })}>
                      {t('parts.admin.offers.unblock')}
                    </Button>
                  ) : (
                    <Button
                      variant="link"
                      onClick={() => {
                        const reason = window.prompt(t('parts.admin.stores.reason'));
                        if (reason && reason.trim().length >= 5) action.mutate({ id: offer.id, action: 'block', body: { reason: reason.trim() } });
                      }}
                    >
                      {t('parts.admin.offers.block')}
                    </Button>
                  )}
                  {offer.sponsoredUntil ? (
                    <Button variant="link" onClick={() => action.mutate({ id: offer.id, action: 'unsponsor' })}>
                      {t('parts.admin.offers.unsponsor')}
                    </Button>
                  ) : (
                    <Button variant="link" onClick={() => action.mutate({ id: offer.id, action: 'sponsor', body: { from: today, until: inMonth } })}>
                      {t('parts.admin.offers.sponsor')}
                    </Button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {offers.data ? <Pagination page={offers.data.page} size={offers.data.size} total={offers.data.total} onChange={(page) => setFilters({ ...filters, page })} /> : null}
    </>
  );
}

function BrandRow({ brand }: { brand: PartsBrand }) {
  const { t } = useTranslation();
  const save = useSavePartsBrand();
  const upload = useUploadPartsBrandLogo();
  const toggle = useSwitchPartsBrandLogo();
  const [name, setName] = useState(brand.name);
  return (
    <tr>
      <td>
        {brand.logoUrl ? <img className="m-bo-parts-logo" src={brand.logoUrl} alt={brand.name} /> : <span className="m-text-muted">{t('parts.admin.brands.noLogo')}</span>}
      </td>
      <td>
        <TextField label={t('parts.admin.brands.name')} maxLength={60} value={name} onChange={(event) => setName(event.target.value)} onBlur={() => name.trim() && name !== brand.name && save.mutate({ id: brand.id, body: { name: name.trim(), active: brand.active, sortOrder: brand.sortOrder } })} />
      </td>
      <td>
        <CheckboxField label={t('parts.admin.brands.active')} checked={brand.active} onChange={() => save.mutate({ id: brand.id, body: { name: brand.name, active: !brand.active, sortOrder: brand.sortOrder } })} />
      </td>
      <td>
        <label className="m-btn m-btn--secondary">
          {t('parts.admin.brands.upload')}
          <input
            type="file"
            hidden
            accept="image/png,image/jpeg,image/svg+xml"
            onChange={async (event) => {
              const file = event.target.files?.[0];
              if (file) upload.mutate({ id: brand.id, fileName: file.name, contentBase64: await readFileBase64(file) });
            }}
          />
        </label>
        {brand.hasLogo ? <CheckboxField label={t('parts.admin.brands.showLogo')} checked={brand.logoEnabled} onChange={() => toggle.mutate({ id: brand.id, enabled: !brand.logoEnabled })} /> : null}
        <ErrorAlert error={upload.error ?? toggle.error ?? save.error} />
      </td>
    </tr>
  );
}

function Brands() {
  const { t } = useTranslation();
  const brands = useAdminPartsBrands();
  const save = useSavePartsBrand();
  const [name, setName] = useState('');
  return (
    <>
      <p className="m-text-muted">{t('parts.admin.brands.logoHint')}</p>
      <p className="m-text-muted">{t('parts.legal')}</p>
      <div className="m-actions">
        <TextField label={t('parts.admin.brands.new')} maxLength={60} value={name} onChange={(event) => setName(event.target.value)} />
        <Button disabled={!name.trim()} loading={save.isPending} onClick={() => save.mutate({ body: { name: name.trim(), active: true, sortOrder: 100 } }, { onSuccess: () => setName('') })}>
          {t('parts.admin.brands.save')}
        </Button>
      </div>
      <ErrorAlert error={save.error ?? brands.error} />
      <div className="m-table-wrap">
        <table className="m-table">
          <tbody>
            {(brands.data ?? []).map((brand) => (
              <BrandRow key={brand.id} brand={brand} />
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}

function Orders({ isAdmin }: { isAdmin: boolean }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const [filters, setFilters] = useState({ storeId: '', status: '' as OrderStatus | '', page: 0 });
  const orders = useAdminPartsOrders(filters);
  const action = useAdminPartsOrderAction();
  return (
    <>
      <SelectField
        label={t('parts.store.orders.filter')}
        value={filters.status}
        options={[{ value: '', label: t('parts.store.orders.all') }, ...ORDER_STATUSES.map((value) => ({ value, label: t('parts.orderStatus.' + value) }))]}
        onChange={(event) => setFilters({ ...filters, status: event.target.value as OrderStatus | '', page: 0 })}
      />
      {isAdmin ? <p className="m-text-muted">{t('parts.admin.orders.refundHint')}</p> : null}
      {orders.isLoading ? <Loading /> : <ErrorAlert error={orders.error ?? action.error} />}
      {orders.data?.items.length === 0 ? <EmptyState>{t('parts.admin.orders.empty')}</EmptyState> : null}
      <div className="m-table-wrap">
        <table className="m-table">
          <tbody>
            {(orders.data?.items ?? []).map((order) => (
              <tr key={order.id}>
                <td>
                  <b>{order.code}</b>
                  <div className="m-text-muted">
                    {format.dateTime(order.createdAt)} · {order.storeName} · {order.buyerName}
                  </div>
                  <div className="m-text-muted">{order.items.map((item) => item.quantity + ' × ' + item.title).join('; ')}</div>
                </td>
                <td>{format.price(order.total)}</td>
                <td>
                  <Badge tone="neutral">{t('parts.orderStatus.' + order.status)}</Badge>
                  <div className="m-text-muted">{t('parts.orders.paymentMode.' + order.paymentMode)}</div>
                  {order.refundRequested ? <div className="m-text-muted">{t('parts.admin.orders.refundRequested')}</div> : null}
                </td>
                <td className="m-bo-parts-actions">
                  {order.returnRequestedAt && order.status === 'DELIVERED' ? (
                    <>
                      <Button variant="link" onClick={() => action.mutate({ id: order.id, action: 'return', body: { accept: true } })}>
                        {t('parts.admin.orders.acceptReturn')}
                      </Button>
                      <Button variant="link" onClick={() => action.mutate({ id: order.id, action: 'return', body: { accept: false } })}>
                        {t('parts.admin.orders.denyReturn')}
                      </Button>
                    </>
                  ) : null}
                  {isAdmin && order.status === 'COMPLETED' && order.paymentMode === 'ONLINE' ? (
                    <Button
                      variant="link"
                      onClick={() => {
                        const reason = window.prompt(t('parts.store.orders.reason'));
                        if (reason && reason.trim().length >= 5) action.mutate({ id: order.id, action: 'refund', body: { reason: reason.trim() } });
                      }}
                    >
                      {t('parts.admin.orders.refund')}
                    </Button>
                  ) : null}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {orders.data ? <Pagination page={orders.data.page} size={orders.data.size} total={orders.data.total} onChange={(page) => setFilters({ ...filters, page })} /> : null}
    </>
  );
}

function SettlementDetail({ id, isAdmin }: { id: string; isAdmin: boolean }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const detail = useAdminStoreSettlement(id);
  const pay = useMarkStoreSettlementPaid();
  const csv = useStoreSettlementCsv('admin');
  const [reference, setReference] = useState('');
  const [date, setDate] = useState(new Date().toISOString().slice(0, 10));
  const [note, setNote] = useState('');
  const settlement = detail.data;
  if (detail.isLoading) return <Loading />;
  if (!settlement) return <ErrorAlert error={detail.error} />;
  const receivable = settlement.status === 'RECEIVABLE';
  return (
    <Card
      title={(settlement.storeName ?? '') + ' · ' + format.date(settlement.from) + ' – ' + format.date(settlement.to)}
      actions={
        <Button variant="secondary" loading={csv.isPending} onClick={() => csv.mutate(settlement.id, { onSuccess: (blob) => saveBlob(blob, 'liquidacion-tienda-' + settlement.period + '.csv') })}>
          {t('parts.store.account.download')}
        </Button>
      }
    >
      <p className="m-text-muted">
        {t('parts.admin.settlements.bankAccount')}: {settlement.bankAccount ?? '—'}
      </p>
      <div className="m-table-wrap">
        <table className="m-table">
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
            {settlement.lines.map((line) => (
              <tr key={line.id}>
                <td>{line.orderCode}</td>
                <td>{format.date(line.accruedAt)}</td>
                <td>{t('parts.ledgerKind.' + line.kind)}</td>
                <td>{format.price(line.baseAmount)}</td>
                <td>{line.ratePct === null ? '' : line.ratePct + ' %'}</td>
                <td>{format.price(line.amount)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p>
        <b>
          {t('parts.settlement.net')}: {format.price(settlement.netAmount)}
        </b>
      </p>
      {settlement.netAmount < 0 ? <Alert tone="warning">{t('parts.settlement.negative')}</Alert> : null}
      {receivable ? <Alert tone="info">{t('parts.admin.settlements.receivableHint')}</Alert> : null}
      {settlement.status === 'PAID' ? (
        <Alert tone="success">{t('parts.settlement.transfer', { reference: settlement.transferReference ?? '', date: format.date(settlement.transferDate) })}</Alert>
      ) : settlement.status === 'COLLECTED' ? (
        <Alert tone="success">{t('parts.settlement.collected', { reference: settlement.transferReference ?? '', date: format.date(settlement.transferDate) })}</Alert>
      ) : !isAdmin ? (
        // Registrar la transferencia mueve dinero: solo el administrador (B2).
        <p className="m-text-muted">{t('parts.admin.settlements.adminOnly')}</p>
      ) : (
        <form
          className="m-form"
          noValidate
          onSubmit={(event) => {
            event.preventDefault();
            pay.mutate({ id: settlement.id, body: { transferReference: reference.trim(), transferDate: date, note: note.trim() || undefined } });
          }}
        >
          <div className="m-form-grid">
            <TextField
              label={receivable ? t('parts.admin.settlements.collectedReference') : t('parts.admin.settlements.reference')}
              maxLength={80}
              value={reference}
              onChange={(event) => setReference(event.target.value)}
            />
            <TextField label={t('parts.admin.settlements.date')} type="date" value={date} onChange={(event) => setDate(event.target.value)} />
          </div>
          <TextAreaField label={t('parts.admin.settlements.note')} rows={2} maxLength={1000} value={note} onChange={(event) => setNote(event.target.value)} />
          <ErrorAlert error={pay.error} />
          <div className="m-actions">
            <Button type="submit" disabled={!reference.trim()} loading={pay.isPending}>
              {receivable ? t('parts.admin.settlements.markCollected') : t('parts.admin.settlements.markPaid')}
            </Button>
          </div>
        </form>
      )}
    </Card>
  );
}

function Settlements({ isAdmin }: { isAdmin: boolean }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const periods = recentSettlementPeriods(new Date());
  const [period, setPeriod] = useState('');
  const [selected, setSelected] = useState<string | null>(null);
  const [generatePeriod, setGeneratePeriod] = useState(periods[0]);
  const settlements = useAdminStoreSettlements(period, '');
  const generate = useGenerateStoreSettlements();
  const label = (value: string) => {
    const [year, month, half] = value.split('-');
    return year + '-' + month + ' · ' + (half === '1' ? '1–15' : '16–' + new Date(Number(year), Number(month), 0).getDate());
  };
  return (
    <>
      <Alert tone="info">{t('parts.admin.settlements.policy')}</Alert>
      <div className="m-form-grid">
        <SelectField
          label={t('parts.settlement.period')}
          value={period}
          options={[{ value: '', label: t('parts.admin.stores.all') }, ...periods.map((value) => ({ value, label: label(value) }))]}
          onChange={(event) => setPeriod(event.target.value)}
        />
        <SelectField label={t('parts.admin.settlements.generate')} value={generatePeriod} options={periods.map((value) => ({ value, label: label(value) }))} onChange={(event) => setGeneratePeriod(event.target.value)} />
        <div className="m-actions">
          <Button variant="secondary" loading={generate.isPending} onClick={() => generate.mutate(generatePeriod)}>
            {t('parts.admin.settlements.generate')}
          </Button>
        </div>
      </div>
      <ErrorAlert error={generate.error ?? settlements.error} />
      {generate.isSuccess ? <Alert tone="success" title={t('parts.admin.settlements.generated', { count: generate.data.length })} /> : null}
      {settlements.isLoading ? <Loading /> : null}
      {settlements.data?.length === 0 ? <EmptyState>{t('parts.admin.settlements.empty')}</EmptyState> : null}
      <div className="m-table-wrap">
        <table className="m-table">
          <thead>
            <tr>
              <th>{t('parts.admin.settlements.store')}</th>
              <th>{t('parts.settlement.period')}</th>
              <th>{t('parts.settlement.sales')}</th>
              <th>{t('parts.settlement.commission')}</th>
              <th>{t('parts.settlement.refunds')}</th>
              <th>{t('parts.settlement.net')}</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {(settlements.data ?? []).map((settlement: StoreSettlement) => (
              <tr key={settlement.id}>
                <td>{settlement.storeName}</td>
                <td>{label(settlement.period)}</td>
                <td>{format.price(settlement.salesTotal)}</td>
                <td>{format.price(-settlement.commissionTotal)}</td>
                <td>{format.price(-settlement.refundsTotal)}</td>
                <td>
                  <b>{format.price(settlement.netAmount)}</b>
                </td>
                <td className="m-bo-parts-actions">
                  <Badge tone={settlement.status === 'PAID' || settlement.status === 'COLLECTED' ? 'success' : 'warning'}>{t('parts.settlement.status.' + settlement.status)}</Badge>
                  <Button variant="link" onClick={() => setSelected(settlement.id)}>
                    {t('parts.admin.settlements.detail')}
                  </Button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {selected ? <SettlementDetail id={selected} isAdmin={isAdmin} /> : null}
    </>
  );
}

/** Reembolsos y comisiones son decisiones de dinero: solo ADMIN (el backend responde 403 al BACKOFFICE). */
export function PartsAdminPage({ isAdmin }: { isAdmin: boolean }) {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const tab: Tab = (TABS as readonly string[]).includes(params.get('tab') ?? '') ? (params.get('tab') as Tab) : 'summary';
  return (
    <>
      <PageTitle>{t('parts.admin.title')}</PageTitle>
      <nav className="m-tabs" role="tablist">
        {TABS.map((item) => (
          <button key={item} type="button" role="tab" aria-selected={tab === item} className={'m-tab' + (tab === item ? ' m-tab--on' : '')} onClick={() => setParams({ tab: item })}>
            {t('parts.admin.tabs.' + item)}
          </button>
        ))}
      </nav>
      <div className="m-bo-parts">
        {tab === 'summary' ? <Summary /> : null}
        {tab === 'categories' ? <Categories isAdmin={isAdmin} /> : null}
        {tab === 'stores' ? <Stores isAdmin={isAdmin} /> : null}
        {tab === 'offers' ? <Offers /> : null}
        {tab === 'brands' ? <Brands /> : null}
        {tab === 'orders' ? <Orders isAdmin={isAdmin} /> : null}
        {tab === 'settlements' ? <Settlements isAdmin={isAdmin} /> : null}
        {tab === 'fit' ? <FitAdmin isAdmin={isAdmin} /> : null}
      </div>
    </>
  );
}
