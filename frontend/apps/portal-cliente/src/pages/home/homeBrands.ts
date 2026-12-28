import type { CatalogFacetCount, CatalogMake } from '@motoria/api';

// add-logos-marcas: que marcas muestra la seccion «Buscar por marca» del inicio y en que orden. Sin componentes: se
// prueba con vitest.

/** Marcas mas comunes en Costa Rica, para ordenar cuando no hay anuncios publicados (o como desempate). */
export const CR_COMMON_MAKES: readonly string[] = [
  'TOYOTA',
  'HYUNDAI',
  'NISSAN',
  'KIA',
  'SUZUKI',
  'MITSUBISHI',
  'HONDA',
  'CHEVROLET',
  'MAZDA',
  'FORD',
  'VOLKSWAGEN',
  'BMW',
  'MERCEDES-BENZ',
  'JEEP',
  'LAND-ROVER',
  'SUBARU',
  'ISUZU',
  'LEXUS',
  'AUDI',
  'PEUGEOT',
];

export const HOME_BRANDS_SHOWN = 12;

export interface HomeBrand {
  code: string;
  name: string;
  count: number;
  logoUrl: string | null;
  inCatalog: boolean;
}

const MAKE_CODE = /^[A-Z0-9]+(?:-[A-Z0-9]+)*$/;

/**
 * Marcas de la seccion: las que tienen anuncios publicados (mas anuncios primero) y las comunes en Costa Rica que estan
 * en el catalogo, sin repetir. Con el mismo conteo manda el orden de las comunes y luego el nombre.
 */
export function homeBrands(
  facetMakes: readonly CatalogFacetCount[] | undefined,
  catalogMakes: readonly CatalogMake[] | undefined,
): HomeBrand[] {
  const catalog = new Map((catalogMakes ?? []).map((make) => [make.code, make]));
  const byCode = new Map<string, HomeBrand>();
  for (const item of facetMakes ?? []) {
    if (item.count <= 0) continue;
    const make = catalog.get(item.code);
    byCode.set(item.code, {
      code: item.code,
      name: make?.name ?? item.name ?? item.code,
      count: item.count,
      logoUrl: make?.logoUrl ?? null,
      inCatalog: item.inCatalog,
    });
  }
  for (const code of CR_COMMON_MAKES) {
    const make = catalog.get(code);
    if (!make || byCode.has(code)) continue;
    byCode.set(code, { code, name: make.name, count: 0, logoUrl: make.logoUrl ?? null, inCatalog: true });
  }
  const rank = (code: string) => {
    const index = CR_COMMON_MAKES.indexOf(code);
    return index < 0 ? CR_COMMON_MAKES.length : index;
  };
  return [...byCode.values()].sort(
    (a, b) => b.count - a.count || rank(a.code) - rank(b.code) || a.name.localeCompare(b.name),
  );
}

/** Enlace de una marca: la pagina SEO /carros/<marca> cuando es del catalogo; si no, la busqueda por ese texto. */
export function brandHref(brand: HomeBrand, fallback: (code: string) => string): string {
  return brand.inCatalog && MAKE_CODE.test(brand.code) ? '/carros/' + brand.code.toLowerCase() : fallback(brand.code);
}
