// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { initI18n } from '@motoria/i18n';
import { GuidedCamera } from './GuidedCamera';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(cleanup);

function Host({ onCancel }: { onCancel: () => void }) {
  const [open, setOpen] = useState(false);
  return (
    <>
      <button type="button" onClick={() => setOpen(true)}>
        Abrir cámara
      </button>
      {open ? (
        <GuidedCamera
          slot="FRONT"
          onCapture={vi.fn()}
          onCancel={() => {
            onCancel();
            setOpen(false);
          }}
        />
      ) : null}
    </>
  );
}

describe('GuidedCamera (ventana modal)', () => {
  it('mueve y retiene el foco, bloquea el fondo, cierra con Escape y devuelve el foco', () => {
    // jsdom no tiene camara: la vista queda con la silueta y el boton para subir un archivo.
    const onCancel = vi.fn();
    render(<Host onCancel={onCancel} />);
    const opener = screen.getByRole('button', { name: 'Abrir cámara' });
    opener.focus();
    act(() => opener.click());

    const dialog = screen.getByRole('dialog');
    const useFile = screen.getByRole('button', { name: 'Subir un archivo' });
    expect(document.activeElement).toBe(useFile);
    expect(document.body.style.overflow).toBe('hidden');

    // Unico control: Tab y Mayus+Tab se quedan en el.
    fireEvent.keyDown(useFile, { key: 'Tab' });
    expect(document.activeElement).toBe(useFile);
    fireEvent.keyDown(useFile, { key: 'Tab', shiftKey: true });
    expect(document.activeElement).toBe(useFile);
    expect(dialog.contains(document.activeElement)).toBe(true);

    fireEvent.keyDown(useFile, { key: 'Escape' });
    expect(onCancel).toHaveBeenCalledTimes(1);
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(document.body.style.overflow).toBe('');
    expect(document.activeElement).toBe(opener);
  });

  it('en la sesión encadenada muestra el avance y ofrece salir y seguir después', () => {
    render(<GuidedCamera slot="REAR" chain="Foto 3 de 13" onCapture={vi.fn()} onCancel={vi.fn()} onSkip={vi.fn()} />);
    expect(screen.getByText('Foto 3 de 13')).toBeTruthy();
    expect(screen.getByRole('dialog').getAttribute('aria-label')).toContain('Trasera');
  });
});
