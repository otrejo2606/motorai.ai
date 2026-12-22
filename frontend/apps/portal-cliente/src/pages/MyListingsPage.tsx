import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  availabilityReference,
  needsAvailabilityCheck,
  saleForListing,
  useConfirmAvailability,
  useMyAssistedSales,
  useMyListings,
  useReactivateListing,
  useSubmitListingForReview,
  vehicleFamily,
  type ListingStatus,
  type ListingSummary,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  CertificationBadge,
  Dialog,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  TrustBadge,
  useFormat,
  useRoles,
  type Tone,
} from '@motoria/ui';
import { DEALER_ROLES, appConfig, oidcSettings } from '../config';
import { PriceDialog, SoldDialog } from './market/ListingDialogs';
import { TiveUploadPanel } from '../components/TiveUploadPanel';
import './market/market.css';
import { resumePath } from './sell/wizard';

const STATUS_TONE: Record<ListingStatus, Tone | 'neutral'> = {
  DRAFT: 'neutral',
  PENDING_REVIEW: 'info',
  PUBLISHED: 'success',
  PAUSED: 'warning',
  SOLD: 'neutral',
  EXPIRED: 'warning',
  REJECTED: 'error',
};

interface DialogTarget {
  id: string;
  price: number;
  currency: string;
  name: string;
}

