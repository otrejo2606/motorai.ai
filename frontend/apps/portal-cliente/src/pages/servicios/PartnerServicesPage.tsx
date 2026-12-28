import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  MAINTENANCE_KINDS,
  VEHICLE_SIZES,
  WRAP_FINISHES,
  useAnswerQuote,
  useDeclineQuote,
  usePartnerBookingAction,
  usePartnerQuoteInbox,
  usePartnerServiceBookings,
  usePartnerServiceCatalog,
  useSavePartnerService,
  useTogglePartnerService,
  type InboxItem,
  type PartnerServiceSummary,
  type SaveServiceRequest,
  type ServiceCard,
  type ServiceCategory,
  type VehicleSize,
  type WrapFinish,
} from '@motoria/api';
import { Alert, Badge, Button, EmptyState, ErrorAlert, Loading, PageTitle, SelectField, TextAreaField, TextField } from '@motoria/ui';
import { usePageMeta } from '../../seo';
import { useDurationLabel, useServicesFormat } from './servicesUi';
import './servicios.css';

// Panel del aliado de servicios (add-servicios-carro): cada aliado aprobado administra sus servicios (precio por
// tamaño, duración, qué incluye, garantía, domicilio, colores y acabados del wrap), ve sus reservas pagadas y responde
// solo las solicitudes de cotización que le llegaron. El cliente no se identifica hasta que reserva y paga.

type Tab = 'services' | 'bookings' | 'quotes';

interface Draft {
  id: string | null;
  partnerId: string;
  category: ServiceCategory;
  title: string;
  summary: string;
  includes: string;
  warranty: string;
  durationMinutes: string;
  prices: Partial<Record<VehicleSize, string>>;
  mobileAvailable: boolean;
  mobileSurcharge: string;
  colors: string;
  finishes: WrapFinish[];
  installs: string;
  sortOrder: string;
  /** Qué mantenimiento es; solo cuenta en la categoría MAINTENANCE. */
  maintenanceKind?: string;
}

function draftOf(service: ServiceCard | null, partner: PartnerServiceSummary): Draft {
  return {
    id: service?.id ?? null,
    partnerId: service?.partner?.id ?? partner.id,
    category: service?.category ?? partner.categories[0] ?? 'DETAILING',
    title: service?.title ?? '',
    summary: service?.summary ?? '',
    includes: (service?.includes ?? []).join('\n'),
    warranty: service?.warranty ?? '',
    durationMinutes: String(service?.durationMinutes ?? 120),
    prices: Object.fromEntries((service?.prices ?? []).map((price) => [price.size, String(price.amount)])),
    mobileAvailable: service?.mobileAvailable ?? false,
    mobileSurcharge: service?.mobileSurcharge ? String(service.mobileSurcharge) : '',
    colors: (service?.colors ?? []).map((color) => color.hex + ' ' + color.name).join('\n'),
    finishes: service?.finishes ?? [],
    installs: (service?.installCategories ?? []).join('\n'),
    sortOrder: String(0),
    maintenanceKind: service?.maintenanceKind ?? MAINTENANCE_KINDS[0],
  };
}

function lines(value: string): string[] {
  return value
    .split('\n')
    .map((line) => line.trim())
    .filter(Boolean);
}

