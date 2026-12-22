import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  BOOKING_STATUSES,
  SERVICE_CATEGORIES,
  useBoQuoteRequests,
  useBoServiceBookings,
  useBoServiceCatalog,
  useBoServiceSettings,
  useBoToggleService,
  useSaveServiceSettings,
  type ServiceCategory,
  type ServiceSettings,
} from '@motoria/api';
import { Alert, Badge, Button, EmptyState, ErrorAlert, Loading, PageTitle, SelectField, TextAreaField, TextField, useFormat } from '@motoria/ui';

// Servicios para su carro en el backoffice (add-servicios-carro): reservas con comisión y pago al aliado,
// solicitudes de cotización, servicios publicados (pausar/activar, auditado) y los parámetros (solo ADMIN, auditado):
// comisión por categoría, plazo y radio de las cotizaciones, descuento de vendedores y el texto del polarizado.
// Los aliados se aprueban en «Aliados» y los packs mixtos se arman en Accesorios › Kits.

type Tab = 'bookings' | 'quotes' | 'catalog' | 'settings';
const QUOTE_STATUSES = ['OPEN', 'BOOKED', 'CLOSED', 'CANCELLED'] as const;

function BookingsTab() {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const [status, setStatus] = useState('');
  const bookings = useBoServiceBookings(status || null);
  return (
    <>
      <SelectField
        label={t('carServices.bo.filterStatus')}
        value={status}
        placeholder={t('carServices.bo.all')}
        options={BOOKING_STATUSES.map((value) => ({ value, label: t('carServices.bookingStatus.' + value) }))}
        onChange={(event) => setStatus(event.target.value)}
      />
      {bookings.isLoading ? <Loading /> : null}
      <ErrorAlert error={bookings.error} />
      {bookings.data && bookings.data.items.length === 0 ? <EmptyState>{t('carServices.bo.all')} · 0</EmptyState> : null}
      {bookings.data && bookings.data.items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('carServices.bo.tabs.bookings')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('carServices.bo.code')}</th>
                <th scope="col">{t('carServices.bo.service')}</th>
                <th scope="col">{t('carServices.bo.partner')}</th>
                <th scope="col">{t('carServices.bo.customer')}</th>
                <th scope="col">{t('carServices.bo.when')}</th>
                <th scope="col">{t('carServices.bo.total')}</th>
                <th scope="col">{t('carServices.bo.commission')}</th>
                <th scope="col">{t('carServices.bo.payout')}</th>
                <th scope="col">{t('carServices.bo.status')}</th>
              </tr>
            </thead>
            <tbody>
              {bookings.data.items.map((booking) => (
                <tr key={booking.id}>
                  <td>{booking.code}</td>
                  <td>
                    {booking.serviceTitle}
                    {booking.discountReason ? (
                      <>
                        {' '}
                        <Badge tone="info">{t('carServices.discountReason.' + booking.discountReason)}</Badge>
                      </>
                    ) : null}
                  </td>
                  <td>{booking.partner?.name}</td>
                  <td>{booking.customer?.name ?? '—'}</td>
                  <td>{format.crDateTime(booking.startsAt)}</td>
                  <td>{format.price(booking.total)}</td>
                  <td>{booking.commission !== null ? format.price(booking.commission) : '—'}</td>
                  <td>{booking.partnerPayout !== null ? format.price(booking.partnerPayout) : '—'}</td>
                  <td>{t('carServices.bookingStatus.' + booking.status)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
    </>
  );
}

function QuotesTab() {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const [status, setStatus] = useState('');
  const quotes = useBoQuoteRequests(status || null);
  return (
    <>
      <SelectField
        label={t('carServices.bo.filterStatus')}
        value={status}
        placeholder={t('carServices.bo.all')}
        options={QUOTE_STATUSES.map((value) => ({ value, label: t('carServices.quoteStatus.' + value) }))}
        onChange={(event) => setStatus(event.target.value)}
      />
      {quotes.isLoading ? <Loading /> : null}
      <ErrorAlert error={quotes.error} />
      {quotes.data && quotes.data.items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('carServices.bo.tabs.quotes')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('carServices.bo.code')}</th>
                <th scope="col">{t('carServices.bo.service')}</th>
                <th scope="col">{t('carServices.bo.when')}</th>
                <th scope="col">{t('carServices.bo.answered')}</th>
                <th scope="col">{t('carServices.bo.status')}</th>
              </tr>
            </thead>
            <tbody>
              {quotes.data.items.map((request) => (
                <tr key={request.id}>
                  <td>{request.code}</td>
                  <td>
                    {request.serviceTitle ?? t('carServices.category.' + request.category)} · {request.placeName ?? ''}
                  </td>
                  <td>{format.crDateTime(request.createdAt)}</td>
                  <td>
                    {request.answered}/{request.sent}
                  </td>
                  <td>{t('carServices.quoteStatus.' + request.status)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
    </>
  );
}

function CatalogTab() {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const catalog = useBoServiceCatalog();
  const toggle = useBoToggleService();
  if (catalog.isLoading) return <Loading />;
  return (
    <>
      <ErrorAlert error={catalog.error ?? toggle.error} />
      <div className="m-table-wrap">
        <table className="m-table">
          <caption className="m-visually-hidden">{t('carServices.bo.tabs.catalog')}</caption>
          <thead>
            <tr>
              <th scope="col">{t('carServices.bo.service')}</th>
              <th scope="col">{t('carServices.bo.partner')}</th>
              <th scope="col">{t('carServices.bo.total')}</th>
              <th scope="col">{t('carServices.bo.status')}</th>
              <th scope="col" />
            </tr>
          </thead>
          <tbody>
            {(catalog.data ?? []).map((service) => (
              <tr key={service.id}>
                <td>
                  {service.title} <Badge tone="info">{t('carServices.category.' + service.category)}</Badge>
                </td>
                <td>{service.partner?.name}</td>
                <td>{service.fromPrice !== null ? format.price(service.fromPrice) : '—'}</td>
                <td>{service.status === 'ACTIVE' ? '✓' : t('carServices.partner.paused')}</td>
                <td>
                  <Button variant="link" loading={toggle.isPending} onClick={() => toggle.mutate({ id: service.id, active: service.status !== 'ACTIVE' })}>
                    {service.status === 'ACTIVE' ? t('carServices.bo.pause') : t('carServices.bo.activate')}
                  </Button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}

const pct = (value: string) => (value.trim() === '' ? 0 : Number(value));

function SettingsTab({ isAdmin }: { isAdmin: boolean }) {
  const { t } = useTranslation();
  const settings = useBoServiceSettings();
  if (settings.isLoading) return <Loading />;
  if (!settings.data) return <ErrorAlert error={settings.error} />;
  return <SettingsForm initial={settings.data} isAdmin={isAdmin} key={JSON.stringify(settings.data)} t={t} />;
}

function SettingsForm({ initial, isAdmin, t }: { initial: ServiceSettings; isAdmin: boolean; t: (key: string) => string }) {
  const save = useSaveServiceSettings();
  const [draft, setDraft] = useState<ServiceSettings>(initial);
  const change = (patch: Partial<ServiceSettings>) => setDraft((current) => ({ ...current, ...patch }));
  const tintIncomplete = Boolean(draft.tintInfoText?.trim()) && !draft.tintInfoSource?.trim();
  return (
    <form
      className="m-form"
      onSubmit={(event) => {
        event.preventDefault();
        save.mutate({
          ...draft,
          tintInfoText: draft.tintInfoText?.trim() || null,
          tintInfoSource: draft.tintInfoSource?.trim() || null,
        });
      }}
    >
      {!isAdmin ? <Alert tone="info">{t('carServices.bo.settings.adminOnly')}</Alert> : null}
      <fieldset disabled={!isAdmin}>
        <legend>{t('carServices.bo.settings.commission')}</legend>
        <div className="m-form-grid">
          <TextField
            label={t('carServices.bo.settings.defaultCommission')}
            inputMode="decimal"
            value={String(draft.defaultCommissionPct)}
            onChange={(event) => change({ defaultCommissionPct: pct(event.target.value) })}
          />
          {SERVICE_CATEGORIES.map((category: ServiceCategory) => (
            <TextField
              key={category}
              label={t('carServices.category.' + category)}
              inputMode="decimal"
              value={draft.commissionPct[category] !== undefined ? String(draft.commissionPct[category]) : ''}
              onChange={(event) => {
                const next = { ...draft.commissionPct };
                if (event.target.value.trim() === '') delete next[category];
                else next[category] = pct(event.target.value);
                change({ commissionPct: next });
              }}
            />
          ))}
        </div>
        <div className="m-form-grid">
          <TextField label={t('carServices.bo.settings.responseHours')} inputMode="numeric" value={String(draft.quoteResponseHours)} onChange={(event) => change({ quoteResponseHours: pct(event.target.value) })} />
          <TextField label={t('carServices.bo.settings.radius')} inputMode="numeric" value={String(draft.quoteRadiusKm)} onChange={(event) => change({ quoteRadiusKm: pct(event.target.value) })} />
          <TextField label={t('carServices.bo.settings.maxPartners')} inputMode="numeric" value={String(draft.quoteMaxPartners)} onChange={(event) => change({ quoteMaxPartners: pct(event.target.value) })} />
          <TextField label={t('carServices.bo.settings.sellerDiscount')} inputMode="decimal" value={String(draft.sellerDiscountPct)} onChange={(event) => change({ sellerDiscountPct: pct(event.target.value) })} />
        </div>
        <TextAreaField
          label={t('carServices.bo.settings.tintText')}
          hint={t('carServices.bo.settings.tintTextHint')}
          maxLength={600}
          rows={3}
          value={draft.tintInfoText ?? ''}
          onChange={(event) => change({ tintInfoText: event.target.value })}
        />
        <TextField label={t('carServices.bo.settings.tintSource')} maxLength={300} value={draft.tintInfoSource ?? ''} onChange={(event) => change({ tintInfoSource: event.target.value })} />
      </fieldset>
      <ErrorAlert error={save.error} />
      {save.isSuccess ? <Alert tone="success">{t('carServices.bo.settings.saved')}</Alert> : null}
      {isAdmin ? (
        <Button type="submit" loading={save.isPending} disabled={tintIncomplete}>
          {t('carServices.bo.settings.save')}
        </Button>
      ) : null}
    </form>
  );
}

export function ServicesAdminPage({ isAdmin }: { isAdmin: boolean }) {
  const { t } = useTranslation();
  const [tab, setTab] = useState<Tab>('bookings');
  return (
    <>
      <PageTitle subtitle={t('carServices.bo.subtitle')}>{t('carServices.bo.title')}</PageTitle>
      <nav className="m-tabs" role="tablist">
        {(['bookings', 'quotes', 'catalog', 'settings'] as const).map((option) => (
          <button key={option} type="button" role="tab" aria-selected={tab === option} className={tab === option ? 'm-tab m-tab--on' : 'm-tab'} onClick={() => setTab(option)}>
            {t('carServices.bo.tabs.' + option)}
          </button>
        ))}
      </nav>
      <section role="tabpanel">
        {tab === 'bookings' ? <BookingsTab /> : tab === 'quotes' ? <QuotesTab /> : tab === 'catalog' ? <CatalogTab /> : <SettingsTab isAdmin={isAdmin} />}
      </section>
    </>
  );
}
