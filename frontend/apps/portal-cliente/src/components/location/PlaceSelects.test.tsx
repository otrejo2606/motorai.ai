// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { PlaceSelects, type PlaceValue } from './PlaceSelects';

// Provincia → cantón → distrito: el hijo espera deshabilitado, con una ayuda, y se limpia al cambiar el padre.

const PLACES = {
  cantons: [
    {
      code: '119',
      province: 'SAN_JOSE',
      name: 'Pérez Zeledón',
      latitude: 9.37,
      longitude: -83.7,
      districts: [
        { code: '11901', name: 'San Isidro de El General', latitude: 9.37, longitude: -83.7 },
        { code: '11903', name: 'Daniel Flores', latitude: 9.33, longitude: -83.67 },
      ],
    },
    { code: '102', province: 'SAN_JOSE', name: 'Escazú', latitude: 9.92, longitude: -84.13, districts: [] },
    { code: '401', province: 'HEREDIA', name: 'Heredia', latitude: 9.99, longitude: -84.12, districts: [] },
  ],
};

beforeAll(async () => {
  await initI18n('es').changeLanguage('es');
});
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

let last: PlaceValue;
function Harness() {
  const [value, setValue] = useState<PlaceValue>({ province: '', cantonCode: '', districtCode: '' });
  last = value;
  return <PlaceSelects value={value} onChange={setValue} />;
}

function show() {
  vi.stubGlobal(
    'fetch',
    vi.fn(() => Promise.resolve(new Response(JSON.stringify(PLACES), { status: 200, headers: { 'Content-Type': 'application/json' } }))),
  );
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken={undefined}>
      <QueryClientProvider client={client}>
        <Harness />
      </QueryClientProvider>
    </ApiProvider>,
  );
}

const canton = () => screen.getByRole('combobox', { name: 'Cantón' }) as HTMLInputElement;
const district = () => screen.queryByRole('combobox', { name: 'Distrito (opcional)' }) as HTMLInputElement | null;

describe('PlaceSelects', () => {
  it('cantón y distrito esperan deshabilitados, con una ayuda, hasta elegir el anterior', async () => {
    show();
    // La provincia (7 opciones fijas) sigue siendo un selector nativo.
    const province = screen.getByLabelText('Provincia') as HTMLSelectElement;
    expect(province.tagName).toBe('SELECT');
    expect(canton().disabled).toBe(true);
    expect(canton().placeholder).toBe('Elija primero la provincia');
    expect(district()?.disabled).toBe(true);
    expect(district()?.placeholder).toBe('Elija primero el cantón');

    fireEvent.change(province, { target: { value: 'SAN_JOSE' } });
    await vi.waitFor(() => expect(canton().disabled).toBe(false));
    expect(canton().placeholder).toBe('Seleccione el cantón');
    expect(district()?.disabled).toBe(true);

    // Sin tildes ni mayúsculas.
    fireEvent.change(canton(), { target: { value: 'perez' } });
    fireEvent.click(screen.getByRole('option', { name: 'Pérez Zeledón' }));
    expect(last.cantonCode).toBe('119');
    expect(district()?.disabled).toBe(false);
    expect(district()?.placeholder).toBe('Todo el cantón');
    fireEvent.change(district()!, { target: { value: 'daniel' } });
    fireEvent.click(screen.getByRole('option', { name: 'Daniel Flores' }));
    expect(last).toEqual({ province: 'SAN_JOSE', cantonCode: '119', districtCode: '11903' });
  });

  it('cambiar el cantón limpia el distrito y cambiar la provincia limpia los dos', async () => {
    show();
    const province = screen.getByLabelText('Provincia');
    fireEvent.change(province, { target: { value: 'SAN_JOSE' } });
    await vi.waitFor(() => expect(canton().disabled).toBe(false));
    fireEvent.change(canton(), { target: { value: 'zele' } });
    fireEvent.click(screen.getByRole('option', { name: 'Pérez Zeledón' }));
    fireEvent.click(district()!);
    fireEvent.click(screen.getByRole('option', { name: 'Daniel Flores' }));
    expect(last.districtCode).toBe('11903');

    // Otro cantón, sin distritos en la tabla: el distrito se limpia y el campo se oculta.
    fireEvent.change(canton(), { target: { value: 'esca' } });
    fireEvent.click(screen.getByRole('option', { name: 'Escazú' }));
    expect(last).toEqual({ province: 'SAN_JOSE', cantonCode: '102', districtCode: '' });
    expect(district()).toBeNull();

    fireEvent.change(province, { target: { value: 'HEREDIA' } });
    expect(last).toEqual({ province: 'HEREDIA', cantonCode: '', districtCode: '' });
    expect(canton().value).toBe('');
    expect(district()?.disabled).toBe(true);
  });
});
