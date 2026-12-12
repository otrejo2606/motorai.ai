import { describe, expect, it } from 'vitest';
import { SELL_STEPS, isSellStep, resumePath, stepBlock } from './wizard';

const none = { vehicleId: null, listingId: null } as never;
const withVehicle = { vehicleId: 'v-1', listingId: null } as never;
const withDraft = { vehicleId: 'v-1', listingId: 'l-1' } as never;

describe('wizard de venta', () => {
  it('reconoce solo los pasos definidos', () => {
    expect(isSellStep('plate')).toBe(true);
    expect(isSellStep(null)).toBe(false);
    expect(isSellStep('admin')).toBe(false);
  });

  it('sin vehiculo solo se abre el paso de la placa', () => {
    expect(stepBlock(0, none, 0, 0)).toBeNull();
    expect(stepBlock(1, none, 0, 0)).toBe('needsVehicle');
  });

  it('las fotos piden el borrador del anuncio', () => {
    const photos = SELL_STEPS.indexOf('photos');
    expect(stepBlock(photos, withVehicle, photos - 1, photos - 1)).toBe('needsDraft');
    expect(stepBlock(photos, withDraft, photos - 1, photos - 1)).toBeNull();
  });

  it('no deja saltar a un paso no alcanzado', () => {
    expect(stepBlock(SELL_STEPS.length - 1, withDraft, 1, 1)).toBe('notReached');
  });

  it('la ruta de retomar lleva el paso y los ids', () => {
    expect(resumePath('photos', withDraft)).toBe('/sell?step=photos&vehicleId=v-1&listingId=l-1');
  });
});
