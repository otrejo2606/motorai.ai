import { describe, expect, it } from 'vitest';
import { activeFilterCount, clearFilters, parseSearch, serializeSearch, toQuery } from './searchState';

/** add-ubicacion-cercania: «Más cercanos» y «A menos de N km» en la URL de la búsqueda. */
const CRC = 'CRC' as never;
const ESCAZU = { latitude: 9.91667, longitude: -84.13333 };

describe('cercanía en la URL de búsqueda', () => {
  it('lee el lugar (código de cantón o distrito, nunca coordenadas) y el radio permitido', () => {
    const state = parseSearch(new URLSearchParams('near=102&radiusKm=25&sort=DISTANCE'), CRC);
    expect(state.near).toBe('102');
    expect(state.radiusKm).toBe(25);
    expect(state.sort).toBe('DISTANCE');
    expect(parseSearch(new URLSearchParams('near=10202'), CRC).near).toBe('10202');
  });

  it('descarta lugares mal formados, radios no permitidos y el radio sin lugar', () => {
    expect(parseSearch(new URLSearchParams('near=9.91,-84.13&radiusKm=25'), CRC)).toMatchObject({ near: null, radiusKm: null });
    expect(parseSearch(new URLSearchParams('near=802'), CRC).near).toBeNull();
    expect(parseSearch(new URLSearchParams('near=102&radiusKm=30'), CRC).radiusKm).toBeNull();
    expect(parseSearch(new URLSearchParams('radiusKm=25'), CRC).radiusKm).toBeNull();
  });

  it('escribe el lugar solo si se ordena por cercanía o hay radio, y vuelve igual', () => {
    const state = parseSearch(new URLSearchParams('near=102&radiusKm=50&sort=DISTANCE'), CRC);
    const params = serializeSearch(state, CRC);
    expect(params.get('near')).toBe('102');
    expect(params.get('radiusKm')).toBe('50');
    expect(parseSearch(params, CRC)).toEqual(state);

    const plain = parseSearch(new URLSearchParams('near=102'), CRC);
    expect(serializeSearch(plain, CRC).has('near')).toBe(false);
  });

  it('manda a la API el punto del cantón redondeado a ~1 km', () => {
    const state = parseSearch(new URLSearchParams('near=102&radiusKm=10&sort=DISTANCE'), CRC);
    const query = toQuery(state, 24, ESCAZU);
    expect(query).toMatchObject({ nearLat: 9.92, nearLng: -84.13, radiusKm: 10, sort: 'DISTANCE' });
    expect(activeFilterCount(state)).toBe(1);
  });

  it('sin punto todo funciona como siempre: sin parámetros de cercanía y con la relevancia', () => {
    const state = parseSearch(new URLSearchParams('near=102&radiusKm=10&sort=DISTANCE'), CRC);
    const query = toQuery(state, 24, null);
    expect(query.nearLat).toBeUndefined();
    expect(query.radiusKm).toBeUndefined();
    expect(query.sort).toBe('RELEVANCE');
    expect(toQuery(parseSearch(new URLSearchParams(''), CRC), 24, ESCAZU).nearLat).toBeUndefined();
  });

  it('limpiar los filtros quita el radio y conserva el lugar', () => {
    const state = clearFilters(parseSearch(new URLSearchParams('near=102&radiusKm=10&sort=DISTANCE'), CRC));
    expect(state.near).toBe('102');
    expect(state.radiusKm).toBeNull();
    expect(state.sort).toBe('DISTANCE');
  });
});
