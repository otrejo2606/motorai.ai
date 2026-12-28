import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useGeoPlaces } from '@motoria/api';
import { locationCode, useBuyerLocation } from '@motoria/ui';
import { placeOfCode } from '../../components/location/places';
import { LocationDialog } from '../../components/location/LocationDialog';
import { RADII_KM, type SearchOriginPoint, type SearchState } from './searchState';
import type { SearchPatch } from './SearchFilters';
import '../../components/location/location.css';

// Cercania en la busqueda (add-ubicacion-cercania): «Más cercanos», «A menos de N km» y el punto que va a la API.

/**
 * Punto de referencia del lugar near de la busqueda: el de la ubicacion del comprador si es el mismo lugar, si no el de
 * la tabla de cantones (un enlace compartido con near de otro lugar). null mientras no hay lugar o no cargo la tabla.
 */
export function useSearchOrigin(state: Pick<SearchState, 'near'>): SearchOriginPoint | null {
  const { location } = useBuyerLocation();
  const own = location !== null && state.near !== null && locationCode(location) === state.near;
  const places = useGeoPlaces(state.near !== null && !own);
  if (state.near === null) return null;
  if (own && location) return { latitude: location.latitude, longitude: location.longitude };
  const place = placeOfCode(places.data, state.near);
  return place ? { latitude: place.latitude, longitude: place.longitude } : null;
}

/**
 * Con ubicacion del comprador, el near de la URL la sigue mientras se use «Más cercanos» o un radio: al cambiar de
 * lugar en el encabezado, la busqueda se recalcula. Sin ubicacion se respeta el near del enlace.
 */
export function useFollowBuyerLocation(state: SearchState, update: (patch: SearchPatch) => void): void {
  const { code } = useBuyerLocation();
  const nearby = state.sort === 'DISTANCE' || state.radiusKm !== null;
  useEffect(() => {
    if (code !== null && nearby && state.near !== code) update({ near: code });
  }, [code, nearby, state.near, update]);
}

/** Opciones de orden visibles: «Más cercanos» solo cuando hay un lugar de referencia. */
export function canSortByDistance(state: Pick<SearchState, 'near'>, buyerCode: string | null): boolean {
  return buyerCode !== null || state.near !== null;
}

/** Cambio de orden: «Más cercanos» fija near con el lugar del comprador. */
export function sortPatch(sort: SearchState['sort'], state: SearchState, buyerCode: string | null): SearchPatch {
  if (sort === 'DISTANCE') return { sort, near: buyerCode ?? state.near };
  return { sort };
}

/**
 * Filtro «Distancia» junto al orden: con ubicacion, «Cualquier distancia» o «A menos de N km»; sin ella, un enlace que
 * abre el dialogo de ubicacion.
 */
export function NearbyControls({ state, onChange }: { state: SearchState; onChange: (patch: SearchPatch) => void }) {
  const { t } = useTranslation();
  const { code } = useBuyerLocation();
  const [dialog, setDialog] = useState(false);
  const near = code ?? state.near;
  if (near === null) {
    return (
      <>
        {/* En pantallas angostas se ve el texto corto; el nombre accesible es siempre el completo. */}
        <button
          type="button"
          className="m-search-link m-nearby-controls__set"
          aria-label={t('location.setForNearby')}
          onClick={() => setDialog(true)}
        >
          <span className="m-nearby-controls__long">{t('location.setForNearby')}</span>
          <span className="m-nearby-controls__short" aria-hidden="true">
            {t('location.setForNearbyShort')}
          </span>
        </button>
        <LocationDialog open={dialog} onClose={() => setDialog(false)} />
      </>
    );
  }
  return (
    <label className="m-search-sort m-nearby-controls">
      <span>{t('location.radiusLabel')}</span>
      <select
        className="m-input"
        value={state.radiusKm ?? ''}
        onChange={(event) => {
          const value = event.target.value === '' ? null : Number(event.target.value);
          onChange({ radiusKm: value, near: value === null && state.sort !== 'DISTANCE' ? state.near : near });
        }}
      >
        <option value="">{t('location.radiusAny')}</option>
        {RADII_KM.map((km) => (
          <option key={km} value={km}>
            {t('location.radiusOption', { km })}
          </option>
        ))}
      </select>
    </label>
  );
}
