import { useTranslation } from 'react-i18next';

const DATE_ONLY = /^[0-9]{4}-[0-9]{2}-[0-9]{2}$/;
const LOCAL_DATE_TIME = /^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}$/;
const HOUR_MINUTE = /^[0-2][0-9]:[0-5][0-9]$/;

/** Las citas y los traspasos se muestran siempre en la hora de Costa Rica (add-citas-y-compraventa, design D5). */
export const COSTA_RICA_TIME_ZONE = 'America/Costa_Rica';

/** Fecha (AAAA-MM-DD) de un instante en Costa Rica, para agrupar franjas por dia. */
export function costaRicaDateKey(value: string): string {
  const parts = new Intl.DateTimeFormat('en-CA', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    timeZone: COSTA_RICA_TIME_ZONE,
  }).formatToParts(new Date(value));
  const part = (type: string) => parts.find((item) => item.type === type)?.value ?? '';
  return part('year') + '-' + part('month') + '-' + part('day');
}

/**
 * Convierte "AAAA-MM-DDTHH:mm" de un campo datetime-local, leido como hora de Costa Rica (UTC-6 todo el ano, sin
 * horario de verano), a un instante ISO en UTC. null si el valor no es valido.
 */
export function costaRicaLocalToIso(value: string): string | null {
  if (!LOCAL_DATE_TIME.test(value)) return null;
  const date = new Date(value + ':00-06:00');
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}

/**
 * Formatos dependientes del idioma activo. defaultCurrency se usa cuando el dato no trae moneda.
 * Las fechas sin hora (LocalDate) se muestran en UTC para que no cambien de dia por la zona horaria.
 */
export function useFormat(defaultCurrency: string) {
  const { i18n } = useTranslation();
  const locale = i18n.language === 'en' ? 'en-US' : 'es-CR';
  return {
    price: (value: number | null | undefined, currency?: string | null) => {
      if (value === null || value === undefined) return '';
      try {
        return new Intl.NumberFormat(locale, {
          style: 'currency',
          currency: currency || defaultCurrency,
          maximumFractionDigits: 0,
        }).format(value);
      } catch {
        return new Intl.NumberFormat(locale).format(value);
      }
    },
    number: (value: number | null | undefined) =>
      value === null || value === undefined ? '' : new Intl.NumberFormat(locale).format(value),
    date: (value: string | null | undefined) => {
      if (!value) return '';
      const options: Intl.DateTimeFormatOptions = DATE_ONLY.test(value)
        ? { dateStyle: 'medium', timeZone: 'UTC' }
        : { dateStyle: 'medium' };
      return new Intl.DateTimeFormat(locale, options).format(new Date(value));
    },
    dateTime: (value: string | null | undefined) => {
      if (!value) return '';
      // Un dato que solo trae la fecha (LocalDate) no tiene hora: no se inventa «12:00 a. m.» ni se cambia de día.
      if (DATE_ONLY.test(value)) {
        return new Intl.DateTimeFormat(locale, { dateStyle: 'medium', timeZone: 'UTC' }).format(new Date(value));
      }
      return new Intl.DateTimeFormat(locale, { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value));
    },
    /** Fecha y hora en la hora de Costa Rica (citas y traspasos, add-citas-y-compraventa), sin importar el equipo. */
    crDateTime: (value: string | null | undefined) =>
      value
        ? new Intl.DateTimeFormat(locale, {
            weekday: 'long',
            day: 'numeric',
            month: 'long',
            hour: 'numeric',
            minute: '2-digit',
            timeZone: COSTA_RICA_TIME_ZONE,
          }).format(new Date(value))
        : '',
    /** Dia con nombre en la hora de Costa Rica, para agrupar franjas. */
    crDay: (value: string | null | undefined) =>
      value
        ? new Intl.DateTimeFormat(locale, {
            weekday: 'long',
            day: 'numeric',
            month: 'long',
            timeZone: COSTA_RICA_TIME_ZONE,
          }).format(new Date(value))
        : '',
    /**
     * Partes cortas del dia en la hora de Costa Rica, para el selector de dias de las citas: «lun», «28», «dic»
     * (sin el punto de la abreviatura).
     */
    crDayParts: (value: string) => {
      const date = new Date(value);
      const part = (options: Intl.DateTimeFormatOptions) =>
        new Intl.DateTimeFormat(locale, { ...options, timeZone: COSTA_RICA_TIME_ZONE })
          .format(date)
          .replace(/[.]$/, '');
      return { weekday: part({ weekday: 'short' }), day: part({ day: 'numeric' }), month: part({ month: 'short' }) };
    },
    /** Solo la hora en la hora de Costa Rica. */
    crTime: (value: string | null | undefined) =>
      value
        ? new Intl.DateTimeFormat(locale, { hour: 'numeric', minute: '2-digit', timeZone: COSTA_RICA_TIME_ZONE }).format(
            new Date(value),
          )
        : '',
    /**
     * Hora de reloj "HH:mm" (horario semanal del vendedor o del punto seguro, sin fecha) con el formato del idioma:
     * "2:00 p. m." en es-CR, "2:00 PM" en en-US. Se formatea en UTC para que la zona del equipo no la mueva.
     */
    hhmm: (value: string | null | undefined) => {
      if (!value || !HOUR_MINUTE.test(value)) return value ?? '';
      return new Intl.DateTimeFormat(locale, { hour: 'numeric', minute: '2-digit', timeZone: 'UTC' }).format(
        new Date('1970-01-01T' + value + ':00Z'),
      );
    },
    /** Tasa o porcentaje que ya viene en por ciento (9.75 → «9,75 %»), con hasta dos decimales (add-estudio-crediticio). */
    rate: (value: number | null | undefined) =>
      value === null || value === undefined
        ? ''
        : new Intl.NumberFormat(locale, { style: 'percent', maximumFractionDigits: 2 }).format(value / 100),
    percent: (value: number | null | undefined) =>
      value === null || value === undefined
        ? ''
        : new Intl.NumberFormat(locale, { style: 'percent', maximumFractionDigits: 0 }).format(value),
  };
}
