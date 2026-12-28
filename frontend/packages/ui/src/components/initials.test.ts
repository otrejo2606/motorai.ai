import { describe, expect, it } from 'vitest';
import { initialsOf } from './initials';

describe('initialsOf', () => {
  it('uses the first two words of a name', () => {
    expect(initialsOf('Ana María Solís')).toBe('AM');
    expect(initialsOf('omar')).toBe('OM');
  });

  it('uses the local part of an email', () => {
    expect(initialsOf('admin@motoria.demo')).toBe('AD');
    expect(initialsOf('laura.mora@motoria.demo')).toBe('LM');
  });

  it('falls back for empty values', () => {
    expect(initialsOf('  ')).toBe('?');
  });
});
