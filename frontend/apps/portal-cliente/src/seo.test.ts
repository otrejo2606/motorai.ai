import { describe, expect, it } from 'vitest';
import { carrosSearchHref, isPrivatePath, metaDescription } from './seo';

describe('carrosSearchHref', () => {
  it('lleva cada pagina /carros a la busqueda con el mismo filtro', () => {
    expect(carrosSearchHref([])).toBe('/search');
    expect(carrosSearchHref(['toyota'])).toBe('/search?make=TOYOTA');
    expect(carrosSearchHref(['mercedes-benz', 'clase-c'])).toBe('/search?modelCode=MERCEDES-BENZ.CLASE-C');
    expect(carrosSearchHref(['provincia', 'san-jose'])).toBe('/search?province=SAN_JOSE');
  });

  it('ignora segmentos invalidos y provincias desconocidas', () => {
    expect(carrosSearchHref(['provincia', 'narnia'])).toBe('/search');
    expect(carrosSearchHref(['<script>'])).toBe('/search');
    expect(carrosSearchHref(['a', 'b', 'c'])).toBe('/search');
  });
});

describe('isPrivatePath', () => {
  it('marca las areas privadas como no indexables', () => {
    expect(isPrivatePath('/my-listings')).toBe(true);
    expect(isPrivatePath('/credit/profile')).toBe(true);
    expect(isPrivatePath('/listings/abc/certification')).toBe(true);
    expect(isPrivatePath('/listings/abc')).toBe(false);
    expect(isPrivatePath('/search')).toBe(false);
    expect(isPrivatePath('/partners/apply')).toBe(false);
  });
});

describe('metaDescription', () => {
  it('corta en una palabra y deja una sola linea', () => {
    const text = 'Toyota Hilux 2018\n' + 'muy buen estado '.repeat(20);
    const result = metaDescription(text);
    expect(result.length).toBeLessThanOrEqual(159);
    expect(result.endsWith('…')).toBe(true);
    expect(result).not.toContain('\n');
  });
});
