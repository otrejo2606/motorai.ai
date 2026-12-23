// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, renderHook } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation, useNavigate } from 'react-router-dom';
import {
  afterRemoval,
  isTypingTarget,
  neighborId,
  readOpenId,
  useOpenListing,
  useSplitKeyboard,
  withOpenId,
} from './openListing';

afterEach(cleanup);

describe('carro abierto en la URL', () => {
  it('lee v solo si es un identificador valido', () => {
    expect(readOpenId(new URLSearchParams('bodyType=SUV&v=abc-123'))).toBe('abc-123');
    expect(readOpenId(new URLSearchParams('v=<script>'))).toBeNull();
    expect(readOpenId(new URLSearchParams('bodyType=SUV'))).toBeNull();
  });

  it('cambia o quita v conservando todos los filtros', () => {
    const params = new URLSearchParams('bodyType=SUV&bodyType=PICKUP&maxPrice=18000000&v=a');
    expect(withOpenId(params, 'b').toString()).toBe('bodyType=SUV&bodyType=PICKUP&maxPrice=18000000&v=b');
    expect(withOpenId(params, null).toString()).toBe('bodyType=SUV&bodyType=PICKUP&maxPrice=18000000');
  });

  it('anterior y siguiente se detienen en los extremos', () => {
    const ids = ['a', 'b', 'c'];
    expect(neighborId(ids, 'b', 1)).toBe('c');
    expect(neighborId(ids, 'b', -1)).toBe('a');
    expect(neighborId(ids, 'c', 1)).toBeNull();
    expect(neighborId(ids, 'a', -1)).toBeNull();
    expect(neighborId(ids, null, 1)).toBe('a');
    expect(neighborId(ids, 'zzz', 1)).toBe('a');
  });

  it('al ocultar el abierto pasa al siguiente o, si era el ultimo, al anterior', () => {
    expect(afterRemoval(['a', 'b', 'c'], 'b')).toBe('c');
    expect(afterRemoval(['a', 'b', 'c'], 'c')).toBe('b');
    expect(afterRemoval(['a'], 'a')).toBeNull();
  });

  it('reconoce los campos donde las flechas son del control', () => {
    const input = document.createElement('input');
    const select = document.createElement('select');
    const button = document.createElement('button');
    expect(isTypingTarget(input)).toBe(true);
    expect(isTypingTarget(select)).toBe(true);
    expect(isTypingTarget(button)).toBe(false);
    expect(isTypingTarget(null)).toBe(false);
  });
});

/** Router de prueba que expone la ubicacion actual y el largo del historial. */
function harness(initial: string) {
  const seen: { search: string; key: string }[] = [];
  let api: ReturnType<typeof useOpenListing> | null = null;
  let navigate: ReturnType<typeof useNavigate> | null = null;
  function Probe() {
    api = useOpenListing();
    navigate = useNavigate();
    const location = useLocation();
    seen.push({ search: location.search, key: location.key });
    // useOpenListing lee window.location.search para no perder cambios recientes de los filtros.
    window.history.replaceState(null, '', '/search' + location.search);
    return null;
  }
  render(
    <MemoryRouter initialEntries={[initial]}>
      <Routes>
        <Route path="/search" element={<Probe />} />
      </Routes>
    </MemoryRouter>,
  );
  return {
    get api() {
      return api!;
    },
    get navigate() {
      return navigate!;
    },
    get search() {
      return seen[seen.length - 1].search;
    },
  };
}

describe('useOpenListing (sincronizacion con la URL)', () => {
  it('abrir agrega v, pasar a otro lo reemplaza y cerrar vuelve atras a la busqueda sin panel', () => {
    const h = harness('/search?bodyType=SUV');
    expect(h.api.openId).toBeNull();
    act(() => h.api.open('a1'));
    expect(h.search).toBe('?bodyType=SUV&v=a1');
    expect(h.api.openId).toBe('a1');
    act(() => h.api.open('b2'));
    expect(h.search).toBe('?bodyType=SUV&v=b2');
    act(() => h.api.close());
    // Una sola entrada de historial para el panel: cerrar (Atras) deja la busqueda tal como estaba.
    expect(h.search).toBe('?bodyType=SUV');
    expect(h.api.openId).toBeNull();
  });

  it('Atras del navegador cierra el panel', () => {
    const h = harness('/search?bodyType=SUV');
    act(() => h.api.open('a1'));
    act(() => h.navigate(-1));
    expect(h.api.openId).toBeNull();
    expect(h.search).toBe('?bodyType=SUV');
  });

  it('un enlace compartido abre la busqueda con el carro; cerrar quita v sin salir de la pagina', () => {
    const h = harness('/search?maxPrice=18000000&v=c3');
    expect(h.api.openId).toBe('c3');
    act(() => h.api.close());
    expect(h.search).toBe('?maxPrice=18000000');
  });
});

