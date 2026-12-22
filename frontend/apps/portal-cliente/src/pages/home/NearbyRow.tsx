import { useMemo } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useListings } from '@motoria/api';
import { locationLabel, useBuyerLocation } from '@motoria/ui';
import { appConfig } from '../../config';
import { ListingCard } from '../../components/ListingCard';
import { emptySearch, serializeSearch, toQuery } from '../search/searchState';

/** Carros de la fila: los mas cercanos dentro de este radio (km). */
export const NEARBY_ROW_RADIUS_KM = 50;
const NEARBY_ROW_SIZE = 8;

/**
 * «Carros cerca de usted» (add-ubicacion-cercania): solo con ubicacion del comprador y si hay anuncios a menos de
 * NEARBY_ROW_RADIUS_KM; los mas cercanos primero, con la distancia aproximada en cada tarjeta.
 */
export function NearbyRow() {
  const { t } = useTranslation();
  const { location, code } = useBuyerLocation();
  const state = useMemo(
    () => ({ ...emptySearch(appConfig.currency), near: code, radiusKm: NEARBY_ROW_RADIUS_KM, sort: 'DISTANCE' as const }),
    [code],
  );
  const latitude = location?.latitude ?? null;
  const longitude = location?.longitude ?? null;
  const query = useMemo(
    () => toQuery(state, NEARBY_ROW_SIZE, latitude !== null && longitude !== null ? { latitude, longitude } : null),
    [state, latitude, longitude],
  );
  const listings = useListings(query);
  const items = location ? (listings.data?.items ?? []) : [];
  if (!location || items.length === 0) return null;
  const href = '/search?' + serializeSearch({ ...state, radiusKm: null }, appConfig.currency).toString();
  return (
    <section className="m-home-section" aria-labelledby="home-nearby-title">
      <div className="m-home-section__header">
        <div>
          <h2 id="home-nearby-title" className="m-home-section__title">
            {t('location.nearbyTitle')}
          </h2>
          <p className="m-home-section__subtitle">
            {t('location.nearbySubtitle', { place: locationLabel(location, t('province.' + location.province)), km: NEARBY_ROW_RADIUS_KM })}
          </p>
        </div>
        <Link className="m-home-more" to={href}>
          {t('location.nearbySeeAll')} <span aria-hidden="true">→</span>
        </Link>
      </div>
      <div className="m-home-featured">
        {items.map((listing) => (
          <ListingCard key={listing.id} listing={listing} />
        ))}
      </div>
    </section>
  );
}
