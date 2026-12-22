import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  useCancelServiceBooking,
  useMyQuoteRequests,
  useMyServiceBookings,
  useRateServiceBooking,
  type ServiceBooking,
} from '@motoria/api';
import { Badge, Button, Dialog, EmptyState, ErrorAlert, Loading, PageTitle, TextAreaField } from '@motoria/ui';
import { usePageMeta } from '../../seo';
import { useGoToCheckout, useServicesFormat } from './servicesUi';
import './servicios.css';

// Mis servicios (add-servicios-carro): las reservas (pagar la pendiente, cancelar con 24 h de anticipación, calificar
// la terminada) y las solicitudes de cotización con sus respuestas.

type Tab = 'bookings' | 'quotes';

function statusTone(status: string): 'success' | 'info' | 'warning' | 'neutral' | 'error' {
  switch (status) {
    case 'CONFIRMED':
    case 'OPEN':
      return 'info';
    case 'COMPLETED':
    case 'BOOKED':
      return 'success';
    case 'PENDING_PAYMENT':
      return 'warning';
    case 'NO_SHOW':
      return 'error';
    default:
      return 'neutral';
  }
}

function RateDialog({ booking, onClose }: { booking: ServiceBooking; onClose: () => void }) {
  const { t } = useTranslation();
  const rate = useRateServiceBooking();
  const [rating, setRating] = useState(5);
  const [comment, setComment] = useState('');
  return (
    <Dialog
      open
      title={t('carServices.mine.rateTitle')}
      onClose={onClose}
      footer={
        <Button loading={rate.isPending} onClick={() => rate.mutate({ id: booking.id, rating, comment: comment.trim() || null }, { onSuccess: onClose })}>
          {t('carServices.mine.send')}
        </Button>
      }
    >
      <p>{booking.serviceTitle}</p>
      <div className="m-svc-stars" role="radiogroup" aria-label={t('carServices.mine.rateTitle')}>
        {[1, 2, 3, 4, 5].map((value) => (
          <button key={value} type="button" role="radio" aria-checked={value === rating} aria-label={String(value)} className={value <= rating ? 'm-svc-star m-svc-star--on' : 'm-svc-star'} onClick={() => setRating(value)}>
            ★
          </button>
        ))}
      </div>
      <TextAreaField label={t('carServices.mine.comment')} value={comment} maxLength={500} onChange={(event) => setComment(event.target.value)} />
      {rate.error ? <ErrorAlert error={rate.error} /> : null}
    </Dialog>
  );
}

function BookingRow({ booking, onRate }: { booking: ServiceBooking; onRate: () => void }) {
  const { t } = useTranslation();
  const format = useServicesFormat();
  const cancel = useCancelServiceBooking();
  const goToCheckout = useGoToCheckout();
  return (
    <li className="m-svc-mine">
      <div>
        <p className="m-svc-mine__title">
          <b>{booking.serviceTitle}</b> <Badge tone={statusTone(booking.status)}>{t('carServices.bookingStatus.' + booking.status)}</Badge>
        </p>
        <p className="m-svc-small">
          {booking.code} · {booking.partner?.name} · {format.crDateTime(booking.startsAt)}
        </p>
        <p className="m-svc-small m-svc-muted">
          {[booking.vehicleTitle, t('carServices.size.' + booking.size), booking.wrapColor, booking.wrapFinish ? t('carServices.finish.' + booking.wrapFinish) : null]
            .filter(Boolean)
            .join(' · ')}
        </p>
        {booking.discount > 0 && booking.discountReason ? (
          <p className="m-svc-small">
            {t('carServices.discountReason.' + booking.discountReason)}: −{format.price(booking.discount)}
          </p>
        ) : null}
        {booking.refundAmount !== null && booking.refundAmount !== undefined ? (
          <p className="m-svc-small">{t('carServices.vehicle.refundAmount', { amount: format.price(booking.refundAmount) })}</p>
        ) : null}
        {booking.packDiscountLost ? (
          <p className="m-svc-small">{t('carServices.vehicle.packDiscountLost', { amount: format.price(booking.packDiscountLost) })}</p>
        ) : null}
        {booking.rating ? <p className="m-svc-small">{t('carServices.mine.rated', { rating: booking.rating })}</p> : null}
        {cancel.error ? <ErrorAlert error={cancel.error} /> : null}
      </div>
      <div className="m-svc-mine__end">
        <b>{format.price(booking.total)}</b>
        {booking.status === 'PENDING_PAYMENT' && booking.checkoutUrl ? (
          <Button onClick={() => goToCheckout(booking.checkoutUrl)}>{t('carServices.mine.pay')}</Button>
        ) : null}
        {booking.status === 'COMPLETED' && !booking.rating ? (
          <Button variant="secondary" onClick={onRate}>
            {t('carServices.mine.rate')}
          </Button>
        ) : null}
        {booking.cancellable ? (
          <Button
            variant="link"
            loading={cancel.isPending}
            onClick={() => {
              if (window.confirm(t('carServices.mine.cancelConfirm', { code: booking.code }))) cancel.mutate({ id: booking.id });
            }}
          >
            {t('carServices.mine.cancel')}
          </Button>
        ) : null}
      </div>
    </li>
  );
}

