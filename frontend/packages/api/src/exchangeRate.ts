import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useApiClient } from './context';
import type { IsoDateTime, Uuid } from './types';

// add-tipo-cambio-bccr: tipo de cambio diario colón por dólar. La referencia para convertir precios es la venta del
// BCCR (design D2). La fuente DEMO son datos de EJEMPLO del demo: nunca se presentan como del BCCR.

export type ExchangeRateSource = 'BCCR' | 'MANUAL' | 'DEMO';
export type ExchangeRateSide = 'SELL' | 'BUY';

export interface ExchangeRateVariation {
  days: number;
  /** Tasa vigente hace `days` días; null si el historial no llega tan atrás. */
  past: number | null;
  change: number | null;
  percent: number | null;
}

export interface CurrentExchangeRate {
  /** false sin ninguna tasa cargada: el portal no muestra conversión. */
  available: boolean;
  today: string;
  /** Fecha de la tasa publicada vigente (puede ser anterior a hoy: fines de semana y huecos). */
  date: string | null;
  /** Colones por dólar (la venta, salvo configuración). */
  rate: number | null;
  side: ExchangeRateSide | null;
  buy: number | null;
  sell: number | null;
  source: ExchangeRateSource | null;
  stale: boolean;
  variations: ExchangeRateVariation[];
  series: { date: string; rate: number }[];
}

export interface ExchangeRateDay {
  date: string;
  buy: number;
  sell: number;
  source: ExchangeRateSource;
  note: string | null;
  loadedAt: IsoDateTime | null;
  loadedBy: string | null;
}

export type ExchangeRateLoadOutcome = 'OK' | 'UP_TO_DATE' | 'EMPTY' | 'SKIPPED' | 'FAILED';

export interface ExchangeRateLoadRun {
  id: Uuid;
  startedAt: IsoDateTime;
  finishedAt: IsoDateTime;
  trigger: 'SCHEDULE' | 'CATCH_UP' | 'MANUAL';
  outcome: ExchangeRateLoadOutcome;
  dateFrom: string | null;
  dateTo: string | null;
  daysLoaded: number;
  detail: string | null;
}

export interface ExchangeRateAdminStatus {
  /** El servicio del BCCR tiene correo y token (sin ellos el job no llama). */
  configured: boolean;
  provider: string;
  dailyRateEnabled: boolean;
  current: CurrentExchangeRate;
  lastRun: ExchangeRateLoadRun | null;
  runs: ExchangeRateLoadRun[];
  history: ExchangeRateDay[];
}

export interface ManualExchangeRateRequest {
  date: string;
  buy: number;
  sell: number;
  note?: string;
}

/**
 * Equivalente de un precio en la otra moneda con la tasa vigente.
 * - Precio en dólares: equivalente en colones y cuánto cambió ese equivalente frente a hace 30 días SOLO por el tipo
 *   de cambio (mismo precio, otra tasa). No mezcla la rebaja del vendedor: usa el precio de hoy con las dos tasas.
 * - Precio en colones: equivalente en dólares sin la frase de fluctuación (el precio en colones no cambió; decirlo
 *   «en dólares» confunde). `change30` es null.
 * null si no hay tasa, si la moneda no es USD ni CRC o si no hay precio.
 */
export interface FxEquivalent {
  currency: 'CRC' | 'USD';
  amount: number;
  /** Colones de diferencia frente a hace 30 días (negativo: menos que hace 30 días); null sin dato o para colones. */
  change30: number | null;
}

export function fxEquivalent(
  price: number | null | undefined,
  currency: string | null | undefined,
  rate: CurrentExchangeRate | null | undefined,
): FxEquivalent | null {
  if (price == null || !rate?.available || !rate.rate || rate.rate <= 0) return null;
  if (currency === 'USD') {
    const amount = Math.round(price * rate.rate);
    const past = rate.variations.find((variation) => variation.days === 30)?.past;
    const change30 = past ? amount - Math.round(price * past) : null;
    return { currency: 'CRC', amount, change30 };
  }
  if (currency === 'CRC') {
    return { currency: 'USD', amount: Math.round(price / rate.rate), change30: null };
  }
  return null;
}

/** Tasa vigente (pública; el backend la guarda 10 minutos en caché). */
export function useCurrentExchangeRate() {
  const client = useApiClient();
  return useQuery({
    queryKey: ['exchange-rate', 'current'],
    queryFn: () => client.get<CurrentExchangeRate>('/exchange-rates/current'),
    staleTime: 10 * 60_000,
    retry: false,
  });
}

/** Backoffice: estado del BCCR, últimas cargas y los últimos 90 días. */
export function useExchangeRateAdmin() {
  const client = useApiClient();
  return useQuery({
    queryKey: ['exchange-rate', 'admin'],
    queryFn: () => client.get<ExchangeRateAdminStatus>('/backoffice/exchange-rates'),
  });
}

/** «Cargar ahora»: consulta el BCCR de inmediato (también rellena huecos). */
export function useLoadExchangeRateNow() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: () => client.post<ExchangeRateAdminStatus>('/backoffice/exchange-rates/load'),
    onSuccess: (status) => {
      queryClient.setQueryData(['exchange-rate', 'admin'], status);
      void queryClient.invalidateQueries({ queryKey: ['exchange-rate', 'current'] });
    },
  });
}

/** Registro manual de una tasa (fuente MANUAL) cuando el BCCR falla. */
export function useRegisterManualExchangeRate() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: ManualExchangeRateRequest) => client.post<ExchangeRateDay>('/backoffice/exchange-rates/manual', body),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['exchange-rate'] }),
  });
}
