import { describe, expect, it } from 'vitest';
import { SEARCH_LIMITS, activeFilterCount, isCatalogCode, parseSearch, serializeSearch, toQuery } from './searchState';

describe('codigos del catalogo en la URL de busqueda', () => {
  it('valida marca, modelo y version como el backend', () => {
    expect(isCatalogCode('TOYOTA', 0)).toBe(true);
    expect(isCatalogCode('TOYOTA.COROLLA', 1)).toBe(true);
    expect(isCatalogCode('TOYOTA.COROLLA.2024.LE-1-8L-CVT', 2)).toBe(true);
    expect(isCatalogCode('toyota', 0)).toBe(false);
    expect(isCatalogCode('TOYOTA.COROLLA', 0)).toBe(false);
    expect(isCatalogCode('<script>', 0)).toBe(false);
    expect(isCatalogCode('A'.repeat(161), 0)).toBe(false);
  });

  it('descarta valores mal formados de la URL', () => {
    const state = parseSearch(new URLSearchParams('make=TOYOTA&make=%3Cimg%3E&modelCode=bad'), 'CRC' as never);
    expect(state.makes).toEqual(['TOYOTA']);
    expect(state.catalogModels).toEqual([]);
  });

  it('convierte los enlaces viejos de marca y modelo en codigos', () => {
    const state = parseSearch(new URLSearchParams('brand=Mercedes Benz&model=Toyota:Corolla Cross'), 'CRC' as never);
    expect(state.makes).toEqual(['MERCEDES-BENZ']);
    expect(state.catalogModels).toEqual(['TOYOTA.COROLLA-CROSS']);
  });

  it('una marca elegida por uno de sus modelos no se repite como marca', () => {
    const state = parseSearch(new URLSearchParams('make=TOYOTA&modelCode=TOYOTA.COROLLA'), 'CRC' as never);
    expect(state.makes).toEqual([]);
    expect(state.catalogModels).toEqual(['TOYOTA.COROLLA']);
  });

  it('limita la cantidad de marcas aceptadas', () => {
    const query = Array.from({ length: 50 }, (_, i) => 'make=M' + i).join('&');
    expect(parseSearch(new URLSearchParams(query), 'CRC' as never).makes).toHaveLength(SEARCH_LIMITS.brands);
  });

  it('serializar y volver a leer conserva la seleccion', () => {
    const state = parseSearch(new URLSearchParams('make=NISSAN&modelCode=TOYOTA.RAV4&version=TOYOTA.RAV4.2020.XLE'), 'CRC' as never);
    const again = parseSearch(serializeSearch(state, 'CRC' as never), 'CRC' as never);
    expect(again.makes).toEqual(state.makes);
    expect(again.catalogModels).toEqual(state.catalogModels);
    expect(again.versions).toEqual(state.versions);
  });
});

describe('atajos de agencia, nuevos y premium en la URL (add-atajos-agencia-premium)', () => {
  it('lee, envía y vuelve a escribir los atajos', () => {
    const state = parseSearch(new URLSearchParams('premium=true&sellerKind=DEALER&stock=NEW&fuel=ELECTRIC'), 'CRC');
    expect(state.premium).toBe(true);
    expect(state.sellerKind).toBe('DEALER');
    expect(state.stock).toBe('NEW');
    const query = toQuery(state, 24);
    expect(query.premium).toBe(true);
    expect(query.sellerKind).toBe('DEALER');
    expect(query.stock).toBe('NEW');
    expect(parseSearch(serializeSearch(state, 'CRC'), 'CRC')).toEqual(state);
    expect(activeFilterCount(state)).toBe(4);
  });

  it('ignora valores que no existen', () => {
    const state = parseSearch(new URLSearchParams('premium=si&sellerKind=AGENCIA&stock=SEMINUEVO'), 'CRC');
    expect(state.premium).toBe(false);
    expect(state.sellerKind).toBeNull();
    expect(state.stock).toBeNull();
  });
});

describe('seccion de casas rodantes (add-casas-rodantes)', () => {
  it('conserva category=RV en la URL y la envia a la busqueda', () => {
    const state = parseSearch(new URLSearchParams('category=RV'), 'CRC' as never);
    expect(state.category).toBe('RV');
    expect(serializeSearch(state, 'CRC' as never).get('category')).toBe('RV');
    expect(toQuery(state, 20).category).toEqual(['RV']);
  });
});
