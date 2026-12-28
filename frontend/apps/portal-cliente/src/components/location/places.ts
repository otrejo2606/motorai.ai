import type { GeoCanton, GeoPlace, GeoPlaces, Province } from '@motoria/api';

// Utilidades puras sobre la tabla de cantones y distritos (add-ubicacion-cercania).

/** Cantones de una provincia, por nombre. */
export function cantonsOf(places: GeoPlaces | undefined, province: Province | '' | null | undefined): GeoCanton[] {
  if (!places || !province) return [];
  return places.cantons
    .filter((canton) => canton.province === province)
    .sort((a, b) => a.name.localeCompare(b.name, 'es'));
}

/** Lugar de un codigo de canton (3 digitos) o distrito (5 digitos); null si no existe. */
export function placeOfCode(places: GeoPlaces | undefined, code: string | null | undefined): GeoPlace | null {
  if (!places || !code) return null;
  const cantonCode = code.slice(0, 3);
  const canton = places.cantons.find((item) => item.code === cantonCode);
  if (!canton) return null;
  const base: GeoPlace = {
    province: canton.province,
    cantonCode: canton.code,
    cantonName: canton.name,
    districtCode: null,
    districtName: null,
    latitude: canton.latitude,
    longitude: canton.longitude,
  };
  if (code.length === 3) return base;
  const district = canton.districts.find((item) => item.code === code);
  return district
    ? { ...base, districtCode: district.code, districtName: district.name, latitude: district.latitude, longitude: district.longitude }
    : null;
}

/** Codigo de canton o distrito bien formado (el parametro near de la URL). */
export function isPlaceCode(value: string | null | undefined): value is string {
  return typeof value === 'string' && /^[1-7]\d{2}(\d{2})?$/.test(value);
}

function fold(value: string): string {
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim();
}

/**
 * Punto de referencia de un canton escrito como texto (por ejemplo el canton de un punto seguro), sin importar tildes ni
 * mayusculas; null si no coincide con un canton de esa provincia.
 */
export function cantonPointByName(
  places: GeoPlaces | undefined,
  province: Province,
  name: string | null | undefined,
): { latitude: number; longitude: number } | null {
  if (!places || !name) return null;
  const wanted = fold(name);
  const canton = places.cantons.find((item) => item.province === province && fold(item.name) === wanted);
  return canton ? { latitude: canton.latitude, longitude: canton.longitude } : null;
}
