import { describe, expect, it } from 'vitest';
import { daysSincePublished, isNewListing, resultTags } from './resultTags';
import { fairPricePosition } from './fairPriceMeter';
import { parseSearchResults, resultPosition } from './searchReturn';
import { sponsorSlots } from '../../components/sponsors/sponsors';

const NOW = new Date('2026-12-22T12:00:00Z');
const base = {
  publishedAt: '2026-11-01T00:00:00Z',
  price: 11_200_000,
  previousPrice: null,
  priceDroppedAt: null,
  trustSeal: null,
  certificationLevel: null,
} as const;

describe('etiquetas de la tarjeta compacta', () => {
  it('Nuevo solo en los ultimos 7 dias', () => {
    expect(isNewListing('2026-12-20T00:00:00Z', NOW)).toBe(true);
    expect(isNewListing('2026-12-01T00:00:00Z', NOW)).toBe(false);
    expect(isNewListing(null, NOW)).toBe(false);
  });

  it('rebaja con monto, sello o inspeccion, en orden de prioridad', () => {
    const tags = resultTags(
      { ...base, publishedAt: '2026-12-21T00:00:00Z', previousPrice: 11_800_000, priceDroppedAt: '2026-12-20T00:00:00Z', certificationLevel: 'MOTORIA_CERTIFIED' },
      NOW,
    );
    expect(tags).toEqual([{ kind: 'new' }, { kind: 'priceDrop', amount: 600_000 }, { kind: 'inspected' }]);
    expect(resultTags(base, NOW)).toEqual([]);
  });

  it('el veredicto guardado de precio justo va primero: «Precio justo» o «Bajo el mercado», nunca «sobre el mercado»', () => {
    expect(resultTags({ ...base, fairPricePosition: 'WITHIN' }, NOW)).toEqual([{ kind: 'fairPrice' }]);
    expect(resultTags({ ...base, publishedAt: '2026-12-21T00:00:00Z', fairPricePosition: 'BELOW' }, NOW)).toEqual([
      { kind: 'belowMarket' },
      { kind: 'new' },
    ]);
    expect(resultTags({ ...base, fairPricePosition: 'ABOVE' }, NOW)).toEqual([]);
    expect(resultTags({ ...base, fairPricePosition: null }, NOW)).toEqual([]);
  });

  it('dias desde la publicacion', () => {
    expect(daysSincePublished('2026-12-22T08:00:00Z', NOW)).toBe(0);
    expect(daysSincePublished('2026-12-20T08:00:00Z', NOW)).toBe(2);
    expect(daysSincePublished(undefined, NOW)).toBeNull();
  });
});

describe('barra del precio justo', () => {
  it('el rango ocupa el tercio central y el marcador se limita a los bordes', () => {
    expect(fairPricePosition(15, 10, 20)).toBeCloseTo(50, 0);
    expect(fairPricePosition(10, 10, 20)).toBeCloseTo(33.3, 0);
    expect(fairPricePosition(100, 10, 20)).toBe(98);
    expect(fairPricePosition(0, 10, 20)).toBe(2);
  });
});

describe('navegacion entre resultados desde la ficha', () => {
  const saved = parseSearchResults(JSON.stringify({ url: '/search?bodyType=SUV', ids: ['a', 'b', 'c'], offset: 12, total: 248 }));

  it('calcula k de N y los vecinos', () => {
    expect(resultPosition(saved, 'b')).toEqual({ index: 14, total: 248, previousId: 'a', nextId: 'c', url: '/search?bodyType=SUV' });
    expect(resultPosition(saved, 'a')?.previousId).toBeNull();
    expect(resultPosition(saved, 'zzz')).toBeNull();
  });

  it('rechaza URL ajenas a la busqueda', () => {
    expect(parseSearchResults(JSON.stringify({ url: 'https://malo.example', ids: ['a'] }))).toBeNull();
    expect(parseSearchResults('{')).toBeNull();
  });
});

describe('patrocinantes intercalados', () => {
  it('cada N resultados, nunca al final', () => {
    expect([...sponsorSlots(20, 8).keys()]).toEqual([7, 15]);
    expect([...sponsorSlots(8, 8).keys()]).toEqual([]);
    expect(sponsorSlots(5, 0).size).toBe(0);
  });
});
