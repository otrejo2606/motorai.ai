import { Link, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { safeCheckoutUrl, useListing, useProfile, useSubmitListingForReview } from '@motoria/api';
import { Alert, Button, Card, ErrorAlert, Loading, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import type { WizardProps } from './wizard';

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

  return (
    <Card title={t('sell.submit.title')}>
      <p>{t('sell.submit.body')}</p>
      <ul>
        <li>{t('sell.submit.checkVehicle')}</li>
        <li>{t('sell.submit.checkIdentity')}</li>
        <li>{t('sell.submit.checkPhotos')}</li>
      </ul>
      {fee !== null ? (
        <Alert tone="info" title={t('sell.submit.feeTitle', { fee: format.price(fee, publication?.currency) })}>
          <p>{t('sell.submit.feeBody')}</p>
          {publication?.awaitingPayment ? <p>{t('sell.submit.awaitingPayment')}</p> : null}
        </Alert>
      ) : (
        <p className="m-field__hint">{t('sell.submit.registryAfter')}</p>
      )}
      {!identityOk ? (
        <Alert tone="warning" title={t('sell.identityRequiredTitle')}>
          <p>
            <Link to="/identity">{t('sell.identityLink')}</Link>
          </p>
        </Alert>
      ) : null}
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
  );
}
