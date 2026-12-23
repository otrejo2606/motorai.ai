// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { RangeSlider } from './RangeSlider';

function setup(low: number | null, high: number | null, min = 0, max = 100) {
  const onChange = vi.fn();
  render(
    <RangeSlider
      legend="Precio"
      min={min}
      max={max}
      step={10}
      low={low}
      high={high}
      onChange={onChange}
      format={String}
      formatField={String}
      lowLabel="Mínimo"
      highLabel="Máximo"
      anyLabel="Cualquiera"
    />,
  );
  const [lowSlider, highSlider] = screen.getAllByRole('slider') as HTMLInputElement[];
  return { onChange, lowSlider: lowSlider!, highSlider: highSlider! };
}

afterEach(cleanup);

describe('RangeSlider', () => {
  it('mueve el mínimo y conserva el máximo', () => {
    const { onChange, lowSlider } = setup(null, 70);
    fireEvent.change(lowSlider, { target: { value: '30' } });
    expect(onChange).toHaveBeenCalledWith(30, 70);
  });

  it('el extremo izquierdo y el derecho significan sin límite', () => {
    const { onChange, lowSlider, highSlider } = setup(30, 70);
    fireEvent.change(lowSlider, { target: { value: '0' } });
    expect(onChange).toHaveBeenLastCalledWith(null, 70);
    fireEvent.change(highSlider, { target: { value: '100' } });
    expect(onChange).toHaveBeenLastCalledWith(30, null);
  });

  it('con los dos controles juntos, uno empuja al otro en vez de trabarse', () => {
    const { onChange, lowSlider, highSlider } = setup(50, 50);
    fireEvent.change(highSlider, { target: { value: '20' } });
    expect(onChange).toHaveBeenLastCalledWith(20, 20);
    fireEvent.change(lowSlider, { target: { value: '80' } });
    expect(onChange).toHaveBeenLastCalledWith(80, 80);
  });

  it('no se deshabilita cuando hay un rango', () => {
    const { lowSlider, highSlider } = setup(null, null, 0, 100000);
    expect(lowSlider.disabled).toBe(false);
    expect(highSlider.disabled).toBe(false);
  });
});
