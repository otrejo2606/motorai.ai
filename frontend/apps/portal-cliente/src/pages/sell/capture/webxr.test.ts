import { describe, expect, it } from 'vitest';
import { shotPosition } from './webxr';
import { SLOT_GUIDES } from './slotGuides';

const center = { x: 1, y: 0.5, z: -2 };
const forward = { x: 0, y: 0, z: -1 };

describe('shotPosition (guia de RA)', () => {
  it('el frente queda a la distancia indicada en la direccion del frente', () => {
    const p = shotPosition(center, forward, { angle: 0, distance: 3.5 } as never);
    expect(p.x).toBeCloseTo(1);
    expect(p.y).toBe(0.5);
    expect(p.z).toBeCloseTo(-5.5);
  });

  it('la trasera queda del lado opuesto', () => {
    const p = shotPosition(center, forward, { angle: 180, distance: 3.5 } as never);
    expect(p.z).toBeCloseTo(1.5);
    expect(p.x).toBeCloseTo(1);
  });

  it('derecha e izquierda son simetricas respecto del eje del vehiculo', () => {
    const right = shotPosition(center, forward, { angle: 90, distance: 3.2 } as never);
    const left = shotPosition(center, forward, { angle: 270, distance: 3.2 } as never);
    expect(right.x - center.x).toBeCloseTo(-(left.x - center.x));
    expect(right.z).toBeCloseTo(center.z);
    expect(Math.abs(right.x - center.x)).toBeCloseTo(3.2);
  });

  it('cada punto de toma de las guias queda a su distancia del centro y a la altura del centro', () => {
    for (const guide of Object.values(SLOT_GUIDES)) {
      if (!guide.ar) continue;
      const p = shotPosition(center, forward, guide.ar as never);
      expect(Math.hypot(p.x - center.x, p.z - center.z)).toBeCloseTo(guide.ar.distance);
      expect(p.y).toBe(center.y);
    }
  });
});
