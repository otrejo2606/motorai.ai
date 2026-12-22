import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { isTireDefect, partsHref, useListingTive, type Uuid } from '@motoria/api';
import { TiveCardView } from '@motoria/ui';

/**
 * Revision tecnica verificada con la tarjeta TIVE de DEKRA en la ficha del anuncio (add-lectura-tive-dekra). Solo la
 * tarjeta confirmada por Motoria; sin placa, VIN ni numero de tarjeta, y sin logos de terceros.
 */
export function ListingTiveSection({ listingId }: { listingId: Uuid }) {
  const { t } = useTranslation();
  const tive = useListingTive(listingId);
  const card = tive.data?.verified;
  if (!card) return null;
  return (
    <section className="m-listing-section" aria-labelledby="listing-tive-title">
      <h2 id="listing-tive-title">{t('tive.listing.title')}</h2>
      <p>{t('tive.listing.verified')}</p>
      <TiveCardView card={card} />
      {/* add-marketplace-accesorios: con el carro del anuncio; llantas si la tarjeta marcó desgaste. */}
      <p className="m-listing-tive__parts">
        <Link to={partsHref(card.data.defects.some(isTireDefect) ? 'llantas' : null, { listing: listingId })}>
          {t('parts.forListing')} →
        </Link>
      </p>
    </section>
  );
}
