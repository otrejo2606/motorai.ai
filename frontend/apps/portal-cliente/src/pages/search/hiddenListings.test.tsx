// @vitest-environment jsdom
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, renderHook, screen } from '@testing-library/react';
import { initI18n } from '@motoria/i18n';
import { HIDDEN_STORAGE_KEY, MAX_HIDDEN, hideListing, parseHidden, readHidden, unhideListings, useHiddenListings } from './hiddenListings';
import { SearchToast } from './SearchToast';

beforeAll(async () => {
  await initI18n('es').changeLanguage('es');
});

beforeEach(() => localStorage.clear());
afterEach(cleanup);

describe('«No me interesa» (localStorage)', () => {
  it('oculta, no duplica y vuelve a mostrar', () => {
    hideListing('a');
    hideListing('a');
    hideListing('b');
    expect(readHidden()).toEqual(['a', 'b']);
    expect(JSON.parse(localStorage.getItem(HIDDEN_STORAGE_KEY) ?? '[]')).toEqual(['a', 'b']);
    unhideListings(['a']);
    expect(readHidden()).toEqual(['b']);
  });

  it('ignora datos guardados invalidos y guarda como mucho los ultimos MAX_HIDDEN', () => {
    expect(parseHidden('no es json')).toEqual([]);
    expect(parseHidden('{"a":1}')).toEqual([]);
    expect(parseHidden('["a", 3, null, ""]')).toEqual(['a']);
    for (let i = 0; i <= MAX_HIDDEN; i += 1) hideListing('id-' + i);
    const ids = readHidden();
    expect(ids).toHaveLength(MAX_HIDDEN);
    expect(ids[0]).toBe('id-1');
  });

  it('el hook se actualiza al ocultar y al deshacer', () => {
    const { result } = renderHook(() => useHiddenListings());
    expect(result.current.isHidden('x')).toBe(false);
    act(() => result.current.hide('x'));
    expect(result.current.isHidden('x')).toBe(true);
    act(() => result.current.unhide(['x']));
    expect(result.current.isHidden('x')).toBe(false);
  });

  it('el aviso ofrece Deshacer y se cierra solo', () => {
    vi.useFakeTimers();
    const onUndo = vi.fn();
    const onDismiss = vi.fn();
    render(<SearchToast toast={{ key: 1, text: 'Ocultamos «Jeep» de sus resultados.', onUndo }} onDismiss={onDismiss} />);
    expect(screen.getByRole('status').textContent).toContain('Ocultamos «Jeep»');
    fireEvent.click(screen.getByRole('button', { name: 'Deshacer' }));
    expect(onUndo).toHaveBeenCalledTimes(1);
    expect(onDismiss).toHaveBeenCalledTimes(1);
    act(() => {
      vi.advanceTimersByTime(8000);
    });
    expect(onDismiss).toHaveBeenCalledTimes(2);
    vi.useRealTimers();
  });
});
