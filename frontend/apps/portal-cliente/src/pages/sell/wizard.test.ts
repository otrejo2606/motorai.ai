import { describe, expect, it } from 'vitest';
import {
  SELL_STAGES,
  SELL_STEPS,
  isSellStep,
  resumePath,
  stageEntrySteps,
  stagePosition,
  stageTarget,
  stepBlock,
  wizardProgress,
} from './wizard';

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

describe('cuatro etapas sobre los diez pasos', () => {
  it('conserva los diez pasos de siempre (los enlaces ?step= guardados siguen valiendo)', () => {
    expect([...SELL_STEPS].sort()).toEqual(
      ['data', 'equipment', 'lookup', 'photos', 'plate', 'registry', 'sale', 'status', 'submit', 'vehicle'].sort(),
    );
    for (const step of SELL_STEPS) expect(isSellStep(step)).toBe(true);
  });

  it('cada paso pertenece a una sola etapa y las etapas siguen el orden de los pasos', () => {
    const flat = SELL_STAGES.flatMap((stage) => stage.parts.flatMap((steps) => [...steps]));
    expect(flat).toEqual([...SELL_STEPS]);
    expect(SELL_STAGES.map((stage) => stage.key)).toEqual(['car', 'photos', 'details', 'verify']);
  });

  it('ubica cada paso en su etapa y parte', () => {
    expect(stagePosition('plate')).toEqual({ stage: 0, part: 0, parts: 2 });
    expect(stagePosition('data')).toEqual({ stage: 0, part: 1, parts: 2 });
    expect(stagePosition('photos')).toEqual({ stage: 1, part: 0, parts: 1 });
    expect(stagePosition('sale')).toEqual({ stage: 2, part: 1, parts: 2 });
    // La consulta, el informe PDF y su revision son una sola parte: «Registro Nacional».
    expect(stagePosition('lookup')).toEqual({ stage: 3, part: 0, parts: 3 });
    expect(stagePosition('registry')).toEqual({ stage: 3, part: 0, parts: 3 });
    expect(stagePosition('status')).toEqual({ stage: 3, part: 0, parts: 3 });
    expect(stagePosition('submit')).toEqual({ stage: 3, part: 2, parts: 3 });
    expect(stageEntrySteps(3)).toEqual(['lookup', 'vehicle', 'submit']);
  });

  it('el avance crece con las etapas', () => {
    expect(wizardProgress('plate')).toBe(0);
    expect(wizardProgress('data')).toBe(13);
    expect(wizardProgress('photos')).toBe(25);
    expect(wizardProgress('equipment')).toBe(50);
    expect(wizardProgress('submit')).toBe(92);
  });

  it('una etapa sin requisitos queda bloqueada con su motivo', () => {
    expect(stageTarget(1, none, 0, 0)).toEqual({ step: 'photos', block: 'needsVehicle' });
    expect(stageTarget(1, withVehicle, 1, 1)).toEqual({ step: 'photos', block: 'needsDraft' });
    expect(stageTarget(3, withDraft, 1, 1)).toEqual({ step: 'lookup', block: 'notReached' });
  });

  it('al elegir una etapa se abre su parte mas avanzada ya visitada', () => {
    const sale = SELL_STEPS.indexOf('sale');
    const submit = SELL_STEPS.indexOf('submit');
    // Desde «Verificar y enviar» se vuelve a «Detalles y precio» en «Venta y citas», donde se quedo.
    expect(stageTarget(2, withDraft, submit, submit)).toEqual({ step: 'sale', block: null });
    // Desde las fotos, la etapa siguiente se abre por su primera parte.
    expect(stageTarget(2, withDraft, SELL_STEPS.indexOf('photos'), SELL_STEPS.indexOf('photos'))).toEqual({
      step: 'equipment',
      block: null,
    });
    expect(stageTarget(0, withDraft, sale, sale)).toEqual({ step: 'data', block: null });
  });
});
