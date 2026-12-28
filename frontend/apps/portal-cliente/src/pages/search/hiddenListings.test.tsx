// @vitest-environment jsdom
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, renderHook, screen } from '@testing-library/react';
import { initI18n } from '@motoria/i18n';
import {
  HIDDEN_STORAGE_KEY,
  MAX_HIDDEN,
  hideListing,
  mergeHidden,
  parseHidden,
  readHidden,
  setHiddenRemote,
  unhideListings,
  useHiddenListings,
  useHiddenListingsSync,
} from './hiddenListings';
import { SearchToast } from './SearchToast';

const auth = vi.hoisted(() => ({ isAuthenticated: false, user: null as { profile: { sub: string } } | null }));
const client = vi.hoisted(() => ({ put: vi.fn(), delete: vi.fn(), get: vi.fn() }));
vi.mock('react-oidc-context', () => ({ useAuth: () => auth }));
vi.mock('@motoria/api', async (original) => ({
  ...(await original<typeof import('@motoria/api')>()),
  useApiClient: () => client,
}));

beforeAll(async () => {
  await initI18n('es').changeLanguage('es');
});

beforeEach(() => localStorage.clear());
afterEach(() => {
  cleanup();
  setHiddenRemote(null);
  auth.isAuthenticated = false;
  auth.user = null;
  vi.clearAllMocks();
});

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

describe('«No me interesa» sincronizado con la cuenta', () => {
  it('fusiona sin repetir: primero la cuenta y luego lo nuevo del navegador', () => {
    expect(mergeHidden(['a', 'b'], ['b', 'c'])).toEqual(['a', 'b', 'c']);
  });

  it('con sesion fusiona la lista del navegador al iniciar y envia cada cambio al backend', async () => {
    hideListing('local-1');
    client.put.mockImplementation((path: string) =>
      Promise.resolve(path === '/me/hidden-listings' ? ['cuenta-1', 'local-1'] : undefined),
    );
    client.delete.mockResolvedValue(undefined);
    auth.isAuthenticated = true;
    auth.user = { profile: { sub: 'user-1' } };

    renderHook(() => useHiddenListingsSync());
    await act(async () => {
      await Promise.resolve();
    });
    expect(client.put).toHaveBeenCalledWith('/me/hidden-listings', { listingIds: ['local-1'] });
    expect(readHidden()).toEqual(['cuenta-1', 'local-1']);

    hideListing('nuevo');
    expect(client.put).toHaveBeenCalledWith('/me/hidden-listings/nuevo');
    unhideListings(['cuenta-1']);
    expect(client.delete).toHaveBeenCalledWith('/me/hidden-listings/cuenta-1');
    expect(readHidden()).toEqual(['local-1', 'nuevo']);
  });

  it('sin sesion solo usa el navegador', () => {
    renderHook(() => useHiddenListingsSync());
    hideListing('x');
    expect(client.put).not.toHaveBeenCalled();
    expect(readHidden()).toEqual(['x']);
  });
});
