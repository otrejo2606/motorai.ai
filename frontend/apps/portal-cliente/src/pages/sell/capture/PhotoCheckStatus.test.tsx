// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import type { ListingPhoto } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { en } from '../../../../../../packages/i18n/src/locales/en';
import { es } from '../../../../../../packages/i18n/src/locales/es';
import { PhotoCheckStatus } from './PhotoCheckStatus';

const base: ListingPhoto = { slot: 'FRONT', mediaId: 'm-1', publicUrl: null };

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(cleanup);

function show(photo: Partial<ListingPhoto>, onRetry = vi.fn()) {
  render(<PhotoCheckStatus photo={{ ...base, ...photo }} onRetry={onRetry} retrying={false} />);
  return onRetry;
}

describe('PhotoCheckStatus (estado de la validacion del angulo)', () => {
  it('foto correcta: insignia de coincidencia, sin reintento', () => {
    show({ angleStatus: 'MATCH' });
    expect(screen.getByText(es.photoAngle.status.MATCH)).toBeTruthy();
    expect(screen.queryByText(es.photoAngle.retry)).toBeNull();
  });

  it('validando: ofrece reintentar y llama al callback', () => {
    const onRetry = show({ angleStatus: 'PENDING' });
    expect(screen.getByText(es.photoAngle.status.PENDING)).toBeTruthy();
    fireEvent.click(screen.getByText(es.photoAngle.retry));
    expect(onRetry).toHaveBeenCalledTimes(1);
  });

  it('angulo equivocado: pide repetir con el motivo traducido', () => {
    show({ angleStatus: 'MISMATCH', mustBeRepeated: true, repeatReason: 'WRONG_ANGLE', detectedSlot: 'REAR' });
    expect(screen.getByText(es.photoAngle.repeatTitle)).toBeTruthy();
    expect(screen.getByText(es.photoAngle.reason.WRONG_ANGLE)).toBeTruthy();
  });

  it('anomalia de lectura del VIN: aviso visible', () => {
    show({ angleStatus: 'MATCH', readingAnomaly: 'VIN_MISMATCH' });
    expect(screen.getByText(es.photoAngle.anomaly.VIN_MISMATCH)).toBeTruthy();
  });

  it('decision del analista: no se ofrece reintentar aunque este pendiente', () => {
    show({ angleStatus: 'PENDING', reviewDecision: 'ACCEPTED' });
    expect(screen.getByText(es.photoAngle.reviewDecision.ACCEPTED)).toBeTruthy();
    expect(screen.queryByText(es.photoAngle.retry)).toBeNull();
  });

  it('tambien en ingles (i18n es/en)', async () => {
    await initI18n('es').changeLanguage('en');
    show({ angleStatus: 'MATCH' });
    expect(screen.getByText(en.photoAngle.status.MATCH)).toBeTruthy();
    await initI18n('es').changeLanguage('es');
  });
});