export function MyListingsPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [page, setPage] = useState(0);
  const listings = useMyListings(page);
  const assistedSales = useMyAssistedSales();
  const submit = useSubmitListingForReview();
  const confirm = useConfirmAvailability();
  const reactivate = useReactivateListing();
  const roles = useRoles(oidcSettings.rolesClaim);
  const isDealer = DEALER_ROLES.some((role) => roles.includes(role));
  const [selling, setSelling] = useState<DialogTarget | null>(null);
  const [repricing, setRepricing] = useState<DialogTarget | null>(null);
  // add-lectura-tive-dekra: la tarjeta TIVE la sube solo el vendedor, tambien despues de publicar.
  const [tiveFor, setTiveFor] = useState<string | null>(null);
  const items = listings.data?.items ?? [];
  const nameOf = (listing: ListingSummary) =>
    listing.title || [listing.brand, listing.model, listing.modelYear].filter(Boolean).join(' ') || t('listing.untitled');
  const target = (listing: ListingSummary): DialogTarget => ({
    id: listing.id,
    price: listing.price,
    currency: listing.currency,
    name: nameOf(listing),
  });

  return (
    <>
      <PageTitle>{t('myListings.title')}</PageTitle>
      <p className="m-actions">
        <Link to="/sell">{t('myListings.new')}</Link>
        {isDealer ? <Link to="/dealer/import">{t('market.dealerImport.link')}</Link> : null}
      </p>
      {listings.isLoading ? <Loading /> : null}
      <ErrorAlert error={listings.error ?? submit.error ?? confirm.error ?? reactivate.error} />
      {confirm.isSuccess ? <Alert tone="success" title={t('market.availability.confirmed')} /> : null}
      {reactivate.isSuccess ? <Alert tone="success" title={t('market.paused.reactivated')} /> : null}
      {listings.data && items.length === 0 ? <EmptyState>{t('myListings.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('myListings.title')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('myListings.columns.title')}</th>
                <th scope="col">{t('myListings.columns.price')}</th>
                <th scope="col">{t('myListings.columns.status')}</th>
                <th scope="col">{t('myListings.columns.trust')}</th>
                <th scope="col">{t('myListings.columns.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((listing) => (
                <tr key={listing.id}>
                  <td>
                    {nameOf(listing)}
                    {listing.publicCode ? (
                      <span className="m-field__hint m-mylist__note">{t('commercial.code', { code: listing.publicCode })}</span>
                    ) : null}
                    {saleForListing(assistedSales.data, listing.id) ? (
                      <span className="m-field__hint m-mylist__note">
                        {t('commercial.assisted.statusShort.' + saleForListing(assistedSales.data, listing.id)?.status)}
                      </span>
                    ) : null}
                  </td>
                  <td>
                    {format.price(listing.price, listing.currency)}
                    {typeof listing.previousPrice === 'number' && listing.priceDroppedAt ? (
                      <span className="m-field__hint m-mylist__note">
                        {t('market.price.previousOn', {
                          price: format.price(listing.previousPrice, listing.currency),
                          date: format.date(listing.priceDroppedAt),
                        })}
                      </span>
                    ) : null}
                  </td>
                  <td>
                    <Badge tone={STATUS_TONE[listing.status] ?? 'neutral'}>{t('listingStatus.' + listing.status)}</Badge>
                    {listing.featuredUntil ? (
                      <>
                        {' '}
                        <Badge tone="warning">{t('myListings.featuredUntil', { date: format.date(listing.featuredUntil) })}</Badge>
                      </>
                    ) : null}
                    {listing.status === 'PAUSED' ? (
                      <span className="m-field__hint m-mylist__note">
                        {listing.pausedAt
                          ? t('market.paused.explainOn', { date: format.date(listing.pausedAt) })
                          : t('market.paused.explain')}
                      </span>
                    ) : null}
                    {listing.status === 'PUBLISHED' && availabilityReference(listing) ? (
                      <span className="m-field__hint m-mylist__note">
                        {listing.availabilityConfirmedAt
                          ? t('market.availability.lastConfirmed', { date: format.date(listing.availabilityConfirmedAt) })
                          : t('market.availability.publishedOn', { date: format.date(availabilityReference(listing) ?? '') })}
                      </span>
                    ) : null}
                    {listing.status === 'SOLD' && listing.soldVia ? (
                      <span className="m-field__hint m-mylist__note">{t('soldVia.' + listing.soldVia)}</span>
                    ) : null}
                  </td>
                  <td>
                    <TrustBadge level={listing.trustLevel} /> <CertificationBadge level={listing.certificationLevel} />
                  </td>
                  <td>
                    <div className="m-actions">
                      {(listing.status === 'DRAFT' || listing.status === 'REJECTED') && listing.vehicleId ? (
                        <Link
                          className="m-btn m-btn--secondary"
                          to={resumePath('data', { vehicleId: listing.vehicleId, listingId: listing.id })}
                        >
                          {t('myListings.continue')}
                        </Link>
                      ) : null}
                      {listing.status === 'DRAFT' && listing.vehicleId ? (
                        <Link
                          className="m-btn m-btn--secondary"
                          to={resumePath('photos', { vehicleId: listing.vehicleId, listingId: listing.id })}
                        >
                          {t('myListings.photos')}
                        </Link>
                      ) : null}
                      {listing.status === 'DRAFT' ? (
                        <Button
                          loading={submit.isPending && submit.variables === listing.id}
                          onClick={() => submit.mutate(listing.id)}
                        >
                          {t('myListings.submit')}
                        </Button>
                      ) : null}
                      {listing.status === 'PUBLISHED' && needsAvailabilityCheck(listing) ? (
                        <Button
                          loading={confirm.isPending && confirm.variables === listing.id}
                          onClick={() => confirm.mutate(listing.id)}
                        >
                          {t('market.availability.confirm')}
                        </Button>
                      ) : null}
                      {listing.status === 'PAUSED' ? (
                        <Button
                          loading={reactivate.isPending && reactivate.variables === listing.id}
                          onClick={() => reactivate.mutate(listing.id)}
                        >
                          {t('market.paused.reactivate')}
                        </Button>
                      ) : null}
                      {listing.status === 'PUBLISHED' ? (
                        <>
                          <Link className="m-btn m-btn--secondary" to={'/listings/' + encodeURIComponent(listing.id)}>
                            {t('myListings.view')}
                          </Link>
                          <Link
                            className="m-btn m-btn--accent"
                            to={'/my-listings/' + encodeURIComponent(listing.id) + '/promote'}
                          >
                            {t('myListings.promote')}
                          </Link>
                          <Link
                            className="m-btn m-btn--secondary"
                            to={'/my-listings/' + encodeURIComponent(listing.id) + '/venta-asistida'}
                          >
                            {t('commercial.assisted.link')}
                          </Link>
                        </>
                      ) : null}
                      {listing.status === 'PUBLISHED' || listing.status === 'PAUSED' ? (
                        <>
                          <Link
                            className="m-btn m-btn--secondary"
                            to={'/my-listings/' + encodeURIComponent(listing.id) + '/stats'}
                          >
                            {t('market.stats.link')}
                          </Link>
                          <Button variant="secondary" aria-haspopup="dialog" onClick={() => setRepricing(target(listing))}>
                            {t('market.price.change')}
                          </Button>
                          <Button variant="secondary" aria-haspopup="dialog" onClick={() => setSelling(target(listing))}>
                            {t('myListings.markSold')}
                          </Button>
                        </>
                      ) : null}
                      {/* La certificacion con IA es solo para carros (add-motos-cuadraciclos, add-casas-rodantes). */}
                      {vehicleFamily(listing.category) === 'CAR' &&
                      (listing.status === 'DRAFT' ||
                        listing.status === 'PENDING_REVIEW' ||
                        listing.status === 'PUBLISHED') ? (
                        <Link
                          className="m-btn m-btn--secondary"
                          to={'/listings/' + encodeURIComponent(listing.id) + '/certification'}
                        >
                          {t('myListings.certify')}
                        </Link>
                      ) : null}
                      {listing.status === 'DRAFT' || listing.status === 'PENDING_REVIEW' || listing.status === 'PUBLISHED' ? (
                        <Button variant="secondary" aria-haspopup="dialog" onClick={() => setTiveFor(listing.id)}>
                          {t('tive.upload.myListingsButton')}
                        </Button>
                      ) : null}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {listings.data && listings.data.total > listings.data.size ? (
        <Pagination page={listings.data.page} size={listings.data.size} total={listings.data.total} onChange={setPage} />
      ) : null}
      {selling ? <SoldDialog key={selling.id} listing={selling} onClose={() => setSelling(null)} /> : null}
      {repricing ? <PriceDialog key={repricing.id} listing={repricing} onClose={() => setRepricing(null)} /> : null}
      {tiveFor ? (
        <Dialog open size="wide" title={t('tive.upload.title')} onClose={() => setTiveFor(null)}>
          <TiveUploadPanel listingId={tiveFor} showTitle={false} />
        </Dialog>
      ) : null}
    </>
  );
}
