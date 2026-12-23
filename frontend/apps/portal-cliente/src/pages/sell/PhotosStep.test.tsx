// @vitest-environment jsdom
import { StrictMode } from 'react';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { initI18n } from '@motoria/i18n';
import type { UploadFileInput } from '@motoria/api';

const uploads: Array<{ input: UploadFileInput; resolve: () => void; reject: (error: unknown) => void }> = [];
const uploadAsync = vi.fn(
  (input: UploadFileInput) =>
    new Promise<{ id: string }>((resolve, reject) => {
      const fail = (error: unknown) => reject(error);
      uploads.push({ input, resolve: () => resolve({ id: 'media-' + String(input.photoSlot) }), reject: fail });
      input.signal?.addEventListener('abort', () => fail(new Error('UPLOAD_CANCELLED')));
    }),
);
const setPhotoAsync = vi.fn(async (_input: unknown) => ({}));

vi.mock('@motoria/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@motoria/api')>();
  const idle = { isPending: false, error: null, reset: vi.fn(), mutate: vi.fn() };
  return {
    ...actual,
    useListing: () => ({ data: { id: 'l-1', category: 'CAR', photos: [] }, isLoading: false, error: null }),
    usePhotoProtocol: () => ({
      data: (['FRONT', 'REAR', 'LEFT', 'RIGHT'] as const).map((code, order) => ({
        code,
        required: true,
        order,
        instructionKey: 'photoProtocol.slots.' + code + '.instruction',
      })),
      isLoading: false,
      error: null,
    }),
    useUploadLimits: () => actual.DEFAULT_UPLOAD_LIMITS,
    useUploadFile: () => ({ ...idle, mutateAsync: uploadAsync }),
    useSetListingPhoto: () => ({ ...idle, mutateAsync: setPhotoAsync }),
    useDeleteListingPhoto: () => ({ ...idle, mutateAsync: vi.fn() }),
  };
});
vi.mock('./capture/GuidedCamera', () => ({ GuidedCamera: () => null }));
vi.mock('./capture/ArGuide', () => ({ ArGuide: () => null }));
vi.mock('./capture/webxr', () => ({ isImmersiveArSupported: async () => false }));

const { PhotosStep } = await import('./PhotosStep');

let createdUrls: string[] = [];
const revoke = vi.fn();

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

beforeEach(() => {
  uploads.length = 0;
  uploadAsync.mockClear();
  setPhotoAsync.mockClear();
  revoke.mockClear();
  createdUrls = [];
  URL.createObjectURL = vi.fn(() => {
    const url = 'blob:prueba/' + String(createdUrls.length + 1);
    createdUrls.push(url);
    return url;
  });
  URL.revokeObjectURL = revoke;
});

afterEach(() => cleanup());

const photo = (name: string) => new File(['x'], name, { type: 'image/jpeg' });

function renderStep(strict = false) {
  const step = <PhotosStep listingId="l-1" go={vi.fn()} />;
  return render(strict ? <StrictMode>{step}</StrictMode> : step);
}

function chooseBatch(names: string[]) {
  const input = screen.getByLabelText('O suba varias fotos de una vez') as HTMLInputElement;
  fireEvent.change(input, { target: { files: names.map(photo) } });
}

const flush = () => act(async () => new Promise<void>((done) => setTimeout(done, 0)));

