import { describe, expect, it } from 'vitest';
import { swipeStep, wrapIndex } from './PhotoLightbox';

describe('visor de fotos', () => {
  it('recorre las fotos en circulo', () => {
    expect(wrapIndex(0, 5)).toBe(0);
    expect(wrapIndex(5, 5)).toBe(0);
    expect(wrapIndex(-1, 5)).toBe(4);
    expect(wrapIndex(3, 0)).toBe(0);
  });

  it('interpreta solo deslizamientos horizontales claros', () => {
    expect(swipeStep(-120, 10)).toBe(1);
    expect(swipeStep(120, -10)).toBe(-1);
    expect(swipeStep(20, 0)).toBe(0);
    expect(swipeStep(80, 120)).toBe(0);
  });
});