export function requestOf(draft: Draft): SaveServiceRequest {
  const prices: Partial<Record<VehicleSize, number>> = {};
  for (const size of VEHICLE_SIZES) {
    const amount = Number(draft.prices[size]);
    if (draft.prices[size] && Number.isFinite(amount) && amount > 0) prices[size] = amount;
  }
  return {
    partnerId: draft.partnerId,
    category: draft.category,
    title: draft.title.trim(),
    summary: draft.summary.trim() || null,
    includes: lines(draft.includes).slice(0, 8),
    warranty: draft.warranty.trim() || null,
    durationMinutes: Number(draft.durationMinutes) || 0,
    prices,
    mobileAvailable: draft.mobileAvailable,
    mobileSurcharge: draft.mobileAvailable && draft.mobileSurcharge ? Number(draft.mobileSurcharge) : null,
    colors: draft.category === 'WRAP'
      ? lines(draft.colors).flatMap((line) => {
          const match = /^(#[0-9a-fA-F]{6})\s+(.+)$/.exec(line);
          return match ? [{ hex: match[1]!.toUpperCase(), name: match[2]!.trim() }] : [];
        })
      : [],
    finishes: draft.category === 'WRAP' ? draft.finishes : [],
    installCategories: draft.category === 'INSTALLATION' ? lines(draft.installs) : [],
    sortOrder: Number(draft.sortOrder) || 0,
    maintenanceKind: draft.category === 'MAINTENANCE' ? (draft.maintenanceKind ?? MAINTENANCE_KINDS[0]) : null,
  };
}

function ServiceForm({ initial, partners, onDone }: { initial: Draft; partners: PartnerServiceSummary[]; onDone: () => void }) {
  const { t } = useTranslation();
  const save = useSavePartnerService();
  const [draft, setDraft] = useState(initial);
  const partner = partners.find((item) => item.id === draft.partnerId) ?? partners[0]!;
  const set = <K extends keyof Draft>(key: K, value: Draft[K]) => setDraft((current) => ({ ...current, [key]: value }));
  return (
    <form
      className="m-svc-box m-svc-form"
      onSubmit={(event) => {
        event.preventDefault();
        save.mutate({ id: draft.id, request: requestOf(draft) }, { onSuccess: onDone });
      }}
    >
      {partners.length > 1 ? (
        <SelectField
          label={t('carServices.partner.form.partner')}
          value={draft.partnerId}
          disabled={Boolean(draft.id)}
          options={partners.map((item) => ({ value: item.id, label: item.name }))}
          onChange={(event) => set('partnerId', event.target.value)}
        />
      ) : null}
      <SelectField
        label={t('carServices.partner.form.category')}
        value={draft.category}
        disabled={Boolean(draft.id)}
        options={partner.categories.map((category) => ({ value: category, label: t('carServices.category.' + category) }))}
        onChange={(event) => set('category', event.target.value as ServiceCategory)}
      />
      {draft.category === 'MAINTENANCE' ? (
        <SelectField
          label={t('carServices.partner.form.maintenanceKind')}
          hint={t('carServices.partner.form.maintenanceKindHint')}
          value={draft.maintenanceKind ?? MAINTENANCE_KINDS[0]}
          options={MAINTENANCE_KINDS.map((kind) => ({ value: kind, label: t('carServices.maintenanceKind.' + kind) }))}
          onChange={(event) => set('maintenanceKind', event.target.value)}
        />
      ) : null}
      <TextField label={t('carServices.partner.form.title')} value={draft.title} maxLength={120} required onChange={(event) => set('title', event.target.value)} />
      <TextAreaField label={t('carServices.partner.form.summary')} value={draft.summary} maxLength={500} onChange={(event) => set('summary', event.target.value)} />
      <TextAreaField label={t('carServices.partner.form.includes')} value={draft.includes} rows={4} onChange={(event) => set('includes', event.target.value)} />
      <div className="m-svc-form__row">
        <TextField label={t('carServices.partner.form.warranty')} value={draft.warranty} maxLength={120} onChange={(event) => set('warranty', event.target.value)} />
        <TextField label={t('carServices.partner.form.duration')} type="number" min={30} max={14400} value={draft.durationMinutes} onChange={(event) => set('durationMinutes', event.target.value)} />
      </div>
      <fieldset className="m-svc-fieldset">
        <legend>{t('carServices.partner.form.prices')}</legend>
        <div className="m-svc-form__prices">
          {VEHICLE_SIZES.map((size) => (
            <TextField
              key={size}
              label={t('carServices.size.' + size)}
              type="number"
              min={1000}
              value={draft.prices[size] ?? ''}
              onChange={(event) => set('prices', { ...draft.prices, [size]: event.target.value })}
            />
          ))}
        </div>
      </fieldset>
      <label className="m-svc-check">
        <input type="checkbox" checked={draft.mobileAvailable} onChange={(event) => set('mobileAvailable', event.target.checked)} /> {t('carServices.partner.form.mobile')}
      </label>
      {draft.mobileAvailable ? (
        <TextField label={t('carServices.partner.form.surcharge')} type="number" min={0} value={draft.mobileSurcharge} onChange={(event) => set('mobileSurcharge', event.target.value)} />
      ) : null}
      {draft.category === 'WRAP' ? (
        <>
          <TextAreaField label={t('carServices.partner.form.colors')} value={draft.colors} rows={4} onChange={(event) => set('colors', event.target.value)} />
          <fieldset className="m-svc-fieldset">
            <legend>{t('carServices.partner.form.finishes')}</legend>
            {WRAP_FINISHES.map((finish) => (
              <label key={finish} className="m-svc-check">
                <input
                  type="checkbox"
                  checked={draft.finishes.includes(finish)}
                  onChange={(event) => set('finishes', event.target.checked ? [...draft.finishes, finish] : draft.finishes.filter((item) => item !== finish))}
                />{' '}
                {t('carServices.finish.' + finish)}
              </label>
            ))}
          </fieldset>
        </>
      ) : null}
      {draft.category === 'INSTALLATION' ? (
        <TextAreaField label={t('carServices.partner.form.installs')} value={draft.installs} rows={3} onChange={(event) => set('installs', event.target.value)} />
      ) : null}
      {save.error ? <ErrorAlert error={save.error} /> : null}
      <div className="m-svc-form__actions">
        <Button type="submit" loading={save.isPending}>
          {t('carServices.partner.form.save')}
        </Button>
        <Button type="button" variant="link" onClick={onDone}>
          {t('carServices.partner.form.cancel')}
        </Button>
      </div>
    </form>
  );
}

function ServicesTab() {
  const { t } = useTranslation();
  const catalog = usePartnerServiceCatalog();
  const toggle = useTogglePartnerService();
  const format = useServicesFormat();
  const duration = useDurationLabel();
  const [editing, setEditing] = useState<Draft | null>(null);
  if (catalog.isLoading) return <Loading />;
  if (catalog.error) return <ErrorAlert error={catalog.error} />;
  const partners = catalog.data?.partners ?? [];
  if (partners.length === 0) return <EmptyState>{t('carServices.partner.noPartner')}</EmptyState>;
  const activePartners = partners.filter((partner) => partner.active && partner.categories.length > 0);
  return (
    <>
      {partners
        .filter((partner) => !partner.active)
        .map((partner) => (
          <Alert key={partner.id} tone="info">
            {t('carServices.partner.pending', { name: partner.name })}
          </Alert>
        ))}
      {editing ? (
        <ServiceForm initial={editing} partners={activePartners} onDone={() => setEditing(null)} />
      ) : activePartners.length > 0 ? (
        <Button onClick={() => setEditing(draftOf(null, activePartners[0]!))}>{t('carServices.partner.newService')}</Button>
      ) : null}
      {toggle.error ? <ErrorAlert error={toggle.error} /> : null}
      <ul className="m-svc-mine-list">
        {(catalog.data?.services ?? []).map((service) => (
          <li key={service.id} className="m-svc-mine">
            <div>
              <p className="m-svc-mine__title">
                <b>{service.title}</b> <Badge tone="neutral">{t('carServices.category.' + service.category)}</Badge>{' '}
                {service.status === 'PAUSED' ? <Badge tone="warning">{t('carServices.partner.paused')}</Badge> : null}
              </p>
              <p className="m-svc-small">
                {service.partner?.name} · {duration(service.durationMinutes)} ·{' '}
                {service.prices.map((price) => t('carServices.size.' + price.size) + ' ' + format.price(price.amount)).join(' · ')}
              </p>
            </div>
            <div className="m-svc-mine__end">
              <Button
                variant="secondary"
                onClick={() => {
                  const partner = activePartners.find((item) => item.id === service.partner?.id) ?? partners.find((item) => item.id === service.partner?.id);
                  if (partner) setEditing(draftOf(service, partner));
                }}
              >
                {t('carServices.partner.edit')}
              </Button>
              <Button variant="link" loading={toggle.isPending} onClick={() => toggle.mutate({ id: service.id, active: service.status === 'PAUSED' })}>
                {service.status === 'PAUSED' ? t('carServices.partner.activate') : t('carServices.partner.pause')}
              </Button>
            </div>
          </li>
        ))}
      </ul>
    </>
  );
}

function BookingsTab() {
  const { t } = useTranslation();
  const bookings = usePartnerServiceBookings();
  const action = usePartnerBookingAction();
  const format = useServicesFormat();
  if (bookings.isLoading) return <Loading />;
  if (bookings.error) return <ErrorAlert error={bookings.error} />;
  if (!bookings.data || bookings.data.length === 0) return <EmptyState>{t('carServices.partner.bookings.empty')}</EmptyState>;
  return (
    <ul className="m-svc-mine-list">
      {action.error ? <ErrorAlert error={action.error} /> : null}
      {bookings.data.map((booking) => (
        <li key={booking.id} className="m-svc-mine">
          <div>
            <p className="m-svc-mine__title">
              <b>{booking.serviceTitle}</b> <Badge tone="info">{t('carServices.bookingStatus.' + booking.status)}</Badge>
            </p>
            <p className="m-svc-small">
              {booking.code} · {format.crDateTime(booking.startsAt)} · {booking.vehicleTitle ?? ''} · {t('carServices.size.' + booking.size)}
              {booking.mobile && booking.address ? ' · ' + booking.address : ''}
              {booking.wrapColor ? ' · ' + booking.wrapColor : ''}
            </p>
            {booking.sizeDeclaredByCustomer === true ? <p className="m-svc-small">{t('carServices.vehicle.sizeDeclared')}</p> : null}
            {booking.customer ? (
              <p className="m-svc-small">{t('carServices.partner.bookings.customer', { name: booking.customer.name ?? '', phone: booking.customer.phone ?? '' })}</p>
            ) : null}
            {booking.partnerPayout !== null ? (
              <p className="m-svc-small m-svc-muted">{t('carServices.partner.bookings.payout', { amount: format.price(booking.partnerPayout) })}</p>
            ) : null}
          </div>
          {booking.status === 'CONFIRMED' ? (
            <div className="m-svc-mine__end">
              <Button variant="secondary" loading={action.isPending} onClick={() => action.mutate({ id: booking.id, action: 'complete' })}>
                {t('carServices.partner.bookings.complete')}
              </Button>
              <Button variant="link" onClick={() => action.mutate({ id: booking.id, action: 'no-show' })}>
                {t('carServices.partner.bookings.noShow')}
              </Button>
            </div>
          ) : null}
        </li>
      ))}
    </ul>
  );
}

function AnswerForm({ item }: { item: InboxItem }) {
  const { t } = useTranslation();
  const answer = useAnswerQuote();
  const decline = useDeclineQuote();
  const [price, setPrice] = useState('');
  const [days, setDays] = useState('');
  const [warranty, setWarranty] = useState('');
  const [note, setNote] = useState('');
  return (
    <form
      className="m-svc-form"
      onSubmit={(event) => {
        event.preventDefault();
        answer.mutate({ quoteId: item.quoteId, price: Number(price), workDays: Number(days), warranty: warranty.trim() || null, note: note.trim() || null });
      }}
    >
      <div className="m-svc-form__row">
        <TextField label={t('carServices.partner.quotes.price')} type="number" min={1000} required value={price} onChange={(event) => setPrice(event.target.value)} />
        <TextField label={t('carServices.partner.quotes.days')} type="number" min={1} max={90} required value={days} onChange={(event) => setDays(event.target.value)} />
        <TextField label={t('carServices.partner.quotes.warranty')} maxLength={200} value={warranty} onChange={(event) => setWarranty(event.target.value)} />
      </div>
      <TextAreaField label={t('carServices.partner.quotes.note')} maxLength={500} value={note} onChange={(event) => setNote(event.target.value)} />
      {answer.error || decline.error ? <ErrorAlert error={answer.error ?? decline.error} /> : null}
      <div className="m-svc-form__actions">
        <Button type="submit" loading={answer.isPending}>
          {t('carServices.partner.quotes.send')}
        </Button>
        <Button type="button" variant="link" loading={decline.isPending} onClick={() => decline.mutate({ quoteId: item.quoteId, note: note.trim() || null })}>
          {t('carServices.partner.quotes.decline')}
        </Button>
      </div>
    </form>
  );
}

function QuotesTab() {
  const { t } = useTranslation();
  const inbox = usePartnerQuoteInbox();
  const format = useServicesFormat();
  if (inbox.isLoading) return <Loading />;
  if (inbox.error) return <ErrorAlert error={inbox.error} />;
  if (!inbox.data || inbox.data.length === 0) return <EmptyState>{t('carServices.partner.quotes.empty')}</EmptyState>;
  return (
    <ul className="m-svc-mine-list">
      {inbox.data.map((item) => (
        <li key={item.quoteId} className="m-svc-mine m-svc-mine--stack">
          <p className="m-svc-mine__title">
            <b>
              {item.request.code} · {item.request.damageLabel ?? t('carServices.category.' + item.request.category)}
            </b>{' '}
            <Badge tone="neutral">{t('carServices.partnerQuoteStatus.' + item.status)}</Badge>
          </p>
          <p className="m-svc-small">
            {item.partnerName} · {[item.request.vehicleTitle, t('carServices.size.' + item.request.size), item.request.placeName].filter(Boolean).join(' · ')}
            {item.distanceKm !== null ? ' · ' + t('carServices.partner.quotes.distance', { km: item.distanceKm }) : ''}
          </p>
          {item.request.wrapColor ? (
            <p className="m-svc-small">
              <span className="m-svc-swatch" style={{ background: item.request.wrapColorHex ?? undefined }} aria-hidden="true" /> {item.request.wrapColor}
              {item.request.wrapFinish ? ' · ' + t('carServices.finish.' + item.request.wrapFinish) : ''}
            </p>
          ) : null}
          <p>{item.request.description}</p>
          <div className="m-svc-thumbs m-svc-thumbs--big">
            {item.request.photos.map((photo) => (photo.url ? <img key={photo.mediaId} src={photo.url} alt="" /> : null))}
          </div>
          {item.status === 'PENDING' && item.request.open ? (
            <>
              <p className="m-svc-small m-svc-muted">{t('carServices.partner.quotes.respondBy', { when: format.crDateTime(item.request.respondBy) })}</p>
              <AnswerForm item={item} />
            </>
          ) : item.price !== null ? (
            <p className="m-svc-small">{t('carServices.partner.quotes.answered', { amount: format.price(item.price), days: item.workDays ?? 0 })}</p>
          ) : !item.request.open ? (
            <p className="m-svc-small m-svc-muted">{t('carServices.partner.quotes.closed')}</p>
          ) : null}
        </li>
      ))}
    </ul>
  );
}

export function PartnerServicesPage() {
  const { t } = useTranslation();
  const [tab, setTab] = useState<Tab>('services');
  usePageMeta({ title: t('carServices.partner.title') + ' | Motoria', noindex: true });
  return (
    <div className="m-svc">
      <PageTitle subtitle={t('carServices.partner.subtitle')}>{t('carServices.partner.title')}</PageTitle>
      <div className="m-svc-tabs" role="tablist">
        {(['services', 'bookings', 'quotes'] as const).map((option) => (
          <button key={option} type="button" role="tab" aria-selected={tab === option} className={tab === option ? 'm-svc-tab m-svc-tab--on' : 'm-svc-tab'} onClick={() => setTab(option)}>
            {t('carServices.partner.tabs.' + option)}
          </button>
        ))}
      </div>
      <section role="tabpanel">{tab === 'services' ? <ServicesTab /> : tab === 'bookings' ? <BookingsTab /> : <QuotesTab />}</section>
    </div>
  );
}
