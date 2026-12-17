import { describe, expect, it } from 'vitest';
import { locationErrorState } from './locationLookup';

describe('locationErrorState', () => {
  it('distingue permiso denegado, tiempo agotado y posicion no disponible', () => {
    expect(locationErrorState(1)).toBe('denied');
    expect(locationErrorState(2)).toBe('unavailable');
    expect(locationErrorState(3)).toBe('timeout');
    expect(locationErrorState(99)).toBe('unavailable');
  });
});
