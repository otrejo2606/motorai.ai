// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { cleanup, render } from '@testing-library/react';
import i18n from 'i18next';
import { initI18n } from '@motoria/i18n';
import type { CurrentExchangeRate } from '@motoria/api';
import { ExchangeRateNoteView } from './ExchangeRateNote';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(async () => {
  cleanup();
  await i18n.changeLanguage('es');
});

const rate = (source: CurrentExchangeRate['source'], past30: number | null): CurrentExchangeRate => ({
  available: true,
  today: '2026-12-22',
  date: '2026-12-22',
  rate: 512.5,
  side: 'SELL',
  buy: 506,
  sell: 512.5,
  source,
  stale: false,
  variations: [{ days: 30, past: past30, change: null, percent: null }],
  series: [],
});

const text = (node: HTMLElement) => (node.textContent ?? '').replace(/\s/g, ' ');

describe('ExchangeRateNote (add-tipo-cambio-bccr)', () => {
  it('precio en dólares: colones de hoy, fluctuación a 30 días y la fuente del BCCR con la venta', () => {
    const { container } = render(<ExchangeRateNoteView price={20000} currency="USD" rate={rate('BCCR', 516.75)} />);
    const note = text(container);
    expect(note).toMatch(/≈ ₡10.250.000 hoy/);
    expect(note).toMatch(/₡85.000 menos que hace 30 días por el tipo de cambio/);
    expect(note).toContain('Tipo de cambio de referencia del BCCR del');
    expect(note).toContain(', venta.');
  });

  it('demo: se presenta como tipo de cambio de ejemplo, nunca como del BCCR', () => {
    const { container } = render(<ExchangeRateNoteView price={20000} currency="USD" rate={rate('DEMO', 510)} />);
    const note = text(container);
    expect(note).toContain('Tipo de cambio de ejemplo (demo)');
    expect(note).not.toContain('del BCCR del');
    expect(note).toMatch(/más que hace 30 días/);
  });

  it('precio en colones: dólares de hoy sin frase de fluctuación', () => {
    const { container } = render(<ExchangeRateNoteView price={10250000} currency="CRC" rate={rate('BCCR', 500)} />);
    const note = text(container);
    expect(note).toMatch(/≈ (USD|US\$|\$) ?20.000 hoy/);
    expect(note).not.toContain('hace 30 días');
  });

  it('sin tasa no muestra nada; en inglés también da la fuente', async () => {
    const empty = render(<ExchangeRateNoteView price={20000} currency="USD" rate={undefined} />);
    expect(empty.container.textContent).toBe('');
    empty.unmount();
    await i18n.changeLanguage('en');
    const { container } = render(<ExchangeRateNoteView price={20000} currency="USD" rate={rate('BCCR', 516.75)} />);
    expect(text(container)).toContain('less than 30 days ago because of the exchange rate');
    expect(text(container)).toContain('BCCR reference exchange rate of');
  });
});
