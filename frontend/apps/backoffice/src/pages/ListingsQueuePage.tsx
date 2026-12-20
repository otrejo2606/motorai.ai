import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { LISTING_STATUSES, useBackofficeListings } from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  TrustBadge,
  TrustSealStatusBadge,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../config';
import { pageFrom, statusFrom } from './params';
import type { ListingQueueState, ListingReviewState } from './ListingReviewPage';
import './listing-review.css';

export function ListingsQueuePage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [searchParams, setSearchParams] = useSearchParams();
  const status = statusFrom(searchParams, LISTING_STATUSES, 'PENDING_REVIEW');
  const page = pageFrom(searchParams);
  const listings = useBackofficeListings(status, page);
  const location = useLocation();
  const navigate = useNavigate();
  const done = (location.state as ListingQueueState | null)?.done;
  const doneName = (location.state as ListingQueueState | null)?.name ?? '';
  const reviewState: ListingReviewState = { from: location.pathname + location.search };
  const statusOptions = useEnumOptions(LISTING_STATUSES, 'listingStatus');
  const items = listings.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('backoffice.listings.subtitle')}>{t('backoffice.listings.title')}</PageTitle>
      <SelectField
        label={t('backoffice.statusFilter')}
        options={statusOptions}
        value={status}
        onChange={(event) => setSearchParams({ status: event.target.value })}
      />
      {done ? (
        <Alert tone="success" title={t('backoffice.listingReview.done.' + done, { name: doneName })} />
      ) : null}
      {listings.isLoading ? <Loading /> : null}
      <ErrorAlert error={listings.error} />
      {listings.data && items.length === 0 ? <EmptyState>{t('backoffice.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('backoffice.listings.title')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('myListings.columns.title')}</th>
                <th scope="col">{t('myListings.columns.price')}</th>
                <th scope="col">{t('myListings.columns.trust')}</th>
                <th scope="col">{t('backoffice.columns.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((listing) => {
                const name =
                  listing.title ||
                  [listing.brand, listing.model, listing.modelYear].filter(Boolean).join(' ') ||
                  t('listing.untitled');
                const meta = [
                  listing.category ? t('listingCategory.' + listing.category) : null,
                  listing.mileage !== null ? t('listing.mileageValue', { value: format.number(listing.mileage) }) : null,
                  listing.province ? t('province.' + listing.province) : null,
                ]
                  .filter(Boolean)
                  .join(' · ');
                return (
                  <tr key={listing.id}>
                    <td>
                      <span className="m-queue__vehicle">
                        {listing.coverPhotoUrl ? (
                          <img className="m-queue__thumb" src={listing.coverPhotoUrl} alt="" loading="lazy" />
                        ) : (
                          <span className="m-queue__thumb" aria-hidden="true" />
                        )}
                        <span>
                          <Link to={'/listings/' + listing.id} state={reviewState}>
                            {name}
                          </Link>
                          {meta ? <span className="m-queue__meta">{meta}</span> : null}
                          {listing.sellerKind === 'DEALER' ? (
                            <Badge tone={listing.stock === 'NEW' ? 'success' : 'info'}>
                              {t('sellerKind.DEALER') + ' · ' + t('vehicleStock.' + (listing.stock ?? 'USED'))}
                            </Badge>
                          ) : null}
                        </span>
                      </span>
                    </td>
                    <td>{format.price(listing.price, listing.currency)}</td>
                    <td>
                      <TrustBadge level={listing.trustLevel} />{' '}
                      <TrustSealStatusBadge status={listing.trustSeal?.status} />
                    </td>
                    <td>
                      <Button
                        variant={listing.status === 'PENDING_REVIEW' ? 'primary' : 'secondary'}
                        onClick={() => navigate('/listings/' + listing.id, { state: reviewState })}
                      >
                        {listing.status === 'PENDING_REVIEW'
                          ? t('backoffice.listingReview.review')
                          : t('backoffice.listingReview.view')}
                      </Button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      ) : null}
      {listings.data && listings.data.total > listings.data.size ? (
        <Pagination
          page={listings.data.page}
          size={listings.data.size}
          total={listings.data.total}
          onChange={(next) => setSearchParams({ status, page: String(next) })}
        />
      ) : null}
    </>
  );
}
