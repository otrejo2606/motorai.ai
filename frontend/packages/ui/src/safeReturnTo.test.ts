import { describe, expect, it } from 'vitest';
import { safeReturnTo } from './auth';

describe('safeReturnTo', () => {
  it('keeps internal paths', () => {
    expect(safeReturnTo({ returnTo: '/listings/abc?x=1' })).toBe('/listings/abc?x=1');
  });

  it('rejects other sites, backslashes and control characters', () => {
    for (const returnTo of [
      'https://evil.example',
      '//evil.example',
      '/\\evil.example',
      '/\\/evil.example',
      '/\t/evil.example',
      '/\n/evil.example',
      '/ok\u0000',
      '/\u007f',
    ]) {
      expect(safeReturnTo({ returnTo })).toBe('/');
    }
    expect(safeReturnTo(undefined)).toBe('/');
    expect(safeReturnTo({ returnTo: 42 })).toBe('/');
  });
});