describe('useSplitKeyboard', () => {
  function setup(enabled = true, openId: string | null = 'b') {
    const open = vi.fn();
    const close = vi.fn();
    renderHook(() => useSplitKeyboard(enabled, ['a', 'b', 'c'], openId, open, close));
    return { open, close };
  }

  it('↓ y ↑ abren el siguiente y el anterior; Esc cierra', () => {
    const { open, close } = setup();
    fireEvent.keyDown(document.body, { key: 'ArrowDown' });
    expect(open).toHaveBeenLastCalledWith('c');
    fireEvent.keyDown(document.body, { key: 'ArrowUp' });
    expect(open).toHaveBeenLastCalledWith('a');
    fireEvent.keyDown(document.body, { key: 'Escape' });
    expect(close).toHaveBeenCalledTimes(1);
  });

  it('no actua con el foco en un campo, con un dialogo abierto ni con la vista cerrada', () => {
    const { open } = setup();
    const input = document.createElement('input');
    document.body.appendChild(input);
    fireEvent.keyDown(input, { key: 'ArrowDown' });
    expect(open).not.toHaveBeenCalled();
    input.remove();

    const dialog = document.createElement('div');
    dialog.setAttribute('aria-modal', 'true');
    document.body.appendChild(dialog);
    fireEvent.keyDown(document.body, { key: 'ArrowDown' });
    expect(open).not.toHaveBeenCalled();
    dialog.remove();

    cleanup();
    const closed = setup(false);
    fireEvent.keyDown(document.body, { key: 'ArrowDown' });
    fireEvent.keyDown(document.body, { key: 'Escape' });
    expect(closed.open).not.toHaveBeenCalled();
    expect(closed.close).not.toHaveBeenCalled();
  });

  it('F10: ↑/↓ solo actuan con el foco en la lista o el panel (o sin foco); en la cabecera se deja el desplazamiento nativo', () => {
    const { open, close } = setup();
    const header = document.createElement('header');
    const brand = document.createElement('a');
    brand.href = '/';
    header.appendChild(brand);
    const split = document.createElement('div');
    split.className = 'm-split';
    const card = document.createElement('button');
    split.appendChild(card);
    const footer = document.createElement('footer');
    const link = document.createElement('a');
    link.href = '/legal';
    footer.appendChild(link);
    document.body.append(header, split, footer);

    const fromHeader = fireEvent.keyDown(brand, { key: 'ArrowDown' });
    expect(open).not.toHaveBeenCalled();
    // No se cancela: la pagina se desplaza como siempre.
    expect(fromHeader).toBe(true);
    fireEvent.keyDown(link, { key: 'ArrowUp' });
    expect(open).not.toHaveBeenCalled();

    const fromList = fireEvent.keyDown(card, { key: 'ArrowDown' });
    expect(open).toHaveBeenLastCalledWith('c');
    expect(fromList).toBe(false);

    // Esc sigue cerrando el panel desde cualquier parte de la pagina.
    fireEvent.keyDown(brand, { key: 'Escape' });
    expect(close).toHaveBeenCalledTimes(1);
    header.remove();
    split.remove();
    footer.remove();
  });

  it('en el ultimo resultado ↓ no hace nada', () => {
    const open = vi.fn();
    renderHook(() => useSplitKeyboard(true, ['a', 'b'], 'b', open, vi.fn()));
    fireEvent.keyDown(document.body, { key: 'ArrowDown' });
    expect(open).not.toHaveBeenCalled();
  });
});

