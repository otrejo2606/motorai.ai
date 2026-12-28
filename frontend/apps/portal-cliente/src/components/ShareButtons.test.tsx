// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import i18n from 'i18next';
import { initI18n } from '@motoria/i18n';
import { en } from '../../../../packages/i18n/src/locales/en';
import { es } from '../../../../packages/i18n/src/locales/es';
import { ShareButtons } from './ShareButtons';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(async () => {
  cleanup();
  vi.restoreAllMocks();
  await i18n.changeLanguage('es');
});

function show() {
  render(<ShareButtons listingId="abc-1" title="Toyota Corolla 2019" origin="https://motoriacr.com" />);
}

describe('ShareButtons', () => {
  it('es: enlaces de WhatsApp y Facebook en pestana nueva sin opener', () => {
    show();
    expect(screen.getByRole('region', { name: es.share.label })).toBeTruthy();
    const whatsapp = screen.getByRole('link', { name: es.share.whatsappLabel });
    expect(whatsapp.getAttribute('href')).toBe(
      'https://wa.me/?text=' + encodeURIComponent('Toyota Corolla 2019 — https://motoriacr.com/listings/abc-1'),
    );
    expect(whatsapp.getAttribute('target')).toBe('_blank');
    expect(whatsapp.getAttribute('rel')).toBe('noopener noreferrer');
    const facebook = screen.getByRole('link', { name: es.share.facebookLabel });
    expect(facebook.getAttribute('href')).toContain('sharer.php?u=https%3A%2F%2Fmotoriacr.com%2Flistings%2Fabc-1');
    // jsdom no tiene navigator.share: no se ofrece el menu nativo.
    expect(screen.queryByText(es.share.native)).toBeNull();
  });

  it('en: textos en ingles', async () => {
    await act(async () => {
      await i18n.changeLanguage('en');
    });
    show();
    expect(screen.getByRole('link', { name: en.share.whatsappLabel })).toBeTruthy();
    expect(screen.getByText(en.share.copy)).toBeTruthy();
  });

  it('copiar enlace confirma la copia', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    show();
    await act(async () => {
      fireEvent.click(screen.getByText(es.share.copy));
    });
    expect(writeText).toHaveBeenCalledWith('https://motoriacr.com/listings/abc-1');
    expect(screen.getByRole('status').textContent).toBe(es.share.copied);
  });

  it('con navigator.share ofrece el menu nativo', async () => {
    const share = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'share', { value: share, configurable: true });
    show();
    await act(async () => {
      fireEvent.click(screen.getByText(es.share.native));
    });
    expect(share).toHaveBeenCalledWith(expect.objectContaining({ url: 'https://motoriacr.com/listings/abc-1' }));
    Reflect.deleteProperty(navigator, 'share');
  });
});
