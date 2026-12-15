// @vitest-environment jsdom
import { beforeEach, describe, expect, it } from 'vitest';
import { IMPORT_PREFILL_KEY, prefillFromParsed, storeImportPrefill, takeImportPrefill } from './importPrefill';
import { parsePriceInput } from '../market/ListingDialogs';

beforeEach(() => sessionStorage.clear());

describe('pre-llenado desde el texto pegado', () => {
  it('solo los campos del formulario y con sus limites', () => {
    expect(
      prefillFromParsed({
        brand: 'Toyota',
        year: 2018,
        price: 8_500_000,
        currency: 'CRC',
        mileage: 85_000,
        transmission: 'AUTOMATIC',
        fuel: 'GASOLINE',
        province: 'HEREDIA',
        negotiable: true,
        title: '  Corolla impecable ',
        description: null,
        warnings: ['URL_IGNORED'],
      }),
    ).toEqual({
      price: 8_500_000,
      currency: 'CRC',
      mileage: 85_000,
      transmission: 'AUTOMATIC',
      province: 'HEREDIA',
      negotiable: true,
      title: 'Corolla impecable',
    });
  });

  it('descarta valores fuera de catalogo o de rango', () => {
    expect(
      prefillFromParsed({ price: 0, mileage: 1.5, province: 'MARS' as never, currency: 'EUR' as never, negotiable: null }),
    ).toEqual({});
    expect(prefillFromParsed(null)).toEqual({});
  });

  it('se aplica una sola vez', () => {
    storeImportPrefill({ price: 100 });
    expect(sessionStorage.getItem(IMPORT_PREFILL_KEY)).not.toBeNull();
    expect(takeImportPrefill()).toEqual({ price: 100 });
    expect(takeImportPrefill()).toEqual({});
  });
});

describe('precio nuevo', () => {
  it('acepta montos con separadores y rechaza invalidos o iguales', () => {
    expect(parsePriceInput('7.900.000', 8_000_000)).toEqual({ price: 7_900_000, error: null });
    expect(parsePriceInput('', 1)).toEqual({ price: null, error: 'required' });
    expect(parsePriceInput('abc', 1).error).toBe('invalid');
    expect(parsePriceInput('0', 1).error).toBe('invalid');
    expect(parsePriceInput('8000000', 8_000_000).error).toBe('same');
  });
});
