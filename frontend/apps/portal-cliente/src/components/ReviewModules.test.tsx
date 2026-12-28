// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { cleanup, render, screen } from '@testing-library/react';
import { initI18n } from '@motoria/i18n';
import type { ListingTrustSeal, ReviewModule } from '@motoria/api';
import { ReviewModules, TrustSealPanel } from '@motoria/ui';
import { es } from '../../../../packages/i18n/src/locales/es';

// add-sello-trust-verified D8: cada modulo lleva su estado escrito (nunca solo color), fecha, fuente y «pendiente» sin
// evidencia; el sello dice que describe la evidencia a una fecha.

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
});

const modules: ReviewModule[] = [
  { key: 'registry', tone: 'complete', date: '2026-12-18T12:00:00Z', sources: ['REGISTRY_PROVIDER'], items: [] },
  {
    key: 'body',
    tone: 'observation',
    date: '2026-12-10T12:00:00Z',
    sources: ['AI', 'PERSON'],
    items: [
      {
        tone: 'observation',
        panel: 'FRONT_RIGHT_DOOR',
        damageType: 'SCRATCH',
        photoUrl: 'https://cdn.example/right.jpg',
        date: '2026-12-10T12:00:00Z',
        source: 'AI',
      },
    ],
  },
  { key: 'mechanical', tone: 'pending', date: null, sources: ['WORKSHOP'], items: [], pendingReason: 'missing' },
];

describe('ReviewModules', () => {
  it('acompana cada color con texto, fecha y fuente', () => {
    const { container } = render(<ReviewModules modules={modules} />);
    expect(screen.getByText(es.reviewModules.tone.complete)).toBeTruthy();
    expect(screen.getByText(es.reviewModules.tone.observation)).toBeTruthy();
    expect(container.textContent).toContain(es.reviewModules.itemTone.observation + ':');
    expect(screen.getByText(es.reviewModules.tone.pending)).toBeTruthy();
    expect(screen.getByText(es.reviewModules.pending.missing)).toBeTruthy();
    expect(container.textContent).toContain('Puerta delantera derecha');
    expect(container.textContent).toContain(es.reviewModules.by.AI);
    expect(container.textContent).toContain('Fuente: IA + persona del equipo Motoria');
    expect(container.textContent).toContain('Registro Nacional vía proveedor');
    expect(screen.getByRole('link', { name: es.reviewModules.photo }).getAttribute('href')).toBe('https://cdn.example/right.jpg');
    expect(container.querySelector('.m-review-module--observation')).toBeTruthy();
  });

  it('muestra el sello suspendido con su motivo y el aviso de que describe la evidencia a una fecha', () => {
    const review = { completedAt: '2026-12-10T00:00:00Z', validUntil: '2027-01-09T00:00:00Z', current: true };
    const seal: ListingTrustSeal = {
      status: 'SUSPENDED',
      validUntil: null,
      registry: review,
      aiInspection: review,
      mechanicalReview: review,
      observations: [],
      criticalReasons: null,
      suspensionReasons: ['VIN_MISMATCH'],
      suspendedSince: '2026-12-19T00:00:00Z',
    };
    const { container } = render(<TrustSealPanel seal={seal} />);
    expect(screen.getByText(es.trustSeal.status.SUSPENDED)).toBeTruthy();
    expect(screen.getByText(es.trustSeal.suspension.VIN_MISMATCH)).toBeTruthy();
    expect(container.textContent).toContain(es.trustSeal.disclaimer);
    expect(container.querySelector('.m-trust-seal')).toBeNull();
  });
});
