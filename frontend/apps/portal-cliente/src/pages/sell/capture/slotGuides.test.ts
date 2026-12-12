import { describe, expect, it } from 'vitest';
import { FRAME_TOLERANCE, SLOT_GUIDES, frameFit } from './slotGuides';

const front = SLOT_GUIDES.FRONT;

describe('frameFit (captura guiada, design D8)', () => {
  it('sin deteccion devuelve none', () => {
    expect(frameFit(front, null)).toBe('none');
  });

  it('una caja igual al encuadre esperado encaja', () => {
    expect(frameFit(front, { box: { ...front.frame }, score: 0.9 })).toBe('fits');
  });

  it('acepta salirse del encuadre dentro de la holgura', () => {
    const box = { ...front.frame, x: front.frame.x - FRAME_TOLERANCE + 0.001 };
    expect(frameFit(front, { box, score: 0.9 })).toBe('fits');
  });

  it('una caja fuera de la holgura queda outside', () => {
    const box = { ...front.frame, x: front.frame.x - FRAME_TOLERANCE - 0.05 };
    expect(frameFit(front, { box, score: 0.9 })).toBe('outside');
  });

  it('un vehiculo lejano (caja pequena) queda tooSmall', () => {
    const box = { x: 0.4, y: 0.4, width: 0.1, height: 0.1 };
    expect(frameFit(front, { box, score: 0.9 })).toBe('tooSmall');
  });
});

describe('SLOT_GUIDES', () => {
  const exterior = Object.entries(SLOT_GUIDES).filter(([, guide]) => guide.detectVehicle);
  const detail = Object.entries(SLOT_GUIDES).filter(([, guide]) => !guide.detectVehicle);

  it('cada toma exterior detecta el vehiculo y tiene un punto de RA distinto', () => {
    expect(exterior).toHaveLength(8);
    const angles = exterior.map(([, guide]) => guide.ar?.angle);
    expect(new Set(angles).size).toBe(8);
    for (const [, guide] of exterior) {
      expect(guide.ar).not.toBeNull();
      expect(guide.minFill).toBeGreaterThan(0);
    }
  });

  it('las tomas de detalle usan solo la silueta, sin RA', () => {
    for (const [, guide] of detail) {
      expect(guide.ar).toBeNull();
      expect(guide.minFill).toBe(0);
    }
  });

  it('todos los encuadres quedan dentro del cuadro de video', () => {
    for (const guide of Object.values(SLOT_GUIDES)) {
      const { x, y, width, height } = guide.frame;
      expect(x).toBeGreaterThanOrEqual(0);
      expect(y).toBeGreaterThanOrEqual(0);
      expect(x + width).toBeLessThanOrEqual(1);
      expect(y + height).toBeLessThanOrEqual(1);
    }
  });
});
