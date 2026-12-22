import { describe, expect, it } from 'vitest';
import type { CatalogFacetCount, CatalogMake } from '@motoria/api';
import { brandHref, homeBrands } from './homeBrands';

function make(code: string, name: string, logoUrl: string | null = null): CatalogMake {
  return { code, name, manufacturerCode: null, vehicleTypes: ['AUTOMOVIL'], source: 'NHTSA_VPIC', active: true, logoUrl };
}

function facet(code: string, count: number, inCatalog = true): CatalogFacetCount {
  return { code, name: null, parentCode: null, yearFrom: null, yearTo: null, inCatalog, count };
}

describe('«Buscar por marca» del inicio (add-logos-marcas)', () => {
  const catalog = [
    make('TOYOTA', 'Toyota', 'https://media.test/toyota.svg'),
    make('KIA', 'Kia'),
    make('JEEP', 'Jeep', 'https://media.test/jeep.svg'),
    make('LAND-ROVER', 'Land Rover'),
    make('GEELY', 'Geely'),
  ];

  it('primero las marcas con mas anuncios, luego las comunes en Costa Rica', () => {
    const brands = homeBrands([facet('JEEP', 3), facet('GEELY', 1), facet('KIA', 3), facet('TOYOTA', 0)], catalog);
    expect(brands.map((brand) => brand.code)).toEqual(['KIA', 'JEEP', 'GEELY', 'TOYOTA', 'LAND-ROVER']);
    expect(brands[1].logoUrl).toBe('https://media.test/jeep.svg');
    expect(brands[0].logoUrl).toBeNull();
  });

  it('sin conteo usa el orden de las marcas comunes en Costa Rica', () => {
    expect(homeBrands(undefined, catalog).map((brand) => brand.code)).toEqual(['TOYOTA', 'KIA', 'JEEP', 'LAND-ROVER']);
  });

  it('enlaza a la pagina SEO de la marca o, fuera del catalogo, a la busqueda', () => {
    const [landRover] = homeBrands(undefined, [make('LAND-ROVER', 'Land Rover')]);
    expect(brandHref(landRover, (code) => '/search?make=' + code)).toBe('/carros/land-rover');
    const [other] = homeBrands([facet('marca-x', 2, false)], []);
    expect(brandHref(other, (code) => '/search?q=' + code)).toBe('/search?q=marca-x');
  });
});
