import { describe, expect, it } from 'vitest';
import { costaRicaHour, dayPeriodOf, groupSlotsByDay, groupSlotsByPeriod } from './appointmentUtils';

// add-disponibilidad-publica-precio-tarjeta: tira de dias y horas del dia elegido por parte del dia.
function slot(startsAt: string) {
  return { startsAt, endsAt: startsAt };
}

describe('appointmentUtils', () => {
  it('lee la hora de Costa Rica (UTC-6)', () => {
    expect(costaRicaHour('2026-12-30T15:00:00Z')).toBe(9);
    expect(costaRicaHour('2026-12-31T05:30:00Z')).toBe(23);
    expect(costaRicaHour('2026-12-31T06:00:00Z')).toBe(0);
  });

  it('separa mañana, tarde y noche en las 12 y las 18', () => {
    expect(dayPeriodOf(11)).toBe('morning');
    expect(dayPeriodOf(12)).toBe('afternoon');
    expect(dayPeriodOf(17)).toBe('afternoon');
    expect(dayPeriodOf(18)).toBe('evening');
  });

  it('agrupa por parte del dia en orden y sin grupos vacios', () => {
    // 21:00 UTC = 15:00 (tarde); 14:00 UTC = 8:00 (mañana); 22:30 UTC = 16:30 (tarde).
    const groups = groupSlotsByPeriod([
      slot('2026-12-30T21:00:00Z'),
      slot('2026-12-30T14:00:00Z'),
      slot('2026-12-30T22:30:00Z'),
    ]);
    expect(groups.map((group) => group.period)).toEqual(['morning', 'afternoon']);
    expect(groups[0].slots.map((item) => item.startsAt)).toEqual(['2026-12-30T14:00:00Z']);
    expect(groups[1].slots.map((item) => item.startsAt)).toEqual(['2026-12-30T21:00:00Z', '2026-12-30T22:30:00Z']);
  });

  it('agrupa por dia de Costa Rica, no por dia UTC', () => {
    // 03:00 UTC del 31 sigue siendo el 30 en Costa Rica (21:00).
    const groups = groupSlotsByDay([slot('2026-12-30T15:00:00Z'), slot('2026-12-31T03:00:00Z')]);
    expect(groups.map((group) => group.day)).toEqual(['2026-12-30']);
  });
});