export function MyServicesPage() {
  const { t } = useTranslation();
  const [tab, setTab] = useState<Tab>('bookings');
  const [rating, setRating] = useState<ServiceBooking | null>(null);
  const bookings = useMyServiceBookings();
  const quotes = useMyQuoteRequests();
  usePageMeta({ title: t('carServices.mine.title') + ' | Motoria', noindex: true });
  return (
    <div className="m-svc m-svc--narrow">
      <PageTitle>{t('carServices.mine.title')}</PageTitle>
      <div className="m-svc-tabs" role="tablist">
        {(['bookings', 'quotes'] as const).map((option) => (
          <button key={option} type="button" role="tab" aria-selected={tab === option} className={tab === option ? 'm-svc-tab m-svc-tab--on' : 'm-svc-tab'} onClick={() => setTab(option)}>
            {t('carServices.mine.' + option)}
          </button>
        ))}
      </div>
      {tab === 'bookings' ? (
        <section role="tabpanel">
          {bookings.isLoading ? <Loading /> : null}
          {bookings.error ? <ErrorAlert error={bookings.error} /> : null}
          {bookings.data && bookings.data.length === 0 ? (
            <EmptyState>
              {t('carServices.mine.emptyBookings')} <Link to="/servicios">{t('carServices.nav')}</Link>
            </EmptyState>
          ) : null}
          <ul className="m-svc-mine-list">
            {bookings.data?.map((booking) => <BookingRow key={booking.id} booking={booking} onRate={() => setRating(booking)} />)}
          </ul>
        </section>
      ) : (
        <section role="tabpanel">
          {quotes.isLoading ? <Loading /> : null}
          {quotes.error ? <ErrorAlert error={quotes.error} /> : null}
          {quotes.data && quotes.data.length === 0 ? (
            <EmptyState>
              {t('carServices.mine.emptyQuotes')} <Link to="/servicios/cotizar">{t('carServices.side.bodyCta')}</Link>
            </EmptyState>
          ) : null}
          <ul className="m-svc-mine-list">
            {quotes.data?.map((request) => (
              <li key={request.id} className="m-svc-mine">
                <div>
                  <p className="m-svc-mine__title">
                    <b>{request.serviceTitle ?? t('carServices.category.' + request.category)}</b>{' '}
                    <Badge tone={statusTone(request.status)}>{t('carServices.quoteStatus.' + request.status)}</Badge>
                  </p>
                  <p className="m-svc-small">
                    {request.code} · {request.vehicleTitle ?? t('carServices.size.' + request.size)} · {request.placeName}
                  </p>
                  <p className="m-svc-small m-svc-muted">{t('carServices.mine.answered', { answered: request.answered, sent: request.sent })}</p>
                </div>
                <div className="m-svc-mine__end">
                  <Link className="m-btn m-btn--secondary" to={'/mis-servicios/cotizaciones/' + encodeURIComponent(request.id)}>
                    {t('carServices.mine.compare')}
                  </Link>
                </div>
              </li>
            ))}
          </ul>
        </section>
      )}
      {rating ? <RateDialog booking={rating} onClose={() => setRating(null)} /> : null}
    </div>
  );
}
