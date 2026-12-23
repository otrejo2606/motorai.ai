// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { initI18n } from '@motoria/i18n';
import type { Transfer } from '@motoria/api';

const queueCalls: Array<{ status: string; page: number; origin: string }> = [];
let items: Transfer[] = [];

vi.mock('@motoria/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@motoria/api')>();
  const mutation = () => ({ mutate: vi.fn(), isPending: false, isSuccess: false, error: null });
  return {
    ...actual,
    useBackofficeTransfers: (status: string, page: number, origin = '') => {
      queueCalls.push({ status, page, origin });
      return { data: { items, page, size: 20, total: items.length }, isLoading: false, error: null };
    },
    useAssignableNotaries: () => ({ data: [], isLoading: false, error: null }),
    useAssignNotary: mutation,
    useBackofficeCancelTransfer: mutation,
  };
});

const { TransfersQueuePage } = await import('./TransfersQueuePage');

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  queueCalls.length = 0;
});

function transfer(overrides: Partial<Transfer>): Transfer {
  return {
    id: 't-1',
    listingId: 'l-1',
    listingTitle: 'Mitsubishi Outlander 2016',
    appointmentId: 'a-1',
    status: 'DRAFTING',
    requestedByParty: 'BUYER',
    costPayer: 'BUYER',
    listingPrice: 18500000,
    listingCurrency: 'CRC',
    viewerRole: 'BACKOFFICE',
    notary: { applicationId: 'n-1', fullName: 'Lic. Notaria de ejemplo', officeName: null, officeProvince: null, professionalPhone: null, professionalEmail: null },
    scheduledAt: null,
    statusNote: null,
    cancellationReason: null,
    buyerConsent: { granted: true, grantedAt: null, revokedAt: null, version: '2026-12' },
    sellerConsent: { granted: true, grantedAt: null, revokedAt: null, version: '2026-12' },
    buyerContact: null,
    sellerContact: null,
    allowedMoves: [],
    consentVersion: '2026-12',
    statusChangedAt: '2026-12-20T15:00:00Z',
    createdAt: '2026-12-18T15:00:00Z',
    ...overrides,
  } as Transfer;
}

function show(path = '/transfers') {
  render(
    <MemoryRouter initialEntries={[path]}>
      <TransfersQueuePage />
    </MemoryRouter>,
  );
}

describe('bandeja de traspasos del backoffice: origen', () => {
  it('muestra el origen de cada traspaso y no deja reasignar un trámite externo', () => {
    items = [
      transfer({}),
      transfer({ id: 't-2', listingId: null, appointmentId: null, requestedByParty: null, listingTitle: 'Toyota Corolla 2018', origin: 'EXTERNAL', externalPlate: 'DEMO471' }),
    ];
    show();

    const [listing, external] = screen.getAllByRole('article');
    expect(within(listing).getByText('Venta en Motoria')).toBeTruthy();
    expect(within(listing).getByRole('button', { name: 'Reasignar notario' })).toBeTruthy();
    expect(within(external).getByText('Trámite externo · placa DEMO471')).toBeTruthy();
    expect(within(external).getByText(/Motoria no verificó el vehículo y no puede reasignarlo/)).toBeTruthy();
    expect(within(external).queryByRole('button', { name: 'Reasignar notario' })).toBeNull();
    expect(within(external).getByRole('button', { name: 'Cancelar el traspaso' })).toBeTruthy();
  });

  it('filtra por origen y conserva el estado elegido', () => {
    items = [];
    show('/transfers?status=DRAFTING');
    expect(queueCalls.at(-1)).toEqual({ status: 'DRAFTING', page: 0, origin: '' });

    fireEvent.change(screen.getByLabelText('Origen'), { target: { value: 'EXTERNAL' } });

    expect(queueCalls.at(-1)).toEqual({ status: 'DRAFTING', page: 0, origin: 'EXTERNAL' });
  });

  it('ignora un origen desconocido en la dirección', () => {
    items = [];
    show('/transfers?origin=OTRO');
    expect(queueCalls.at(-1)).toEqual({ status: '', page: 0, origin: '' });
  });
});
