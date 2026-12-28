import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import { DEFAULT_PAGE_SIZE } from './hooks';
import type {
  BackofficeInsuranceQuote,
  CostaRicaProvince,
  CoverageRequestOrigin,
  CreateInsuranceQuoteRequest,
  DeductiblePreference,
  HolderIdType,
  InsuranceCoverage,
  InsuranceQuote,
  InsuranceQuoteCounts,
  InsuranceQuoteOption,
  InsuranceQuotePrefill,
  InsuranceQuoteStatus,
  InsuredVehicleType,
  LoadInsuranceQuoteOptionsRequest,
  ManualCoverageVehicle,
  Page,
  Uuid,
  VehicleUse,
} from './types';

// Cotizacion de seguro en linea (add-respaldo-aliados D14). El cliente cotiza en Motoria y ve las opciones de varias
// aseguradoras; las cotizaciones viajan a Broker Nexus (el broker de OmniaBrain) y GSI, correduria registrada en SUGESE,
// asesora y formaliza la contratacion. Una cotizacion nunca es una poliza: la poliza solo aparece vigente con numero,
// fechas verificadas y documento. Si el cotizador falla o esta apagado, queda «Prefiero que me contacten».

/** Codigo de cotizacion MOT-C-XXXXX. */
export const INSURANCE_QUOTE_CODE = /^MOT-C-[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{5}$/;

/** Pasos cortos del flujo movil. */
export const INSURANCE_QUOTE_STEPS = ['vehicle', 'driver', 'coverages', 'result'] as const;
export type InsuranceQuoteStep = (typeof INSURANCE_QUOTE_STEPS)[number];

/** Cada cuanto se consulta una cotizacion en curso y cuanto se espera antes de mostrar «le avisamos». */
export const QUOTE_POLL_MS = 2000;
export const QUOTE_POLL_LIMIT_MS = 20000;

/** Borrador del formulario: todo texto para que el usuario pueda escribir libremente. */
export interface InsuranceQuoteDraft {
  plate: string;
  brand: string;
  model: string;
  year: string;
  type: InsuredVehicleType;
  use: VehicleUse;
  insuredValue: string;
  currency: 'CRC' | 'USD';
  name: string;
  idType: HolderIdType;
  idNumber: string;
  birthDate: string;
  province: CostaRicaProvince | '';
  phone: string;
  email: string;
  coverages: InsuranceCoverage[];
  deductible: DeductiblePreference;
}

/** El carro de la cotizacion segun el origen (ficha, informes o Mi Garaje). */
export interface InsuranceQuoteTarget {
  listingId?: Uuid | null;
  verificationOrderId?: Uuid | null;
  reportToken?: string | null;
  inspectionId?: Uuid | null;
  vehicle?: ManualCoverageVehicle | null;
}

export const EMPTY_QUOTE_DRAFT: InsuranceQuoteDraft = {
  plate: '',
  brand: '',
  model: '',
  year: '',
  type: 'CAR',
  use: 'PRIVATE',
  insuredValue: '',
  currency: 'CRC',
  name: '',
  idType: 'CEDULA',
  idNumber: '',
  birthDate: '',
  province: '',
  phone: '',
  email: '',
  coverages: ['CIVIL_LIABILITY', 'OWN_DAMAGE', 'THEFT', 'ROADSIDE'],
  deductible: 'MEDIUM',
};

/** Borrador inicial con lo que se pudo prellenar del anuncio, el informe, Mi Garaje y el perfil. */
export function quoteDraftFromPrefill(prefill: InsuranceQuotePrefill | null | undefined, target?: InsuranceQuoteTarget): InsuranceQuoteDraft {
  const vehicle = prefill?.vehicle;
  const manual = target?.vehicle;
  const holder = prefill?.holder;
  return {
    ...EMPTY_QUOTE_DRAFT,
    plate: vehicle?.plate ?? manual?.plate ?? '',
    brand: vehicle?.brand ?? manual?.brand ?? '',
    model: vehicle?.model ?? manual?.model ?? '',
    year: String(vehicle?.year ?? manual?.year ?? ''),
    type: vehicle?.type ?? 'CAR',
    insuredValue: vehicle?.insuredValue ? String(Math.round(vehicle.insuredValue)) : '',
    currency: vehicle?.currency ?? 'CRC',
    name: holder?.name ?? '',
    phone: holder?.phone ?? '',
    email: holder?.email ?? '',
  };
}

/** Solo digitos; null si no calza con el formato del tipo (cedula: 9 digitos sin 0 inicial; DIMEX: 11 o 12). */
export function normalizeHolderId(type: HolderIdType, value: string): string | null {
  const digits = value.replace(/[\s-]/g, '');
  const valid = type === 'CEDULA' ? /^[1-9]\d{8}$/.test(digits) : /^\d{11,12}$/.test(digits);
  return valid ? digits : null;
}

/** Enmascarada para cualquier vista: solo los ultimos cuatro digitos. */
export function maskHolderId(value: string | null | undefined): string {
  const digits = (value ?? '').replace(/[^0-9*]/g, '');
  if (!digits) return '';
  if (digits.length <= 4) return '****';
  return '*'.repeat(digits.length - 4) + digits.slice(-4);
}

/** Mayor de edad a la fecha `today` (AAAA-MM-DD). */
export function isAdult(birthDate: string, today: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(birthDate) || birthDate >= today) return false;
  const [by, bm, bd] = birthDate.split('-').map(Number);
  const [ty, tm, td] = today.split('-').map(Number);
  let age = ty - by;
  if (tm < bm || (tm === bm && td < bd)) age -= 1;
  return age >= 18;
}