describe('PhotosStep: subida de varias fotos', () => {
  it('F11: con StrictMode, al terminar las subidas el aviso «Subiendo…» desaparece', async () => {
    renderStep(true);
    chooseBatch(['a.jpg', 'b.jpg']);
    fireEvent.click(screen.getByRole('button', { name: 'Subir 2 fotos' }));
    await waitFor(() => expect(screen.getByText(/^Subiendo \d fotos?…$/)).toBeTruthy());
    for (let turn = 0; turn < 2; turn += 1) {
      await waitFor(() => expect(uploads.length).toBeGreaterThan(turn));
      await act(async () => uploads[turn]?.resolve());
      await flush();
    }
    await waitFor(() => expect(setPhotoAsync).toHaveBeenCalledTimes(2));
    await waitFor(() => expect(screen.queryByText(/^Subiendo \d fotos?…$/)).toBeNull());
  });

  it('F09: quitar una foto de la lista revoca su URL de objeto de inmediato', () => {
    renderStep();
    chooseBatch(['a.jpg', 'b.jpg']);
    expect(createdUrls).toHaveLength(2);
    fireEvent.click(screen.getAllByRole('button', { name: 'Quitar de la lista' })[0] as HTMLElement);
    expect(revoke).toHaveBeenCalledWith(createdUrls[0]);
    expect(revoke).toHaveBeenCalledTimes(1);
    fireEvent.click(screen.getByRole('button', { name: 'Vaciar la lista' }));
    expect(revoke).toHaveBeenCalledWith(createdUrls[1]);
  });

  it('F09: al reemplazar la foto de un ángulo se revoca la vista previa anterior', async () => {
    renderStep();
    const replace = () => {
      chooseBatch(['frente.jpg']);
      fireEvent.click(screen.getByRole('button', { name: 'Subir 1 foto' }));
    };
    replace();
    await waitFor(() => expect(uploads).toHaveLength(1));
    await act(async () => uploads[0]?.resolve());
    await flush();
    // 1: miniatura de la lista (revocada al subir); 2: vista previa del ángulo.
    await waitFor(() => expect(createdUrls).toHaveLength(2));
    expect(revoke).toHaveBeenCalledWith(createdUrls[0]);
    expect(revoke).not.toHaveBeenCalledWith(createdUrls[1]);
    replace();
    await waitFor(() => expect(uploads).toHaveLength(2));
    await act(async () => uploads[1]?.resolve());
    await flush();
    await waitFor(() => expect(createdUrls).toHaveLength(4));
    expect(revoke).toHaveBeenCalledWith(createdUrls[1]);
    expect(revoke).not.toHaveBeenCalledWith(createdUrls[3]);
  });

  it('F05: una subida atascada no detiene a las demás; se ve el avance, se puede cancelar y reintentar', async () => {
    renderStep();
    chooseBatch(['a.jpg', 'b.jpg', 'c.jpg', 'd.jpg']);
    fireEvent.click(screen.getByRole('button', { name: 'Subir 4 fotos' }));
    // Concurrencia limitada: tres a la vez, la cuarta espera.
    await waitFor(() => expect(uploads).toHaveLength(3));
    const list = screen.getByRole('list', { name: 'Subida de fotos' });
    expect(within(list).getAllByRole('listitem')).toHaveLength(4);
    expect(within(list).getByText('En espera')).toBeTruthy();

    // La primera (Frente) no avanza nunca; las otras terminan y dejan pasar a la cuarta.
    act(() => uploads[1]?.input.onProgress?.({ loaded: 40, total: 100 }));
    expect(within(list).getByText('Subiendo: 40 %')).toBeTruthy();
    await act(async () => uploads[1]?.resolve());
    await flush();
    await waitFor(() => expect(uploads).toHaveLength(4));
    await act(async () => {
      uploads[2]?.resolve();
      uploads[3]?.resolve();
    });
    await flush();
    await waitFor(() => expect(setPhotoAsync).toHaveBeenCalledTimes(3));
    await waitFor(() => expect(within(list).getAllByRole('listitem')).toHaveLength(1));

    // Cancelar la atascada: aborta su envío y ofrece reintentar.
    fireEvent.click(within(list).getByRole('button', { name: /^Cancelar la subida de/ }));
    expect(uploads[0]?.input.signal?.aborted).toBe(true);
    await flush();
    expect(within(list).getByText('Subida cancelada')).toBeTruthy();
    fireEvent.click(within(list).getByRole('button', { name: /^Reintentar la subida de/ }));
    await waitFor(() => expect(uploads).toHaveLength(5));
    await act(async () => uploads[4]?.resolve());
    await flush();
    await waitFor(() => expect(screen.queryByRole('list', { name: 'Subida de fotos' })).toBeNull());
    expect(setPhotoAsync).toHaveBeenCalledTimes(4);
  });

  it('F05: un fallo muestra su motivo y se puede reintentar o quitar sin afectar al resto', async () => {
    const { ApiError } = await import('@motoria/api');
    renderStep();
    chooseBatch(['a.jpg']);
    fireEvent.click(screen.getByRole('button', { name: 'Subir 1 foto' }));
    await waitFor(() => expect(uploads).toHaveLength(1));
    await act(async () => uploads[0]?.reject(new ApiError(0, 'UPLOAD_TIMEOUT')));
    await flush();
    const list = screen.getByRole('list', { name: 'Subida de fotos' });
    expect(within(list).getByText(/La subida se detuvo porque la conexión dejó de avanzar/)).toBeTruthy();
    fireEvent.click(within(list).getByRole('button', { name: /^Quitar de la lista la foto de/ }));
    expect(screen.queryByRole('list', { name: 'Subida de fotos' })).toBeNull();
  });

  it('F09: la lista para subir no acepta más fotos que ángulos tiene el protocolo', () => {
    renderStep();
    chooseBatch(['1.jpg', '2.jpg', '3.jpg', '4.jpg', '5.jpg', '6.jpg']);
    expect(createdUrls).toHaveLength(4);
    expect(screen.getByText(/hasta 4 fotos/)).toBeTruthy();
  });
});
