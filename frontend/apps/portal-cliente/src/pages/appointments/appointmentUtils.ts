import { costaRicaDateKey } from '@motoria/ui';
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