export type QuoteDraftErrors = Partial<Record<keyof InsuranceQuoteDraft, string>>;

/**
 * Valida un paso del flujo. Devuelve claves de i18n (coverage.quote.errors.*) por campo; vacio si se puede seguir.
 * `today` en AAAA-MM-DD (hora de Costa Rica).
 */
export function validateQuoteStep(step: InsuranceQuoteStep, draft: InsuranceQuoteDraft, today: string): QuoteDraftErrors {
  const errors: QuoteDraftErrors = {};
  if (step === 'vehicle') {
    if (!draft.plate.trim() || draft.plate.replace(/[^A-Za-z0-9]/g, '').length === 0 || draft.plate.trim().length > 12) {
      errors.plate = 'plate';
    }
    if (!draft.brand.trim()) errors.brand = 'required';
    if (!draft.model.trim()) errors.model = 'required';
    const year = Number(draft.year);
    const maxYear = Number(today.slice(0, 4)) + 1;
    if (!/^\d{4}$/.test(draft.year) || year < 1950 || year > maxYear) errors.year = 'year';
    const value = Number(draft.insuredValue.replace(/[\s,.]/g, ''));
    if (!/^\d[\d\s,.]*$/.test(draft.insuredValue.trim()) || !Number.isFinite(value) || value < 1) errors.insuredValue = 'value';
  }
  if (step === 'driver') {
    if (!draft.name.trim()) errors.name = 'required';
    if (!normalizeHolderId(draft.idType, draft.idNumber)) errors.idNumber = draft.idType === 'CEDULA' ? 'cedula' : 'dimex';
    if (!isAdult(draft.birthDate, today)) errors.birthDate = 'adult';
    if (!draft.province) errors.province = 'required';
    if (draft.phone.replace(/\D/g, '').length < 8) errors.phone = 'phone';
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(draft.email.trim())) errors.email = 'email';
  }
  if (step === 'coverages' && draft.coverages.length === 0) errors.coverages = 'coverages';
  return errors;
}

