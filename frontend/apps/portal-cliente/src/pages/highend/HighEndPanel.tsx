import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import { useHighEndContact, type HighEndListing, type ListingDetail } from '@motoria/api';
import { Alert, errorCode, useErrorMessage, useFormat, useSignIn } from '@motoria/ui';
import { appConfig } from '../../config';
import { AdvisorButton } from './AdvisorDialog';
import './highEnd.css';

/**
 * Bloque «Gama alta» en la ficha normal (add-gama-alta-coleccion): inspección extendida vigente, «Precio a consultar»
 * con «Solicitar precio», «Hablar con asesor» y, si el vendedor lo pidió, el contacto solo para compradores verificados.
 */
export function HighEndPanel({ listing, highEnd }: { listing: ListingDetail; highEnd: HighEndListing }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const reservedUntil = highEnd.reservedUntil;
  const inspection = highEnd.inspection?.kind === 'EXTENDED' && highEnd.inspection.current ? highEnd.inspection : null;
  return (
    <section className="m-he-panel" aria-labelledby="m-he-panel-title">
      <p className="m-he-panel__eyebrow" id="m-he-panel-title">
        {t('highEnd.eyebrow.HIGH_END')}
      </p>
      {inspection ? (
        <p className="m-he-panel__inspection">
          <span className="m-he-tag">{t('highEnd.card.extendedInspection')}</span>
          {t('highEnd.detail.extendedInspectionBy', {
            points: inspection.pointsChecked,
            partner: inspection.partnerName,
            date: format.date(inspection.inspectedOn),
          })}
        </p>
      ) : null}
      {reservedUntil ? (
        <p className="m-he-panel__reserved">
          {highEnd.reservedByMe
            ? t('highEnd.detail.reservedByYou', { date: format.date(reservedUntil) })
            : t('highEnd.detail.reservedUntil', { date: format.date(reservedUntil) })}
        </p>
      ) : null}
      {highEnd.priceOnRequest && !highEnd.owner ? <p>{t('highEnd.detail.priceOnRequestNote')}</p> : null}
      {highEnd.owner ? (
        <p>
          <Link to={'/my-listings/' + encodeURIComponent(listing.id) + '/gama-alta'}>{t('highEnd.detail.ownerEdit')}</Link>
        </p>
      ) : (
        <div className="m-he-panel__actions">
          {highEnd.priceOnRequest ? (
            <AdvisorButton listingId={listing.id} kind="PRICE" className="m-he-btn m-he-btn--gold">
              {t('highEnd.detail.askPrice')}
            </AdvisorButton>
          ) : null}
          <AdvisorButton
            listingId={listing.id}
            kind="ADVISOR"
            className={highEnd.priceOnRequest ? 'm-he-btn m-he-btn--ghost' : 'm-he-btn m-he-btn--gold'}
          >
            {t('highEnd.detail.talkAdvisor')}
          </AdvisorButton>
          {highEnd.verifiedBuyersOnly && listing.sellerWhatsapp ? <VerifiedContact listingId={listing.id} /> : null}
        </div>
      )}
      {highEnd.verifiedBuyersOnly ? (
        <p className="m-he-panel__note">
          <strong>{t('highEnd.detail.verifiedOnly')}.</strong> {t('highEnd.detail.verifiedOnlyNote')}
        </p>
      ) : null}
    </section>
  );
}

/** «Escribir al vendedor» para compradores verificados: el backend revisa la identidad antes de dar el enlace. */
export function VerifiedContact({ listingId }: { listingId: string }) {
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const contact = useHighEndContact();
  const message = useErrorMessage();
  const needsIdentity = errorCode(contact.error) === 'HIGH_END_VERIFIED_BUYERS_ONLY';
  return (
    <>
      <button
        type="button"
        className="m-he-btn m-he-btn--ghost"
        disabled={contact.isPending}
        onClick={() => {
          if (!auth.isAuthenticated) {
            signIn();
            return;
          }
          contact.mutate(listingId, { onSuccess: ({ url }) => window.location.assign(url) });
        }}
      >
        {t('highEnd.detail.writeSeller')}
      </button>
      {contact.error ? (
        <Alert tone={needsIdentity ? 'info' : 'error'}>
          <p>{message(contact.error)}</p>
          {needsIdentity ? <Link to="/identity">{t('highEnd.detail.verifyIdentity')}</Link> : null}
        </Alert>
      ) : null}
    </>
  );
}
