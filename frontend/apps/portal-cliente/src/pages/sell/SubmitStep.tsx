import { Link, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  safeCheckoutUrl,
  sortPhotosForGallery,
  useListing,
  usePhotoProtocol,
  useProfile,
  useSubmitListingForReview,
  vehicleFamily,
  type ListingDetail,
} from '@motoria/api';
import { Alert, Badge, Button, Card, ErrorAlert, Loading, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { RegistrySummary } from './RegistrySummary';
import { resumePath, type WizardProps } from './wizard';
import { MileageNotice } from '../listing/MileageNotice';

/** El anuncio como lo vera el comprador: portada de frente, titulo, precio, datos clave y descripcion. */
function ListingPreview({ listing }: { listing: ListingDetail }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const photos = sortPhotosForGallery(listing.photos).filter((photo) => Boolean(photo.publicUrl));
  const name = listing.title || [listing.brand, listing.model, listing.modelYear].filter(Boolean).join(' ');
  const facts = [
    listing.modelYear ? String(listing.modelYear) : null,
    listing.mileage !== null ? t('listing.mileageValue', { value: format.number(listing.mileage) }) : null,
    listing.transmission ? t('transmission.' + listing.transmission) : null,
    listing.province ? t('province.' + listing.province) : null,
  ].filter(Boolean);
  return (
    <Card title={t('sell.preview.title')}>
      <p className="m-field__hint">{t('sell.preview.body')}</p>
      <div className="m-sell-preview">
        <div>
          {photos[0]?.publicUrl ? (
            <img
              className="m-sell-preview__cover"
              src={photos[0].publicUrl}
              alt={t('sell.preview.coverAlt', { slot: t('photoProtocol.slots.' + photos[0].slot + '.label') })}
            />
          ) : (
            <p className="m-field__hint">{t('sell.preview.photosAfterReview', { count: listing.photos.length })}</p>
          )}
          {photos.length > 1 ? (
            <div className="m-sell-preview__thumbs">
              {photos.slice(1, 6).map((photo) => (
                <img key={photo.slot} src={photo.publicUrl ?? undefined} alt={t('photoProtocol.slots.' + photo.slot + '.label')} />
              ))}
            </div>
          ) : null}
        </div>
        <div>
          <h3>{name || t('sell.preview.noTitle')}</h3>
          <p className="m-sell-preview__price">
            {format.price(listing.price, listing.currency)}{' '}
            {listing.negotiable ? <Badge tone="neutral">{t('fields.negotiable')}</Badge> : null}
          </p>
          {facts.length > 0 ? <p>{facts.join(' · ')}</p> : null}
          <p className="m-pre">{listing.description || t('sell.preview.noDescription')}</p>
        </div>
      </div>
    </Card>
  );
}

/**
 * Envio a revision. Con tarifa de publicacion (add-publicacion-pagada) el vendedor paga primero: al confirmarse el pago
 * el anuncio pasa a revision y recien entonces se consulta el Registro Nacional, que confirma los datos y la
 * titularidad pero nunca impide publicar.
 */
export function SubmitStep({ listingId, go }: WizardProps) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const format = useFormat(appConfig.currency);
  const profile = useProfile();
  const listing = useListing(listingId);
  const submit = useSubmitListingForReview();
  const protocol = usePhotoProtocol(appConfig.country, Boolean(listing.data), vehicleFamily(listing.data?.category));

  if (!listingId) return null;
  if (listing.isLoading) return <Loading />;

  const identityOk = profile.data ? profile.data.identityLevel !== 'LEVEL_1' : true;
  const publication = listing.data?.publication ?? null;
  const fee = publication && !publication.paid ? publication.fee : null;

  if (submit.isSuccess && submit.data?.status === 'PENDING_REVIEW') {
    return (
      <Alert tone="success" title={t('sell.submit.successTitle')}>
        <p>{t('sell.submit.successBody')}</p>
        <p>
          <Link to="/my-listings">{t('nav.myListings')}</Link>
        </p>
      </Alert>
    );
  }

  const send = () =>
    submit.mutate(listingId, {
      onSuccess: (detail) => {
        // Con tarifa la respuesta trae a donde pagar; el anuncio sigue en borrador hasta que se confirme el pago.
        const url = safeCheckoutUrl(detail?.publication?.checkoutUrl ?? null, window.location.origin);
        if (url && url.startsWith('/')) navigate(url);
        else if (url) window.location.assign(url);
      },
    });

  // Sin datos registrales propios el paso anterior es la consulta al registro, no la ficha.
  const vehicle = listing.data?.vehicle;
  const ownVerifiedData = vehicle?.status === 'REGISTRY_VERIFIED' && vehicle.registryDataVisible !== false;

  const detail = listing.data;
  // Lo que falta se dice con el estado real del anuncio, no como una lista fija.
  const taken = new Set(detail?.photos.map((photo) => photo.slot) ?? []);
  const missingPhotos = (protocol.data ?? []).filter((slot) => slot.required && !taken.has(slot.code)).length;
  const toRepeat = detail?.photos.filter((photo) => photo.mustBeRepeated === true).length ?? 0;
  const vehicleDeclared = Boolean(detail?.brand && detail.model && detail.modelYear);
  const checks = [
    {
      key: 'vehicle',
      ok: vehicleDeclared,
      text: vehicleDeclared ? t('sell.submit.checkVehicle') : t('sell.submit.checkVehiclePending'),
      step: 'data' as const,
    },
    {
      key: 'photos',
      ok: protocol.data !== undefined && missingPhotos === 0 && toRepeat === 0,
      text:
        protocol.data === undefined
          ? t('sell.submit.checkPhotosLoading')
          : missingPhotos > 0
            ? t('sell.photos.missingTitle', { count: missingPhotos })
            : toRepeat > 0
              ? t('sell.photos.repeatTitle', { count: toRepeat })
              : t('sell.submit.checkPhotos'),
      step: 'photos' as const,
    },
    {
      key: 'identity',
      ok: identityOk,
      text: identityOk ? t('sell.submit.checkIdentity') : t('sell.submit.checkIdentityPending'),
      step: null,
    },
  ];

  return (
    <>
      {detail ? <RegistrySummary listing={detail} go={go} /> : null}
      {detail ? <ListingPreview listing={detail} /> : null}
      {/* Kilometraje por verificar: aviso con enlace para corregirlo antes de enviar. */}
      {detail ? (
        <MileageNotice
          listingId={detail.id}
          review={detail.mileageReview ?? null}
          fixHref={resumePath('data', { vehicleId: detail.vehicleId ?? undefined, listingId: detail.id })}
        />
      ) : null}
    <Card title={t('sell.submit.title')}>
      <p>{t('sell.submit.body')}</p>
      <ul className="m-sell-checks">
        {checks.map((check) => (
          <li key={check.key}>
            <Badge tone={check.ok ? 'success' : 'warning'}>{check.ok ? t('sell.submit.ready') : t('sell.submit.pending')}</Badge>{' '}
            {check.text}{' '}
            {!check.ok && check.step ? (
              <Button variant="link" onClick={() => go(check.step)}>
                {t('sell.submit.fix')}
              </Button>
            ) : null}
            {!check.ok && check.key === 'identity' ? <Link to="/identity">{t('sell.identityLink')}</Link> : null}
          </li>
        ))}
      </ul>
      {fee !== null ? (
        <Alert tone="info" title={t('sell.submit.feeTitle', { fee: format.price(fee, publication?.currency) })}>
          <p>{t('sell.submit.feeBody')}</p>
          {publication?.awaitingPayment ? <p>{t('sell.submit.awaitingPayment')}</p> : null}
        </Alert>
      ) : (
        <p className="m-field__hint">{t('sell.submit.registryAfter')}</p>
      )}
      <ErrorAlert error={submit.error ?? listing.error} />
      <div className="m-actions">
        <Button loading={submit.isPending} disabled={!identityOk} onClick={send}>
          {fee !== null ? t('sell.submit.payButton') : t('sell.submit.button')}
        </Button>
        <Button
          variant="secondary"
          onClick={() => go(ownVerifiedData ? 'vehicle' : 'lookup')}
        >
          {t('common.back')}
        </Button>
      </div>
    </Card>
    </>
  );
}