/** Cuerpo de la cotizacion; el monto acepta espacios y separadores de miles. */
export function buildInsuranceQuoteRequest(
  draft: InsuranceQuoteDraft,
  origin: CoverageRequestOrigin,
  target: InsuranceQuoteTarget,
  consentVersion: string,
  consentAccepted: boolean,
): CreateInsuranceQuoteRequest {
  return {
    origin,
    listingId: target.listingId ?? null,
    verificationOrderId: target.verificationOrderId ?? null,
    reportToken: target.reportToken ?? null,
    inspectionId: target.inspectionId ?? null,
    vehicle: {
      plate: draft.plate.trim().toUpperCase(),
      brand: draft.brand.trim(),
      model: draft.model.trim(),
      year: Number(draft.year),
      type: draft.type,
      use: draft.use,
      insuredValue: Number(draft.insuredValue.replace(/[\s,.]/g, '')),
      currency: draft.currency,
    },
    holder: {
      name: draft.name.trim(),
      idType: draft.idType,
      idNumber: normalizeHolderId(draft.idType, draft.idNumber) ?? draft.idNumber.trim(),
      birthDate: draft.birthDate,
      province: (draft.province || 'SAN_JOSE') as CostaRicaProvince,
      phone: draft.phone.trim(),
      email: draft.email.trim(),
    },
    coverages: draft.coverages,
    deductible: draft.deductible,
    consentAccepted,
    consentVersion,
  };
}

export type QuoteTone = 'success' | 'warning' | 'error' | 'neutral' | 'info';

/** Tono del estado. CHOSEN es «info»: elegir no es tener poliza. */
export function insuranceQuoteTone(status: InsuranceQuoteStatus): QuoteTone {
  switch (status) {
    case 'QUOTED':
      return 'success';
    case 'CHOSEN':
      return 'info';
    case 'QUOTING':
      return 'warning';
    case 'FAILED':
      return 'error';
    default:
      return 'neutral';
  }
}

/** Una opcion se puede elegir solo con la cotizacion QUOTED y antes de su vencimiento. */
export function isQuoteOptionChoosable(quote: Pick<InsuranceQuote, 'status'>, option: Pick<InsuranceQuoteOption, 'valid' | 'validUntil'>, now: Date): boolean {
  return quote.status === 'QUOTED' && option.valid && new Date(option.validUntil).getTime() > now.getTime();
}

/** «Poliza vigente» solo con la regla del backend (numero, fechas verificadas y documento). */
export function quoteHasPolicy(quote: Pick<InsuranceQuote, 'formalization'>): boolean {
  return Boolean(quote.formalization?.policyInForce);
}

/** Cotizaciones de un carro de Mi Garaje (por placa, sin guiones ni espacios). */
export function quotesForPlate(quotes: InsuranceQuote[], plate: string): InsuranceQuote[] {
  const key = plate.replace(/[^A-Za-z0-9]/g, '').toUpperCase();
  return quotes.filter((quote) => (quote.vehicle.plate ?? '').replace(/[^A-Za-z0-9]/g, '').toUpperCase() === key);
}

/** La opcion mas barata (por prima anual) de una cotizacion con opciones. */
export function cheapestOption(quote: Pick<InsuranceQuote, 'options'>): InsuranceQuoteOption | null {
  return quote.options.reduce<InsuranceQuoteOption | null>(
    (best, option) => (best === null || option.annualPremium < best.annualPremium ? option : best),
    null,
  );
}

// ---------- Hooks del portal ----------

const quoteKeys = {
  mine: () => ['coverage', 'insurance-quotes'] as const,
  one: (id: Uuid) => ['coverage', 'insurance-quotes', id] as const,
  prefill: (origin: CoverageRequestOrigin, target: InsuranceQuoteTarget) =>
    ['coverage', 'insurance-quotes', 'prefill', origin, target.listingId ?? '', target.verificationOrderId ?? '', target.reportToken ?? '', target.inspectionId ?? ''] as const,
};

