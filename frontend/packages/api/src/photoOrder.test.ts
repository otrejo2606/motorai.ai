import { describe, expect, it } from 'vitest';
import { sortPhotosForGallery } from './photoOrder';

describe('sortPhotosForGallery', () => {
  it('la portada es el frente, no el tablero (que llega primero por orden alfabético)', () => {
    const fromBackend = ['DASHBOARD_ODOMETER', 'ENGINE', 'FRONT', 'FRONT_LEFT', 'INTERIOR_FRONT', 'REAR', 'VIN'].map((slot) => ({ slot }));
    expect(sortPhotosForGallery(fromBackend).map((photo) => photo.slot)).toEqual([
      'FRONT',
      'FRONT_LEFT',
      'REAR',
      'INTERIOR_FRONT',
      'DASHBOARD_ODOMETER',
      'ENGINE',
      'VIN',
    ]);
  });

  it('sin foto de frente, la portada es la esquina delantera', () => {
    const photos = [{ slot: 'ENGINE' }, { slot: 'FRONT_RIGHT' }, { slot: 'FRONT_LEFT' }];
    expect(sortPhotosForGallery(photos)[0]!.slot).toBe('FRONT_LEFT');
  });

  it('las tomas desconocidas van al final y no se altera la lista original', () => {
    const photos = [{ slot: 'EXTRA_2' }, { slot: 'EXTRA_1' }, { slot: 'FRONT' }];
    expect(sortPhotosForGallery(photos).map((photo) => photo.slot)).toEqual(['FRONT', 'EXTRA_2', 'EXTRA_1']);
    expect(photos[0]!.slot).toBe('EXTRA_2');
  });
});
