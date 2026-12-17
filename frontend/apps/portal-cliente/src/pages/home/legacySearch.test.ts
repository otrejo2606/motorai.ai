import { describe, expect, it } from 'vitest';
import { hasSearchParams } from '../search/searchState';

const has = (query: string) => hasSearchParams(new URLSearchParams(query));

describe('enlaces antiguos de la busqueda en la portada', () => {
  it('reconoce los parametros de busqueda', () => {
    expect(has('q=corolla')).toBe(true);
    expect(has('brand=Toyota')).toBe(true);
    expect(has('make=TOYOTA&modelCode=TOYOTA.COROLLA')).toBe(true);
    expect(has('minPrice=1000000&maxPrice=5000000')).toBe(true);
    expect(has('yearFrom=2015')).toBe(true);
    expect(has('maxMileage=80000')).toBe(true);
    expect(has('fuel=DIESEL')).toBe(true);
    expect(has('category=MOTORCYCLE')).toBe(true);
    expect(has('taxPaid=true')).toBe(true);
    expect(has('utm_source=instagram&province=SAN_JOSE')).toBe(true);
  });

  it('ignora parametros de campana, desconocidos o vacios', () => {
    expect(has('')).toBe(false);
    expect(has('utm_source=instagram&utm_medium=social&utm_campaign=dic')).toBe(false);
    expect(has('fbclid=abc')).toBe(false);
    expect(has('gclid=xyz&ref=amigo')).toBe(false);
    expect(has('foo=bar')).toBe(false);
    expect(has('q=&brand=')).toBe(false);
  });
});
