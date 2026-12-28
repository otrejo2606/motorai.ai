import { describe, expect, it } from 'vitest';
import type { ListingDetail } from '@motoria/api';
import { registryDifferences, registryState } from './registrySummary';

type Input = Pick<ListingDetail, 'brand' | 'modelYear' | 'vehicle'>;

function listing(overrides: Partial<Input> = {}, vehicle: Partial<NonNullable<Input['vehicle']>> = {}): Input {
  return {
    brand: 'Toyota',
    modelYear: 2018,
    vehicle: {
      id: 'v-1',
      countryCode: 'CR',
      status: 'REGISTRY_VERIFIED',
      transferBlocked: false,
      transferBlockedReason: null,
      registryCheckedAt: null,
      attributes: [
        { key: 'BRAND', value: 'TOYOTA', source: 'REGISTRY_AGREEMENT', verified: true },
        { key: 'YEAR', value: '2018', source: 'REGISTRY_AGREEMENT', verified: true },
      ],
      ...vehicle,
    },
    ...overrides,
  };
}

describe('resumen del registro en «Verificar y enviar»', () => {
  it('sin diferencias queda verificado, sin importar mayúsculas ni guiones', () => {
    expect(registryState(listing())).toBe('verified');
    const mercedes = listing({ brand: 'Mercedes-Benz' }, {
      attributes: [{ key: 'BRAND', value: 'MERCEDES BENZ', source: 'REGISTRY_DOCUMENT', verified: true }],
    });
    expect(registryDifferences(mercedes)).toEqual([]);
  });

  it('avisa cuando el año o la marca declarados no coinciden con el registro', () => {
    const other = listing({ brand: 'Nissan', modelYear: 2016 });
    expect(registryDifferences(other)).toEqual([
      { field: 'brand', declared: 'Nissan', registry: 'TOYOTA' },
      { field: 'year', declared: '2016', registry: '2018' },
    ]);
    expect(registryState(other)).toBe('differences');
  });

  it('lo declarado por el vendedor no cuenta como dato del registro', () => {
    const declared = listing({ modelYear: 2016 }, {
      attributes: [{ key: 'YEAR', value: '2018', source: 'SELLER_DECLARED', verified: false }],
    });
    expect(registryDifferences(declared)).toEqual([]);
  });

  it('sin datos registrales propios o sin verificar queda pendiente; un traspaso bloqueado pide revisar', () => {
    expect(registryState(listing({}, { registryDataVisible: false }))).toBe('pending');
    expect(registryState(listing({}, { status: 'REGISTRY_PENDING' }))).toBe('pending');
    expect(registryState(listing({}, { status: 'REGISTRY_IN_REVIEW' }))).toBe('inReview');
    expect(registryState(listing({}, { transferBlocked: true }))).toBe('differences');
    expect(registryState({ brand: null, modelYear: null, vehicle: null })).toBe('pending');
  });
});
