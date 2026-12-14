import { describe, expect, it } from 'vitest';
import { buildShareLinks, listingShareUrl } from './share';

describe('listingShareUrl', () => {
  it('une el origen con la ruta del anuncio y codifica el id', () => {
    expect(listingShareUrl('https://motoria.cr/', 'abc-1')).toBe('https://motoria.cr/listings/abc-1');
    expect(listingShareUrl('https://motoria.cr', 'a/b')).toBe('https://motoria.cr/listings/a%2Fb');
  });
});

describe('buildShareLinks', () => {
  const url = 'https://motoria.cr/listings/abc-1';

  it('WhatsApp lleva «titulo — url» codificado', () => {
    const links = buildShareLinks('Toyota Corolla 2019 · ₡11 450 000', url);
    expect(links.text).toBe('Toyota Corolla 2019 · ₡11 450 000 — ' + url);
    expect(links.whatsapp).toBe('https://wa.me/?text=' + encodeURIComponent(links.text));
    expect(decodeURIComponent(links.whatsapp.split('text=')[1])).toBe(links.text);
  });

  it('Facebook solo recibe la url codificada', () => {
    expect(buildShareLinks('X', url).facebook).toBe(
      'https://www.facebook.com/sharer/sharer.php?u=https%3A%2F%2Fmotoria.cr%2Flistings%2Fabc-1',
    );
  });

  it('sin titulo comparte solo la url', () => {
    expect(buildShareLinks('  ', url).text).toBe(url);
  });
});
