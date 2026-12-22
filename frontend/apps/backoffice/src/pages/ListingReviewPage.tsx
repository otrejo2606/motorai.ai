import { useState, type ReactNode } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useListing, usePublishListing, useRefreshTrustSeal, useReturnListingToSeller } from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  DeclaredStatusBadges,
  Dialog,
  EquipmentByCategory,
  ErrorAlert,
  Loading,
  PageTitle,
  PublicationStatusCard,
  TechnicalSheet,
  TextAreaField,
  TrustBadge,
  TrustSealPanel,
  TrustSealStatusBadge,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../config';
import './listing-review.css';
import { TrustSealActions } from './SuspendedTrustSealsPage';
import { ListingTiveCard } from './ListingTiveCard';
import { ListingMileageCheck } from './ListingMileageCheck';
import { ListingMileageReview } from './ListingMileageReview';

const RETURN_REASON_MAX = 400;

/** Lo que la bandeja de anuncios le pasa al abrir la revision, para volver al mismo filtro y pagina. */
export interface ListingReviewState {
  from?: string;
}

/** Lo que la revision le deja a la bandeja al terminar, para confirmar la accion. */
export interface ListingQueueState {
  done?: 'published' | 'returned';
  name?: string;
}

function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="m-dl__row">
      <dt>{label}</dt>
      <dd>{children}</dd>
    </div>
  );
}

/**
 * Revision completa de un anuncio antes de publicarlo: fotos, datos, descripcion, condiciones de venta, ficha,
 * equipamiento y estado del pago y del registro. El analista publica o lo devuelve al vendedor con un motivo.
 */
