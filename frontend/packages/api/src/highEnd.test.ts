import { describe, expect, it } from 'vitest';
import { badgesById, collectionEligible, depositFor, parseRuleList, restorationStep } from './highEnd';

describe('gama alta y colección', () => {
  const terms = {
    depositAmountCrc: 500000,
    depositAmountUsd: 1000,
    reservationDays: 7,
    collectionMinAgeYears: 25,
    inspectionValidDays: 180,
    legalNote: null,
  };

  it('cobra el depósito en la moneda del anuncio', () => {
    expect(depositFor(terms, 'USD')).toEqual({ amount: 1000, currency: 'USD' });
    expect(depositFor(terms, 'CRC')).toEqual({ amount: 500000, currency: 'CRC' });
    expect(depositFor(terms, null)).toEqual({ amount: 500000, currency: 'CRC' });
  });

  it('un clásico tiene 25 años o más sobre el año actual', () => {
    const today = new Date(2026, 11, 22);
    expect(collectionEligible(2001, 25, today)).toBe(true);
    expect(collectionEligible(2002, 25, today)).toBe(false);
    expect(collectionEligible(null, 25, today)).toBe(false);
  });

  it('ubica el nivel de restauración en el medidor', () => {
    expect(restorationStep('CONCOURS')).toBe(3);
    expect(restorationStep(null)).toBe(0);
  });

  it('limpia las listas escritas en el backoffice', () => {
    expect(parseRuleList('AMG, RS\n amg \n\nS line')).toEqual(['AMG', 'RS', 'S line']);
  });

  it('cruza las etiquetas con las tarjetas', () => {
    const map = badgesById([
      {
        listingId: 'a',
        highEnd: true,
        collection: false,
        priceOnRequest: true,
        verifiedBuyersOnly: false,
        extendedInspection: 'EXTENDED',
        reservedUntil: null,
        restorationLevel: null,
      },
    ]);
    expect(map.get('a')?.priceOnRequest).toBe(true);
    expect(map.get('b')).toBeUndefined();
  });
});
