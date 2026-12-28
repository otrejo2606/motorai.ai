// @vitest-environment jsdom
import { useState } from 'react';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { BrowserRouter, Link, Route, Routes, useLocation, useNavigate, useNavigationType } from 'react-router-dom';
import { initI18n } from '@motoria/i18n';
import { SaveStatus, UnsavedChangesGuard, saveStateOf } from './unsavedChanges';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

beforeEach(() => {
  window.history.replaceState(null, '', '/');
});

afterEach(() => cleanup());

const onSave = vi.fn<() => Promise<boolean>>();

function Form() {
  const [name, setName] = useState('Ana');
  const [savedName, setSavedName] = useState('Ana');
  return (
    <>
      <label>
        Nombre
        <input value={name} onChange={(event) => setName(event.target.value)} />
      </label>
      <UnsavedChangesGuard
        when={name !== savedName}
        onSave={async () => {
          const ok = await onSave();
          if (ok) setSavedName(name);
          return ok;
        }}
      />
    </>
  );
}

function Where() {
  const location = useLocation();
  const type = useNavigationType();
  return <output data-testid="where">{location.pathname + location.search + ' ' + type}</output>;
}

function Start() {
  const navigate = useNavigate();
  return (
    <button type="button" onClick={() => navigate('/perfil')}>
      Abrir perfil
    </button>
  );
}

function show() {
  return render(
    <BrowserRouter>
      <nav>
        <Link to="/servicios" state={{ desde: 'menu' }}>
          Servicios
        </Link>
        <a href="https://example.org/fuera">Otro sitio</a>
        <a href="/servicios" target="_blank" rel="noreferrer">
          Servicios en otra pestaña
        </a>
      </nav>
      <Where />
      <Routes>
        <Route path="/" element={<Start />} />
        <Route path="/perfil" element={<Form />} />
        <Route path="/servicios" element={<p>Página de servicios</p>} />
      </Routes>
    </BrowserRouter>,
  );
}

const where = () => screen.getByTestId('where').textContent;

/** Abre el formulario con una entrada previa en el historial («/» → «/perfil») y lo edita. */
function openAndEdit() {
  show();
  fireEvent.click(screen.getByRole('button', { name: 'Abrir perfil' }));
  expect(where()).toBe('/perfil PUSH');
  fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Ana María' } });
}

async function goBack() {
  await act(async () => {
    window.history.back();
    // jsdom entrega popstate en una tarea posterior; la guarda repone la entrada con otra.
    await new Promise((resolve) => setTimeout(resolve, 30));
  });
}