export function ListingReviewPage() {
  const { listingId } = useParams();
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const navigate = useNavigate();
  const location = useLocation();
  const backTo = (location.state as ListingReviewState | null)?.from ?? '/listings';
  const listing = useListing(listingId);
  const refreshSeal = useRefreshTrustSeal();
  const publish = usePublishListing();
  const returnToSeller = useReturnListingToSeller();
  const [returnOpen, setReturnOpen] = useState(false);
  const [reason, setReason] = useState('');
  const [reasonError, setReasonError] = useState<string | null>(null);

  if (listing.isLoading) return <Loading />;
  if (!listing.data) {
    return (
      <>
        <ErrorAlert error={listing.error} />
        <Link to={backTo}>{t('backoffice.listingReview.back')}</Link>
      </>
    );
  }

  const data = listing.data;
  const name = data.title || [data.brand, data.model, data.modelYear].filter(Boolean).join(' ') || t('listing.untitled');
  const photos = data.photos.filter((photo) => Boolean(photo.publicUrl));
  const toRepeat = data.photos.filter((photo) => photo.mustBeRepeated);
  const pending = data.status === 'PENDING_REVIEW';
  const busy = publish.isPending || returnToSeller.isPending;
  const finish = (done: ListingQueueState['done']) => {
    const state: ListingQueueState = { done, name };
    navigate(backTo, { state });
  };
  const slotLabel = (slot: string) => t('photoProtocol.slots.' + slot + '.label', { defaultValue: slot });
  // Sí/No genérico: «Al día / No al día» (declaredStatus) solo vale para marchamo y RTV, no para «Negociable».
  const yesNo = (value: boolean | null) =>
    value === null ? t('declaredStatus.notDeclared') : value ? t('common.yes') : t('common.no');

  const submitReturn = () => {
    const text = reason.trim();
    if (!text) {
      setReasonError(t('errors.LISTING_RETURN_REASON_REQUIRED'));
      return;
    }
    returnToSeller.mutate({ listingId: data.id, reason: text }, { onSuccess: () => finish('returned') });
  };

  return (
    <article className="m-review">
      <p>
        <Link to={backTo}>{t('backoffice.listingReview.back')}</Link>
      </p>
      <PageTitle subtitle={format.price(data.price, data.currency)}>{name}</PageTitle>
      <p className="m-review__badges">
        <Badge tone="neutral">{t('listingStatus.' + data.status)}</Badge>
        <TrustBadge level={data.trustLevel} />
        <TrustSealStatusBadge status={data.trustSeal?.status} />
        {data.category ? <Badge tone="neutral">{t('listingCategory.' + data.category)}</Badge> : null}
        {data.sellerKind === 'DEALER' ? (
          <Badge tone={data.stock === 'NEW' ? 'success' : 'info'}>
            {t('sellerKind.DEALER') + ' · ' + t('vehicleStock.' + (data.stock ?? 'USED'))}
          </Badge>
        ) : (
          <Badge tone="neutral">{t('sellerKind.PRIVATE')}</Badge>
        )}
      </p>

      {pending && data.trustLevel === 'NONE' ? (
        <Alert tone="warning" title={t('backoffice.listings.notVerified')} />
      ) : null}
      {toRepeat.length > 0 ? (
        <Alert tone="warning" title={t('backoffice.listingReview.photosToRepeat', { count: toRepeat.length })}>
          {toRepeat.map((photo) => slotLabel(photo.slot)).join(', ')}
        </Alert>
      ) : null}
      {!pending ? <Alert tone="info" title={t('backoffice.listingReview.notPending')} /> : null}
      {data.vehicleId ? (
        <p>
          <Link to={'/listings/' + data.id + '/report'}>{t('backoffice.vehicleReport.open')}</Link>
        </p>
      ) : null}
      <ListingMileageCheck listingId={data.id} />
      <ListingMileageReview listing={data} />
      <ErrorAlert error={publish.error} />

      {data.trustSeal ? (
        <Card
          title={t('trustSeal.backofficeTitle')}
          actions={
            <Button variant="secondary" loading={refreshSeal.isPending} onClick={() => refreshSeal.mutate(data.id)}>
              {t('trustSeal.refresh')}
            </Button>
          }
        >
          <TrustSealPanel seal={data.trustSeal} />
          {refreshSeal.isSuccess ? <Badge tone="success">{t('trustSeal.refreshed')}</Badge> : null}
          <ErrorAlert error={refreshSeal.error} />
        </Card>
      ) : null}
      {data.trustSeal && data.status === 'PUBLISHED' ? (
        <TrustSealActions listingId={data.id} suspended={data.trustSeal.status === 'SUSPENDED'} />
      ) : null}

      <ListingTiveCard listingId={data.id} />

      <Card title={t('backoffice.listingReview.photos', { count: photos.length })}>
        {photos.length === 0 ? (
          <p className="m-empty">{t('backoffice.listingReview.noPhotos')}</p>
        ) : (
          <ul className="m-review__photos">
            {photos.map((photo) => (
              <li key={photo.slot}>
                <a href={photo.publicUrl ?? ''} target="_blank" rel="noreferrer noopener">
                  <img className="m-photo" src={photo.publicUrl ?? ''} alt={slotLabel(photo.slot)} loading="lazy" />
                </a>
                <span className="m-review__photo-label">
                  {slotLabel(photo.slot)}
                  {photo.mustBeRepeated ? <Badge tone="warning">{t('backoffice.listingReview.repeat')}</Badge> : null}
                  {photo.angleStatus && ['MISMATCH', 'UNCERTAIN', 'UNAVAILABLE'].includes(photo.angleStatus) && !photo.mustBeRepeated ? (
                    <Badge tone="neutral">{t('photoAngle.status.' + photo.angleStatus)}</Badge>
                  ) : null}
                </span>
              </li>
            ))}
          </ul>
        )}
      </Card>

      <div className="m-review__grid">
        <Card title={t('backoffice.listingReview.vehicle')}>
          <dl className="m-dl">
            <Row label={t('fields.brand')}>{data.brand ?? '-'}</Row>
            <Row label={t('fields.model')}>{data.model ?? '-'}</Row>
            <Row label={t('backoffice.listingReview.year')}>{data.modelYear ?? '-'}</Row>
            <Row label={t('fields.mileage')}>
              {data.mileage === null ? '-' : t('listing.mileageValue', { value: format.number(data.mileage) })}
            </Row>
            <Row label={t('fields.fuel')}>{data.fuel ? t('fuel.' + data.fuel) : '-'}</Row>
            <Row label={t('fields.transmission')}>{data.transmission ? t('transmission.' + data.transmission) : '-'}</Row>
            <Row label={t('fields.province')}>{data.province ? t('province.' + data.province) : '-'}</Row>
            <Row label={t('fields.condition')}>{data.condition ? t('condition.' + data.condition) : '-'}</Row>
            <Row label={t('fields.plateLastDigit')}>
              {typeof data.plateLastDigit === 'number' ? t('listing.plateEndsIn', { digit: data.plateLastDigit }) : '-'}
            </Row>
          </dl>
        </Card>
        <Card title={t('backoffice.listingReview.priceAndTerms')}>
          <dl className="m-dl">
            <Row label={t('fields.price')}>{format.price(data.price, data.currency)}</Row>
            <Row label={t('backoffice.listingReview.recommended')}>
              {data.recommendedPriceMin !== null && data.recommendedPriceMax !== null
                ? format.price(data.recommendedPriceMin, data.currency) +
                  ' – ' +
                  format.price(data.recommendedPriceMax, data.currency)
                : '-'}
            </Row>
            <Row label={t('fields.negotiable')}>{yesNo(data.negotiable)}</Row>
            <Row label={t('fields.acceptsTradeIn')}>{yesNo(data.acceptsTradeIn)}</Row>
            <Row label={t('listing.notarialTransferBadge')}>
              {data.includesNotarialTransfer && data.transferCostPayer
                ? t('transfers.payer.' + data.transferCostPayer)
                : yesNo(data.includesNotarialTransfer)}
            </Row>
          </dl>
          {data.publication ? <PublicationStatusCard publication={data.publication} /> : null}
        </Card>
      </div>

      <Card title={t('fields.description')}>
        {data.description ? <p className="m-pre">{data.description}</p> : <p className="m-empty">{t('backoffice.listingReview.empty')}</p>}
      </Card>
      <Card title={t('fields.maintenanceHistory')}>
        {data.maintenanceHistory ? (
          <p className="m-pre">{data.maintenanceHistory}</p>
        ) : (
          <p className="m-empty">{t('backoffice.listingReview.empty')}</p>
        )}
      </Card>
      {data.equipment ? (
        <>
          <DeclaredStatusBadges equipment={data.equipment} />
          <TechnicalSheet
            equipment={data.equipment}
            fuel={data.fuel}
            transmission={data.transmission}
            mileage={data.mileage}
          />
          <EquipmentByCategory equipment={data.equipment} />
        </>
      ) : null}

      {pending ? (
        <div className="m-review__actions" role="group" aria-label={t('backoffice.listingReview.decision')}>
          <Button variant="secondary" disabled={busy} onClick={() => setReturnOpen(true)}>
            {t('backoffice.listingReview.returnToSeller')}
          </Button>
          <Button
            loading={publish.isPending}
            disabled={busy}
            onClick={() => publish.mutate(data.id, { onSuccess: () => finish('published') })}
          >
            {t('backoffice.listings.publish')}
          </Button>
        </div>
      ) : null}

      <Dialog
        open={returnOpen}
        title={t('backoffice.listingReview.returnTitle')}
        onClose={() => setReturnOpen(false)}
        footer={
          <>
            <Button variant="secondary" disabled={returnToSeller.isPending} onClick={() => setReturnOpen(false)}>
              {t('common.cancel')}
            </Button>
            <Button loading={returnToSeller.isPending} onClick={submitReturn}>
              {t('backoffice.listingReview.returnConfirm')}
            </Button>
          </>
        }
      >
        <p>{t('backoffice.listingReview.returnIntro')}</p>
        <TextAreaField
          label={t('backoffice.listingReview.returnReason')}
          hint={t('backoffice.listingReview.returnHint', { max: RETURN_REASON_MAX })}
          value={reason}
          maxLength={RETURN_REASON_MAX}
          rows={4}
          error={reasonError ?? undefined}
          onChange={(event) => {
            setReason(event.target.value);
            if (reasonError) setReasonError(null);
          }}
        />
        <ErrorAlert error={returnToSeller.error} />
      </Dialog>
    </article>
  );
}
