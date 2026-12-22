import { describe, expect, it } from 'vitest';
import {
  DEALER_CSV_COLUMNS,
  csvDataRowCount,
  dealerCsvTemplate,
  dealerCsvTemplateBlob,
  defaultSavedSearchName,
  hasRecentPriceDrop,
  needsAvailabilityCheck,
  priceNudge,
  safeNotificationLink,
  savedToSearchParams,
  searchParamsToSaved,
} from './market';

describe('safeNotificationLink', () => {
  it('acepta solo rutas internas del portal', () => {
    expect(safeNotificationLink('/my-listings')).toBe('/my-listings');
    expect(safeNotificationLink('/search?brand=Toyota&brand=Nissan')).toBe('/search?brand=Toyota&brand=Nissan');
    expect(safeNotificationLink('  /favorites ')).toBe('/favorites');
  });

  it('descarta enlaces externos, esquemas y rutas ambiguas', () => {
    expect(safeNotificationLink('//evil.example/x')).toBeNull();
    expect(safeNotificationLink('/\\evil.example')).toBeNull();
    expect(safeNotificationLink('https://evil.example')).toBeNull();
    expect(safeNotificationLink('javascript:alert(1)')).toBeNull();
    expect(safeNotificationLink('my-listings')).toBeNull();
    expect(safeNotificationLink('/ok\n//evil')).toBeNull();
    expect(safeNotificationLink('')).toBeNull();
    expect(safeNotificationLink(null)).toBeNull();
    expect(safeNotificationLink(undefined)).toBeNull();
  });
});

describe('priceNudge', () => {
  const base = { favorites: 4, priceMin: 9_000_000, priceMax: 11_000_000 };

  it('sugiere bajar cuando esta mas de 5 % arriba', () => {
    expect(priceNudge({ ...base, pricePosition: 8.4 })).toEqual({ percent: 8, favorites: 4, target: 10_000_000 });
  });

  it('no sugiere nada en el rango, en el umbral o sin dato', () => {
    expect(priceNudge({ ...base, pricePosition: 5 })).toBeNull();
    expect(priceNudge({ ...base, pricePosition: -12 })).toBeNull();
    expect(priceNudge({ ...base, pricePosition: null })).toBeNull();
    expect(priceNudge({ ...base, pricePosition: Number.NaN })).toBeNull();
  });

  it('sin rango no hay precio de referencia', () => {
    expect(priceNudge({ favorites: 0, priceMin: null, priceMax: null, pricePosition: 20 })).toEqual({
      percent: 20,
      favorites: 0,
      target: null,
    });
  });
});

describe('alertas: params <-> URLSearchParams', () => {
  it('guarda los filtros sin page, size ni sort y con listas repetidas', () => {
    const url = new URLSearchParams('brand=Toyota&brand=Nissan&maxPrice=9000000&currency=CRC&page=2&sort=NEWEST&size=12&q=');
    expect(searchParamsToSaved(url)).toEqual({
      brand: ['Toyota', 'Nissan'],
      currency: ['CRC'],
      maxPrice: ['9000000'],
    });
  });

  it('vuelve a la URL de busqueda de forma estable (ida y vuelta)', () => {
    const saved = { province: ['SAN_JOSE', 'HEREDIA'], brand: ['Toyota'], taxPaid: ['true'] };
    const params = savedToSearchParams(saved);
    expect(params.toString()).toBe('brand=Toyota&province=SAN_JOSE&province=HEREDIA&taxPaid=true');
    expect(searchParamsToSaved(params)).toEqual({ brand: ['Toyota'], province: ['SAN_JOSE', 'HEREDIA'], taxPaid: ['true'] });
  });

  it('ignora valores raros y claves de paginacion que lleguen de la API', () => {
    const params = savedToSearchParams({ brand: ['Kia', '', 5 as unknown as string], page: ['3'], x: [{} as unknown as string] });
    expect(params.toString()).toBe('brand=Kia&brand=5');
    expect(savedToSearchParams(null).toString()).toBe('');
  });

  it('nombre sugerido con los filtros principales', () => {
    expect(defaultSavedSearchName(new URLSearchParams('brand=Toyota&model=Toyota:Corolla&yearFrom=2015'), 'Mi alerta')).toBe(
      'Toyota Corolla 2015–',
    );
    expect(defaultSavedSearchName(new URLSearchParams('maxPrice=5'), 'Mi alerta')).toBe('Mi alerta');
  });
});

describe('plantilla CSV de agencias', () => {
  it('encabezado exacto y una fila de ejemplo con el mismo numero de columnas', () => {
    const text = dealerCsvTemplate();
    const lines = text.split('\r\n').filter(Boolean);
    expect(lines[0]).toBe('placa,precio,moneda,km,provincia,canton,transmision,titulo,descripcion,negociable');
    expect(lines[0].split(',')).toEqual([...DEALER_CSV_COLUMNS]);
    expect(lines).toHaveLength(2);
    // La descripcion lleva coma: va entre comillas.
    expect(lines[1]).toContain('"Único dueño, mantenimientos en agencia"');
    expect(csvDataRowCount(text)).toBe(1);
  });

  it('el Blob es text/csv con BOM', async () => {
    const blob = dealerCsvTemplateBlob();
    expect(blob.type).toBe('text/csv;charset=utf-8');
    const bytes = new Uint8Array(await blob.arrayBuffer());
    expect(Array.from(bytes.slice(0, 3))).toEqual([0xef, 0xbb, 0xbf]);
  });
});

describe('vigencia y rotulo de precio', () => {
  const now = new Date('2026-12-15T12:00:00Z');

  it('pregunta si sigue disponible pasados 25 dias desde la confirmacion o la publicacion', () => {
    expect(
      needsAvailabilityCheck({ status: 'PUBLISHED', availabilityConfirmedAt: '2026-11-10T00:00:00Z', publishedAt: null }, now),
    ).toBe(true);
    expect(
      needsAvailabilityCheck({ status: 'PUBLISHED', availabilityConfirmedAt: '2026-12-01T00:00:00Z', publishedAt: '2026-01-01T00:00:00Z' }, now),
    ).toBe(false);
    expect(needsAvailabilityCheck({ status: 'PUBLISHED', availabilityConfirmedAt: null, publishedAt: '2026-11-01T00:00:00Z' }, now)).toBe(true);
    expect(needsAvailabilityCheck({ status: 'PAUSED', availabilityConfirmedAt: null, publishedAt: '2026-01-01T00:00:00Z' }, now)).toBe(false);
  });

  it('«Bajó de precio» solo 14 dias y si el precio anterior era mayor', () => {
    expect(hasRecentPriceDrop({ price: 9, previousPrice: 10, priceDroppedAt: '2026-12-10T00:00:00Z' }, now)).toBe(true);
    expect(hasRecentPriceDrop({ price: 9, previousPrice: 10, priceDroppedAt: '2026-11-20T00:00:00Z' }, now)).toBe(false);
    expect(hasRecentPriceDrop({ price: 11, previousPrice: 10, priceDroppedAt: '2026-12-10T00:00:00Z' }, now)).toBe(false);
    expect(hasRecentPriceDrop({ price: 9, previousPrice: null, priceDroppedAt: null }, now)).toBe(false);
  });
});
