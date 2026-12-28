import { COSTA_RICA_TIME_ZONE, costaRicaDateKey } from '@motoria/ui';
import type { AppointmentStatus, Slot, TransferStatus } from '@motoria/api';

/** Hoy (AAAA-MM-DD) en Costa Rica: limite inferior de las fechas bloqueadas. */
export function todayInCostaRica(): string {
  return costaRicaDateKey(new Date().toISOString());
}

/** Agrupa las franjas por dia de Costa Rica, en orden, para listarlas como grupos de botones. */
export function groupSlotsByDay(slots: readonly Slot[]): { day: string; slots: Slot[] }[] {
  const groups: { day: string; slots: Slot[] }[] = [];
  for (const slot of slots) {
    const day = costaRicaDateKey(slot.startsAt);
    const last = groups[groups.length - 1];
    if (last && last.day === day) {
      last.slots.push(slot);
    } else {
      groups.push({ day, slots: [slot] });
    }
  }
  return groups;
}

/** Parte del dia de una hora libre: mañana (antes de las 12), tarde (12 a 18) y noche (desde las 18). */
export type DayPeriod = 'morning' | 'afternoon' | 'evening';

const DAY_PERIODS: readonly DayPeriod[] = ['morning', 'afternoon', 'evening'];

/** Hora (0 a 23) de un instante en Costa Rica. */
export function costaRicaHour(value: string): number {
  const text = new Intl.DateTimeFormat('en-US', {
    hour: 'numeric',
    hourCycle: 'h23',
    timeZone: COSTA_RICA_TIME_ZONE,
  }).format(new Date(value));
  return Number.parseInt(text, 10) % 24;
}

export function dayPeriodOf(hour: number): DayPeriod {
  if (hour < 12) return 'morning';
  if (hour < 18) return 'afternoon';
  return 'evening';
}

/**
 * Agrupa las horas libres de un dia por parte del dia (mañana, tarde, noche), en ese orden y sin grupos vacios, para
 * que el selector muestre solo las horas del dia elegido (add-disponibilidad-publica-precio-tarjeta).
 */
export function groupSlotsByPeriod(slots: readonly Slot[]): { period: DayPeriod; slots: Slot[] }[] {
  return DAY_PERIODS.map((period) => ({
    period,
    slots: slots.filter((slot) => dayPeriodOf(costaRicaHour(slot.startsAt)) === period),
  })).filter((group) => group.slots.length > 0);
}

/** Tono de la insignia de estado de una cita. */
export function appointmentTone(status: AppointmentStatus): 'info' | 'success' | 'warning' | 'error' | 'neutral' {
  if (status === 'CONFIRMED' || status === 'COMPLETED') return 'success';
  if (status === 'RESCHEDULE_PROPOSED') return 'warning';
  if (status === 'REQUESTED') return 'info';
  if (status === 'NO_SHOW') return 'error';
  return 'neutral';
}

/** Tono de la insignia de estado de un traspaso. */
export function transferTone(status: TransferStatus): 'info' | 'success' | 'warning' | 'error' | 'neutral' {
  if (status === 'REGISTERED' || status === 'SIGNED') return 'success';
  if (status === 'DOCUMENTS_PENDING') return 'warning';
  if (status === 'CANCELLED') return 'neutral';
  return 'info';
}

/** La cita aun se puede cancelar por una de las partes. */
export function isActiveAppointment(status: AppointmentStatus): boolean {
  return status === 'REQUESTED' || status === 'CONFIRMED' || status === 'RESCHEDULE_PROPOSED';
}
