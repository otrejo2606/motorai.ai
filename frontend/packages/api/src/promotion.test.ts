import { describe, expect, it } from 'vitest';
import { httpsUrl, socialPostActions } from './promotion';

describe('socialPostActions', () => {
  it('borrador: editar, regenerar, aprobar y rechazar; no publicar', () => {
    expect(socialPostActions({ status: 'DRAFT', publisher: 'meta' })).toEqual({
      editCaption: true,
      render: true,
      approve: true,
      reject: true,
      publish: false,
      markPublished: false,
    });
  });

  it('aprobada: publicar solo con API; marcar publicada siempre', () => {
    expect(socialPostActions({ status: 'APPROVED', publisher: 'manual' }).publish).toBe(false);
    expect(socialPostActions({ status: 'APPROVED', publisher: 'manual' }).markPublished).toBe(true);
    expect(socialPostActions({ status: 'APPROVED', publisher: 'tiktok' }).publish).toBe(true);
  });

  it('fallida: reintentar, regenerar o publicar a mano; publicada y rechazada no admiten nada', () => {
    const failed = socialPostActions({ status: 'FAILED', publisher: 'meta' });
    expect(failed.publish && failed.markPublished && failed.render).toBe(true);
    for (const status of ['PUBLISHED', 'REJECTED'] as const) {
      expect(Object.values(socialPostActions({ status, publisher: 'meta' })).some(Boolean)).toBe(false);
    }
  });
});

describe('httpsUrl', () => {
  it('acepta https y descarta otros esquemas', () => {
    expect(httpsUrl('https://www.instagram.com/p/abc/')).toBe('https://www.instagram.com/p/abc/');
    expect(httpsUrl('http://example.com')).toBeNull();
    expect(httpsUrl('http://localhost:9000/motoria-public/a.jpg')).toBe('http://localhost:9000/motoria-public/a.jpg');
    expect(httpsUrl('javascript:alert(1)')).toBeNull();
    expect(httpsUrl('/relative')).toBeNull();
    expect(httpsUrl(null)).toBeNull();
  });
});