describe('UnsavedChangesGuard', () => {
  beforeEach(() => {
    onSave.mockReset();
    onSave.mockResolvedValue(true);
  });

  it('sin cambios, los enlaces y Atrás navegan sin preguntar', async () => {
    show();
    fireEvent.click(screen.getByRole('button', { name: 'Abrir perfil' }));
    fireEvent.click(screen.getByRole('link', { name: 'Servicios' }));
    expect(where()).toBe('/servicios PUSH');
    await goBack();
    expect(where()).toBe('/perfil POP');
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('con cambios, un enlace interno abre el diálogo y «Seguir editando» conserva lo escrito', () => {
    openAndEdit();
    fireEvent.click(screen.getByRole('link', { name: 'Servicios' }));
    const dialog = screen.getByRole('dialog', { name: 'Tiene cambios sin guardar' });
    expect(dialog.getAttribute('aria-modal')).toBe('true');
    expect(where()).toBe('/perfil PUSH');

    fireEvent.click(screen.getByRole('button', { name: 'Seguir editando' }));
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(where()).toBe('/perfil PUSH');
    expect((screen.getByLabelText('Nombre') as HTMLInputElement).value).toBe('Ana María');
    expect(onSave).not.toHaveBeenCalled();
  });

  it('«Descartar cambios» sigue al destino del enlace conservando su state', () => {
    openAndEdit();
    fireEvent.click(screen.getByRole('link', { name: 'Servicios' }));
    fireEvent.click(screen.getByRole('button', { name: 'Descartar cambios' }));
    expect(where()).toBe('/servicios PUSH');
    expect(window.history.state.usr).toEqual({ desde: 'menu' });
    expect(onSave).not.toHaveBeenCalled();
  });

  it('«Guardar y salir» guarda y después navega; si el guardado falla, se queda con lo escrito', async () => {
    openAndEdit();
    onSave.mockResolvedValueOnce(false);
    fireEvent.click(screen.getByRole('link', { name: 'Servicios' }));
    fireEvent.click(screen.getByRole('button', { name: 'Guardar y salir' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(where()).toBe('/perfil PUSH');
    expect((screen.getByLabelText('Nombre') as HTMLInputElement).value).toBe('Ana María');
    expect(screen.getByRole('alert').textContent).toContain('No se pudieron guardar los cambios');

    fireEvent.click(screen.getByRole('link', { name: 'Servicios' }));
    fireEvent.click(screen.getByRole('button', { name: 'Guardar y salir' }));
    await waitFor(() => expect(where()).toBe('/servicios PUSH'));
    expect(onSave).toHaveBeenCalledTimes(2);
  });

  it('Atrás del navegador con cambios: el router no navega hasta confirmar', async () => {
    openAndEdit();
    await goBack();
    expect(screen.getByRole('dialog', { name: 'Tiene cambios sin guardar' })).toBeTruthy();
    expect(where()).toBe('/perfil PUSH');
    expect(window.location.pathname).toBe('/perfil');
    expect((screen.getByLabelText('Nombre') as HTMLInputElement).value).toBe('Ana María');

    fireEvent.click(screen.getByRole('button', { name: 'Seguir editando' }));
    expect(where()).toBe('/perfil PUSH');

    await goBack();
    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: 'Descartar cambios' }));
      await new Promise((resolve) => setTimeout(resolve, 30));
    });
    expect(where()).toBe('/ POP');
    expect(window.location.pathname).toBe('/');
  });

  it('cerrar o recargar con cambios pide confirmación al navegador; sin cambios, no', () => {
    show();
    fireEvent.click(screen.getByRole('button', { name: 'Abrir perfil' }));
    const clean = new Event('beforeunload', { cancelable: true });
    window.dispatchEvent(clean);
    expect(clean.defaultPrevented).toBe(false);

    fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Otra' } });
    const dirty = new Event('beforeunload', { cancelable: true });
    window.dispatchEvent(dirty);
    expect(dirty.defaultPrevented).toBe(true);
  });

  it('no intercepta enlaces a otro sitio, en otra pestaña ni clics con Ctrl', () => {
    openAndEdit();
    // jsdom no navega; se evita su aviso de «navegación no implementada».
    const swallow = (event: Event) => event.preventDefault();
    document.addEventListener('click', swallow);
    fireEvent.click(screen.getByRole('link', { name: 'Otro sitio' }));
    fireEvent.click(screen.getByRole('link', { name: 'Servicios en otra pestaña' }));
    fireEvent.click(screen.getByRole('link', { name: 'Servicios' }), { ctrlKey: true });
    document.removeEventListener('click', swallow);
    expect(screen.queryByRole('dialog')).toBeNull();
  });
});

describe('SaveStatus', () => {
  it('«guardando» manda sobre «sin guardar» y «guardado»', () => {
    expect(saveStateOf({ dirty: true, saving: true, saved: true })).toBe('saving');
    expect(saveStateOf({ dirty: true, saving: false, saved: true })).toBe('dirty');
    expect(saveStateOf({ dirty: false, saving: false, saved: true })).toBe('saved');
    expect(saveStateOf({ dirty: false, saving: false, saved: false })).toBe('idle');
  });

  it('anuncia el estado visible', () => {
    const { rerender } = render(<SaveStatus state="dirty" />);
    expect(screen.getByRole('status').textContent).toBe('Cambios sin guardar');
    rerender(<SaveStatus state="saving" />);
    expect(screen.getByRole('status').textContent).toBe('Guardando…');
    rerender(<SaveStatus state="saved" />);
    expect(screen.getByRole('status').textContent).toBe('Guardado');
  });
});