export function useMyInsuranceQuotes(enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: quoteKeys.mine(),
    queryFn: () => client.get<InsuranceQuote[]>('/me/coverage/insurance-quotes'),
    enabled,
  });
}

export function useInsuranceQuotePrefill(origin: CoverageRequestOrigin, target: InsuranceQuoteTarget, enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: quoteKeys.prefill(origin, target),
    queryFn: () =>
      client.get<InsuranceQuotePrefill>('/me/coverage/insurance-quotes/prefill', {
        origin,
        listingId: target.listingId ?? undefined,
        verificationOrderId: target.verificationOrderId ?? undefined,
        reportToken: target.reportToken ?? undefined,
        inspectionId: target.inspectionId ?? undefined,
      }),
    enabled,
    staleTime: 60_000,
  });
}

/** Una cotizacion; mientras esta QUOTING se consulta cada `QUOTE_POLL_MS` si `poll` es true (sondeo corto). */
export function useInsuranceQuote(id: Uuid | null | undefined, poll = false) {
  const client = useApiClient();
  return useQuery({
    queryKey: quoteKeys.one(id ?? ''),
    queryFn: () => client.get<InsuranceQuote>('/me/coverage/insurance-quotes/' + seg(id ?? '')),
    enabled: Boolean(id),
    refetchInterval: (query) => (poll && query.state.data?.status === 'QUOTING' ? QUOTE_POLL_MS : false),
  });
}

function useQuoteMutation<A, R>(fn: (args: A) => Promise<R>) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: fn,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['coverage'] }),
  });
}

export function useCreateInsuranceQuote() {
  const client = useApiClient();
  return useQuoteMutation((request: CreateInsuranceQuoteRequest) =>
    client.post<InsuranceQuote>('/me/coverage/insurance-quotes', request),
  );
}

export function useChooseInsuranceQuoteOption() {
  const client = useApiClient();
  return useQuoteMutation(({ quoteId, optionId }: { quoteId: Uuid; optionId: Uuid }) =>
    client.post<InsuranceQuote>('/me/coverage/insurance-quotes/' + seg(quoteId) + '/options/' + seg(optionId) + '/choose'),
  );
}

// ---------- Backoffice ----------

const BO = '/backoffice/coverage/insurance-quotes';

function useBackofficeQuoteMutation<A, R>(fn: (args: A) => Promise<R>) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: fn,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['backoffice', 'insurance-quotes'] }),
  });
}

export function useInsuranceQuotesTray(status: InsuranceQuoteStatus | '', page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['backoffice', 'insurance-quotes', 'tray', status, page],
    queryFn: () => client.get<Page<InsuranceQuote>>(BO, { status: status || undefined, page, size: DEFAULT_PAGE_SIZE }),
  });
}

export function useInsuranceQuoteCounts() {
  const client = useApiClient();
  return useQuery({
    queryKey: ['backoffice', 'insurance-quotes', 'counts'],
    queryFn: () => client.get<InsuranceQuoteCounts>(BO + '/counts'),
  });
}

export function useBackofficeInsuranceQuote(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['backoffice', 'insurance-quotes', 'one', id ?? ''],
    queryFn: () => client.get<BackofficeInsuranceQuote>(BO + '/' + seg(id ?? '')),
    enabled: Boolean(id),
  });
}

export function useLoadInsuranceQuoteOptions() {
  const client = useApiClient();
  return useBackofficeQuoteMutation(({ id, body }: { id: Uuid; body: LoadInsuranceQuoteOptionsRequest }) =>
    client.post<BackofficeInsuranceQuote>(BO + '/' + seg(id) + '/options', body),
  );
}

export function useFailInsuranceQuote() {
  const client = useApiClient();
  return useBackofficeQuoteMutation(({ id, reason }: { id: Uuid; reason: string }) =>
    client.post<BackofficeInsuranceQuote>(BO + '/' + seg(id) + '/fail', { reason }),
  );
}
