// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { DealerImportPage } from './DealerImportPage';

// Carga masiva de agencias: error concreto por fila y aviso (no error) cuando falta el cantón. Datos sintéticos.

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
  // La plantilla se ofrece como Blob descargable; en la prueba basta con una URL fija.
  URL.createObjectURL = () => 'blob:test';
  URL.revokeObjectURL = () => undefined;
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const REPORT = {
  total: 2,
  created: 1,
  failed: 1,
  rows: [
    { row: 2, plate: 'TST201', status: 'CREATED', listingId: 'b3010000-0000-4000-8000-000000000201', errorCode: null, message: null, field: null, reason: null, value: null, warnings: ['CANTON_MISSING'] },
    { row: 3, plate: 'TST202', status: 'FAILED', listingId: null, errorCode: 'IMPORT_CSV_INVALID', message: 'provincia: Unknown province: Atlántida', field: 'provincia', reason: 'UNKNOWN_VALUE', value: 'Atlántida', warnings: [] },
  ],
};

describe('carga masiva por CSV', () => {
  it('explica provincia obligatoria y cantón recomendado, y muestra fila, campo y motivo', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify(REPORT), { status: 200, headers: { 'Content-Type': 'application/json' } })));
    render(
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <ApiProvider baseUrl="/api" accessToken={undefined}>
          <MemoryRouter>
            <DealerImportPage />
          </MemoryRouter>
        </ApiProvider>
      </QueryClientProvider>,
    );
    expect(screen.getByText(/provincia \(obligatoria\)/)).toBeTruthy();
    expect(screen.getByText(/canton \(recomendado\)/)).toBeTruthy();
    const csv = 'placa,precio,km,provincia,transmision\nTST201,9500000,45000,San José,Automática\nTST202,9500000,45000,Atlántida,Manual\n';
    const file = new File([csv], 'inventario.csv', { type: 'text/csv' });
    if (!file.text) Object.defineProperty(file, 'text', { value: async () => csv });
    fireEvent.change(document.querySelector('input[type="file"]') as HTMLInputElement, { target: { files: [file] } });
    fireEvent.click(await screen.findByRole('button', { name: 'Subir y crear borradores' }));
    const error = await screen.findByTestId('import-row-error');
    expect(error.textContent).toContain('Fila 3, columna «provincia»: no reconocemos «Atlántida».');
    expect(error.textContent).toContain('Use San José, Alajuela');
    expect(screen.getByTestId('import-row-warnings').textContent).toContain('Falta el cantón');
  });
});
