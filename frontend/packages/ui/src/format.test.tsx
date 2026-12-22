// @vitest-environment jsdom
import { beforeAll, describe, expect, it } from 'vitest';
import { renderHook } from '@testing-library/react';
import { initI18n } from '@motoria/i18n';
import { useFormat } from './format';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

describe('useFormat.dateTime', () => {
  it('un dato que solo trae la fecha se muestra sin hora y sin cambiar de día', () => {
    const { result } = renderHook(() => useFormat('CRC'));
    const text = result.current.dateTime('2026-12-22');
    expect(text).toMatch(/22/);
    expect(text).not.toMatch(/\d{1,2}:\d{2}/);
    expect(text).toBe(result.current.date('2026-12-22'));
  });

  it('un instante conserva su hora', () => {
    const { result } = renderHook(() => useFormat('CRC'));
    expect(result.current.dateTime('2026-12-22T15:30:00Z')).toMatch(/\d{1,2}:\d{2}/);
  });
});
