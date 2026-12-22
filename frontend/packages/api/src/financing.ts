import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import type {
  AmortizationSchedule,
  Bank,
  BankAgreement,
  BankAgreementDefaults,
  BankAgreementRequest,
  BankCreditApplication,
  BankRequest,
  ComparisonOffer,
  ComparisonSort,
  CreditApplication,
  CreditApplicationRequest,
  CreditApplicationStatus,
  CreditComparison,
  CreditComparisonRequest,
  CreditDecisionRequest,
  CreditOversightItem,
  CreditSimulation,
  CreditSimulationOption,
  CreditSimulationRequest,
  FinancialProfileRequest,
  FinancingSettlement,
  FormalizationRequest,
  LeadDecisionRequest,
  LoanProduct,
  LoanCurrency,
  LoanProductRequest,
  MyFinancialProfile,
  Page,
  PriorContactRequest,
  ReferenceRate,
  ReferenceRateCode,
  ReferenceRateRequest,
  TransferTariff,
  TransferTariffRequest,
  Uuid,
} from './types';
import { COMPARISON_SORTS } from './types';

// Estudio crediticio (add-estudio-crediticio): simulador publico por banco, perfil financiero del comprador,
// solicitudes de precalificacion, portal del banco y supervision del backoffice. Motoria no consulta el CIC de la
// SUGEF: el banco decide.

export const financingKeys = {
  products: () => ['financing', 'products'] as const,
  simulation: (request: CreditSimulationRequest, signedIn: boolean) =>
    ['financing', 'simulation', request.listingId, request.downPayment, request.termMonths, signedIn] as const,
  comparison: (request: CreditComparisonRequest, signedIn: boolean) => ['financing', 'comparison', request, signedIn] as const,
  referenceRates: () => ['backoffice', 'financing', 'reference-rates'] as const,
  transferTariffs: () => ['backoffice', 'financing', 'transfer-tariffs'] as const,
  schedule: (productId: Uuid, loanAmount: number, termMonths: number) =>
    ['financing', 'schedule', productId, loanAmount, termMonths] as const,
  myProfile: () => ['me', 'financial-profile'] as const,
  myApplications: () => ['me', 'credit-applications'] as const,
  bankMe: () => ['bank', 'me'] as const,
  bankApplications: (status: string, page: number) => ['bank', 'credit-applications', 'list', status, page] as const,
  bankApplication: (id: Uuid) => ['bank', 'credit-applications', 'detail', id] as const,
  adminBanks: () => ['backoffice', 'financing', 'banks'] as const,
  adminApplications: (status: string, page: number) =>
    ['backoffice', 'financing', 'credit-applications', status, page] as const,
  bankAgreement: () => ['bank', 'agreement'] as const,
  bankSettlements: () => ['bank', 'settlements'] as const,
  bankSettlement: (id: Uuid) => ['bank', 'settlements', id] as const,
  agreementDefaults: () => ['backoffice', 'financing', 'agreement-defaults'] as const,
  adminAgreement: (bankId: Uuid) => ['backoffice', 'financing', 'agreement', bankId] as const,
  adminSettlements: (period: string, bankId: string) =>
    ['backoffice', 'financing', 'settlements', 'list', period, bankId] as const,
  adminSettlement: (id: Uuid) => ['backoffice', 'financing', 'settlements', 'detail', id] as const,
};

// ---------- Logica pura (probada con Vitest) ----------

/** Plazos que ofrece el simulador, en meses. */
export const CREDIT_TERM_OPTIONS = [12, 24, 36, 48, 60, 72, 84, 96] as const;
export const DEFAULT_CREDIT_TERM = 60;
/** Prima sugerida al abrir el simulador. */
export const DEFAULT_DOWN_PAYMENT_PCT = 20;
/** Una solicitud pide la identidad verificada (nivel 2 o mas). */
export const CREDIT_IDENTITY_RANK = 2;
/** Solicitudes que la persona todavia puede retirar. */
export const CREDIT_OPEN_STATUSES: readonly CreditApplicationStatus[] = ['SENT', 'IN_REVIEW', 'PREAPPROVED'];

/** Prima por defecto: 20 % del precio, redondeada a 10 000 colones o a 100 dolares. */
export function defaultDownPayment(price: number | null | undefined, currency: string | null | undefined): number {
  if (typeof price !== 'number' || !Number.isFinite(price) || price <= 0) return 0;
  const step = currency === 'USD' ? 100 : 10_000;
  return Math.round((price * DEFAULT_DOWN_PAYMENT_PCT) / 100 / step) * step;
}

/** Lee un monto escrito por la persona (acepta espacios y separadores de miles); null si no es un numero valido. */
export function parseAmount(text: string): number | null {
  const cleaned = text.replace(/[\s ₡$]/g, '').replace(/[.,](?=\d{3}(\D|$))/g, '');
  if (cleaned === '') return null;
  const value = Number(cleaned.replace(',', '.'));
  return Number.isFinite(value) && value >= 0 ? value : null;
}

/** Una opcion se puede solicitar solo si cumple las condiciones del producto (sin avisos). */
export function canApplyOption(option: Pick<CreditSimulationOption, 'issues'>): boolean {
  return option.issues.length === 0;
}

export function toCurrency(amount: number, from: string, to: string, colonesPerDollar: number): number {
  if (from === to || !colonesPerDollar) return amount;
  if (from === 'USD' && to === 'CRC') return Math.round(amount * colonesPerDollar * 100) / 100;
  if (from === 'CRC' && to === 'USD') return Math.round((amount / colonesPerDollar) * 100) / 100;
  return amount;
}

// ---------- Comparador de credito (add-comparador-credito) ----------

/** Atajos de prima (%) y de plazo (meses) del comparador. */
export const COMPARE_DOWN_SHORTCUTS = [10, 15, 20, 30, 40] as const;
export const COMPARE_TERM_SHORTCUTS = [36, 48, 60, 72, 84, 96] as const;
export const COMPARE_DOWN_MAX = 80;

/** Estado del comparador que vive en la URL (?precio, prima en %, plazo, moneda, orden y producto abierto). */
export interface ComparisonState {
  price: number | null;
  downPct: number;
  term: number;
  currency: LoanCurrency;
  sort: ComparisonSort;
  /** Producto con el detalle abierto. */
  product: string | null;
}

function intParam(value: string | null, min: number, max: number): number | null {
  if (value === null || value.trim() === '') return null;
  const parsed = Number(value);
  return Number.isFinite(parsed) && parsed >= min && parsed <= max ? parsed : null;
}

export function readComparisonState(params: URLSearchParams, fallbackCurrency: LoanCurrency = 'CRC'): ComparisonState {
  const currency = params.get('moneda');
  const sort = params.get('orden');
  return {
    price: intParam(params.get('precio'), 1, 999_999_999_999),
    downPct: intParam(params.get('prima'), 0, COMPARE_DOWN_MAX) ?? DEFAULT_DOWN_PAYMENT_PCT,
    term: Math.round(intParam(params.get('plazo'), 12, 120) ?? 72),
    currency: currency === 'USD' || currency === 'CRC' ? currency : fallbackCurrency,
    sort: (COMPARISON_SORTS as readonly string[]).includes(sort ?? '') ? (sort as ComparisonSort) : 'TOTAL_COST',
    product: params.get('producto'),
  };
}

/** Parametros de la URL; omite los valores por defecto para que el enlace sea corto. */
export function writeComparisonState(state: ComparisonState, fallbackCurrency: LoanCurrency = 'CRC'): URLSearchParams {
  const params = new URLSearchParams();
  if (state.price !== null) params.set('precio', String(state.price));
  if (state.downPct !== DEFAULT_DOWN_PAYMENT_PCT) params.set('prima', String(state.downPct));
  if (state.term !== 72) params.set('plazo', String(state.term));
  if (state.currency !== fallbackCurrency) params.set('moneda', state.currency);
  if (state.sort !== 'TOTAL_COST') params.set('orden', state.sort);
  if (state.product) params.set('producto', state.product);
  return params;
}

export type OfferFlagTone = 'ok' | 'warn' | 'info';

/** Una etiqueta de la tarjeta: clave de traduccion (credit.compare.flag.*), tono y valores para interpolar. */
export interface OfferFlag {
  key: string;
  tone: OfferFlagTone;
  values?: Record<string, number | string>;
}

/**
 * Etiquetas de una oferta, en el orden de la tarjeta: lo que no cumple (con lo que pide el banco), traspaso, prima y
 * plazo, seguro, multa por pago anticipado, tasa variable desde el inicio, opcion de compra y requisitos.
 */
export function offerFlags(offer: ComparisonOffer): OfferFlag[] {
  const flags: OfferFlag[] = [];
  for (const reason of offer.reasons) {
    flags.push({
      key: 'reason.' + reason,
      tone: 'warn',
      values: {
        pct: offer.minDownPaymentPct,
        amount: Math.ceil((offer.price * offer.minDownPaymentPct) / 100),
        min: offer.minTermMonths,
        max: offer.maxTermMonths,
        years: offer.maxVehicleAgeYears ?? 0,
        minAmount: offer.minAmount ?? 0,
        maxAmount: offer.maxAmount ?? 0,
        currency: offer.currency,
      },
    });
  }
  if (offer.transferIncluded) flags.push({ key: 'transferIncluded', tone: 'ok' });
  else if (offer.transferAdded > 0) flags.push({ key: 'transferAdded', tone: 'warn', values: { amount: offer.transferAdded } });
  else flags.push({ key: 'transferNotIncluded', tone: 'warn' });
  if (offer.qualifies) flags.push({ key: 'meets', tone: 'ok' });
  if (offer.insurance) flags.push({ key: 'insurance.' + offer.insurance, tone: 'info' });
  if (offer.prepaymentPenaltyPct && offer.prepaymentPenaltyPct > 0) {
    flags.push({
      key: offer.prepaymentPenaltyYears ? 'penaltyYears' : 'penalty',
      tone: 'warn',
      values: { pct: offer.prepaymentPenaltyPct, years: offer.prepaymentPenaltyYears ?? 0 },
    });
  } else if (offer.prepaymentPenaltyPct !== null) {
    flags.push({ key: 'noPenalty', tone: 'info' });
  }
  if (offer.rateType === 'VARIABLE') flags.push({ key: 'variableFromStart', tone: 'warn' });
  if (offer.kind === 'LEASING' && offer.purchaseOptionPct !== null) {
    flags.push({ key: 'purchaseOption', tone: 'info', values: { pct: offer.purchaseOptionPct } });
  }
  if (!offer.qualifies && offer.maxVehicleAgeYears !== null && !offer.reasons.includes('VEHICLE_TOO_OLD')) {
    flags.push({ key: 'maxAge', tone: 'info', values: { years: offer.maxVehicleAgeYears } });
  }
  if (offer.minEmploymentMonths) flags.push({ key: 'employment', tone: 'info', values: { months: offer.minEmploymentMonths } });
  return flags;
}

/** Ancho de la barra de costo total: el costo de la oferta frente al mas alto de las que califican (en %). */
export function costBarPct(offer: ComparisonOffer, offers: ComparisonOffer[]): number {
  const comparable = offers.filter((other) => other.qualifies && other.currency === offer.currency);
  const max = Math.max(offer.totalCost, ...comparable.map((other) => other.totalCost));
  if (!(max > 0)) return 0;
  return Math.round((offer.totalCost / max) * 1000) / 10;
}

export function canWithdrawCredit(status: CreditApplicationStatus): boolean {
  return CREDIT_OPEN_STATUSES.includes(status);
}

/** Lo que el banco puede reportar de una solicitud (add-estudio-crediticio D11). */
export interface CreditLeadActions {
  accept: boolean;
  reject: boolean;
  priorContact: boolean;
  formalize: boolean;
  cancel: boolean;
}

export function creditLeadActions(application: CreditApplication, now: Date = new Date()): CreditLeadActions {
  const lead = application.lead;
  const pending = lead?.leadStatus === 'PENDING' && application.status !== 'WITHDRAWN';
  const deadline = lead?.priorContactDeadline ? new Date(lead.priorContactDeadline) : null;
  const open = CREDIT_OPEN_STATUSES.includes(application.status);
  return {
    accept: pending,
    reject: pending,
    priorContact: pending && deadline !== null && now.getTime() <= deadline.getTime(),
    formalize: open,
    cancel: open,
  };
}

/** Mes anterior a la fecha, como AAAA-MM: el que liquida el job del dia 1. */
export function previousPeriod(now: Date = new Date()): string {
  const year = now.getMonth() === 0 ? now.getFullYear() - 1 : now.getFullYear();
  const month = now.getMonth() === 0 ? 12 : now.getMonth();
  return year + '-' + String(month).padStart(2, '0');
}

/** Nombre del archivo CSV de una liquidacion: liquidacion-banco-aurora-demo-2026-11.csv */
export function settlementCsvFilename(settlement: Pick<FinancingSettlement, 'bankName' | 'period'>): string {
  const bank = (settlement.bankName ?? 'banco')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '');
  return 'liquidacion-' + (bank || 'banco') + '-' + settlement.period + '.csv';
}

/** Descarga un Blob como archivo en el navegador. */
export function saveBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  link.click();
  URL.revokeObjectURL(url);
}

/** Convenio nuevo con los valores de referencia del Plan maestro (tarifa objetivo, 0,85 %, 100-500 USD). */
export function defaultAgreementRequest(
  defaults: BankAgreementDefaults,
  today: string = new Date().toISOString().slice(0, 10),
): BankAgreementRequest {
  return {
    mode: 'PER_REQUEST',
    requestFee: defaults.requestFeeTarget,
    disbursementPct: defaults.disbursementPct,
    leasingPct: defaults.leasingPct,
    minFee: defaults.minFee,
    maxFee: defaults.maxFee,
    attributionDays: defaults.attributionDays,
    priorContactDays: defaults.priorContactDays,
    validFrom: today,
    validUntil: null,
    signedAt: null,
    active: true,
    reference: null,
    notes: null,
  };
}

/** Problemas del formulario del convenio, como claves de traduccion; vacio si se puede guardar. */
export function agreementProblems(request: BankAgreementRequest, floor: number): string[] {
  const problems: string[] = [];
  if (!(request.requestFee >= floor)) problems.push('requestFeeBelowFloor');
  if (!(request.disbursementPct > 0 && request.disbursementPct <= 5)) problems.push('disbursementPct');
  if (!(request.leasingPct >= 0.75 && request.leasingPct <= 1)) problems.push('leasingPct');
  if (request.minFee !== null && request.maxFee !== null && request.maxFee < request.minFee) problems.push('bounds');
  if (!(request.attributionDays >= 1 && request.attributionDays <= 365)) problems.push('attributionDays');
  if (!(request.priorContactDays >= 1 && request.priorContactDays <= 90)) problems.push('priorContactDays');
  if (!request.validFrom) problems.push('validFrom');
  if (request.validUntil && request.validFrom && request.validUntil < request.validFrom) problems.push('validity');
  return problems;
}

export interface CreditReadiness {
  identity: boolean;
  consent: boolean;
  profile: boolean;
  ready: boolean;
}

/** Lo que falta para poder pedir una precalificacion. */
export function creditReadiness(data: MyFinancialProfile | null | undefined): CreditReadiness {
  const identity = (data?.identityRank ?? 0) >= CREDIT_IDENTITY_RANK;
  const consent = Boolean(data?.bankConsent);
  const profile = Boolean(data?.profile);
  return { identity, consent, profile, ready: identity && consent && profile };
}

/** Ruta donde se corrige un error de la solicitud, o null si no hay una pagina para eso. */
export function creditErrorFixPath(code: string): string | null {
  if (code === 'CREDIT_CONSENT_REQUIRED') return '/consents';
  if (code === 'CREDIT_IDENTITY_REQUIRED') return '/identity';
  // «Solo compradores verificados» del anuncio.
  if (code === 'HIGH_END_VERIFIED_BUYERS_ONLY') return '/identity';
  if (code === 'CREDIT_PROFILE_REQUIRED') return '/credit/profile';
  return null;
}

// ---------- Publico ----------

export function useLoanProducts() {
  const client = useApiClient();
  return useQuery({
    queryKey: financingKeys.products(),
    queryFn: () => client.get<LoanProduct[]>('/financing/products'),
  });
}

/** Simulacion por banco. Funciona sin sesion; la capacidad de pago llega solo con sesion y perfil. */
export function useCreditSimulation(request: CreditSimulationRequest | null, signedIn: boolean) {
  const client = useApiClient();
  return useQuery({
    queryKey: request
      ? financingKeys.simulation(request, signedIn)
      : (['financing', 'simulation', 'none'] as const),
    queryFn: () => client.post<CreditSimulation>('/financing/simulations', request),
    enabled: request !== null,
    placeholderData: (previous) => previous,
    retry: false,
  });
}

/** Comparador de credito: publico; con sesion y perfil financiero trae la capacidad de cada oferta. */
export function useCreditComparison(request: CreditComparisonRequest | null, signedIn: boolean) {
  const client = useApiClient();
  return useQuery({
    queryKey: request ? financingKeys.comparison(request, signedIn) : (['financing', 'comparison', 'none'] as const),
    queryFn: () => client.post<CreditComparison>('/financing/comparisons', request),
    enabled: request !== null,
    placeholderData: (previous) => previous,
    retry: false,
  });
}

export function useReferenceRates() {
  const client = useApiClient();
  return useQuery({
    queryKey: financingKeys.referenceRates(),
    queryFn: () => client.get<ReferenceRate[]>('/admin/financing/reference-rates'),
  });
}

export function useSaveReferenceRate() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ code, body }: { code: ReferenceRateCode; body: ReferenceRateRequest }) =>
      client.put<ReferenceRate>('/admin/financing/reference-rates/' + seg(code), body),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: financingKeys.referenceRates() }),
  });
}

export function useTransferTariffs() {
  const client = useApiClient();
  return useQuery({
    queryKey: financingKeys.transferTariffs(),
    queryFn: () => client.get<TransferTariff[]>('/admin/financing/transfer-tariffs'),
  });
}

export function useSaveTransferTariff() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: TransferTariffRequest) => client.post<TransferTariff>('/admin/financing/transfer-tariffs', body),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: financingKeys.transferTariffs() }),
  });
}

export function useAmortizationSchedule(
  params: { productId: Uuid; loanAmount: number; termMonths: number } | null,
) {
  const client = useApiClient();
  return useQuery({
    queryKey: params
      ? financingKeys.schedule(params.productId, params.loanAmount, params.termMonths)
      : (['financing', 'schedule', 'none'] as const),
    queryFn: () =>
      client.get<AmortizationSchedule>('/financing/products/' + seg(params?.productId ?? '') + '/schedule', {
        loanAmount: params?.loanAmount,
        termMonths: params?.termMonths,
      }),
    enabled: params !== null,
    staleTime: 5 * 60_000,
  });
}

// ---------- Comprador ----------

export function useMyFinancialProfile(enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: financingKeys.myProfile(),
    queryFn: () => client.get<MyFinancialProfile>('/me/financial-profile'),
    enabled,
  });
}

export function useSaveFinancialProfile() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: FinancialProfileRequest) => client.put<MyFinancialProfile>('/me/financial-profile', body),
    onSuccess: (data) => {
      queryClient.setQueryData(financingKeys.myProfile(), data);
      // La capacidad de pago de las simulaciones depende del perfil.
      void queryClient.invalidateQueries({ queryKey: ['financing', 'simulation'] });
    },
  });
}

export function useDeleteFinancialProfile() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: () => client.delete<void>('/me/financial-profile'),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: financingKeys.myProfile() });
      void queryClient.invalidateQueries({ queryKey: ['financing', 'simulation'] });
    },
  });
}

export function useMyCreditApplications() {
  const client = useApiClient();
  return useQuery({
    queryKey: financingKeys.myApplications(),
    queryFn: () => client.get<CreditApplication[]>('/me/credit-applications'),
  });
}

export function useCreateCreditApplication() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: CreditApplicationRequest) => client.post<CreditApplication>('/me/credit-applications', body),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: financingKeys.myApplications() }),
  });
}

export function useWithdrawCreditApplication() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: Uuid) => client.post<CreditApplication>('/me/credit-applications/' + seg(id) + '/withdraw'),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: financingKeys.myApplications() }),
  });
}

// ---------- Portal del banco (rol BANK) ----------

export function useMyBank() {
  const client = useApiClient();
  return useQuery({
    queryKey: financingKeys.bankMe(),
    queryFn: () => client.get<Bank>('/bank/me'),
    retry: false,
  });
}

export function useSaveBankProduct() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, body }: { id?: Uuid; body: LoanProductRequest }) =>
      id
        ? client.put<LoanProduct>('/bank/products/' + seg(id), body)
        : client.post<LoanProduct>('/bank/products', body),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: financingKeys.bankMe() });
      void queryClient.invalidateQueries({ queryKey: financingKeys.products() });
    },
  });
}

export function useBankCreditApplications(status: CreditApplicationStatus | '', page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: financingKeys.bankApplications(status, page),
    queryFn: () =>
      client.get<Page<CreditApplication>>('/bank/credit-applications', { status: status || undefined, page, size: 20 }),
    placeholderData: (previous) => previous,
  });
}

/**
 * Abrir una solicitud SENT la pasa a IN_REVIEW con una accion explicita (POST .../review; el GET no cambia nada) y se
 * refresca la lista.
 */
export function useBankCreditApplication(id: Uuid | undefined) {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useQuery({
    queryKey: financingKeys.bankApplication(id ?? ''),
    queryFn: async () => {
      const data = await client.get<BankCreditApplication>('/bank/credit-applications/' + seg(id ?? ''));
      if (data.application.status !== 'SENT') return data;
      const reviewed = await client.post<BankCreditApplication>('/bank/credit-applications/' + seg(id ?? '') + '/review');
      void queryClient.invalidateQueries({ queryKey: ['bank', 'credit-applications', 'list'] });
      return reviewed;
    },
    enabled: Boolean(id),
  });
}

export function useDecideCreditApplication() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, body }: { id: Uuid; body: CreditDecisionRequest }) =>
      client.post<BankCreditApplication>('/bank/credit-applications/' + seg(id) + '/decision', body),
    onSuccess: (data, variables) => {
      queryClient.setQueryData(financingKeys.bankApplication(variables.id), data);
      void queryClient.invalidateQueries({ queryKey: ['bank', 'credit-applications', 'list'] });
    },
  });
}

function useSetBankApplication() {
  const queryClient = useQueryClient();
  return (id: Uuid, data: BankCreditApplication) => {
    queryClient.setQueryData(financingKeys.bankApplication(id), data);
    void queryClient.invalidateQueries({ queryKey: ['bank', 'credit-applications', 'list'] });
  };
}

/** El banco acepta la solicitud calificada o la rechaza como no calificada, con el motivo. */
export function useDecideCreditLead() {
  const client = useApiClient();
  const set = useSetBankApplication();
  return useMutation({
    mutationFn: ({ id, body }: { id: Uuid; body: LeadDecisionRequest }) =>
      client.post<BankCreditApplication>('/bank/credit-applications/' + seg(id) + '/lead', body),
    onSuccess: (data, variables) => set(variables.id, data),
  });
}

export function useReportPriorContact() {
  const client = useApiClient();
  const set = useSetBankApplication();
  return useMutation({
    mutationFn: ({ id, body }: { id: Uuid; body: PriorContactRequest }) =>
      client.post<BankCreditApplication>('/bank/credit-applications/' + seg(id) + '/prior-contact', body),
    onSuccess: (data, variables) => set(variables.id, data),
  });
}

export function useFormalizeCredit() {
  const client = useApiClient();
  const set = useSetBankApplication();
  return useMutation({
    mutationFn: ({ id, body }: { id: Uuid; body: FormalizationRequest }) =>
      client.post<BankCreditApplication>('/bank/credit-applications/' + seg(id) + '/formalization', body),
    onSuccess: (data, variables) => set(variables.id, data),
  });
}

export function useCancelCredit() {
  const client = useApiClient();
  const set = useSetBankApplication();
  return useMutation({
    mutationFn: ({ id, note }: { id: Uuid; note?: string }) =>
      client.post<BankCreditApplication>('/bank/credit-applications/' + seg(id) + '/cancellation', { note }),
    onSuccess: (data, variables) => set(variables.id, data),
  });
}

/** Convenio del propio banco; null cuando todavia no tiene. */
export function useMyBankAgreement() {
  const client = useApiClient();
  return useQuery({
    queryKey: financingKeys.bankAgreement(),
    queryFn: () => client.get<BankAgreement>('/bank/agreement').catch(nullWhenNoAgreement),
    retry: false,
  });
}

export function useMyBankSettlements() {
  const client = useApiClient();
  return useQuery({
    queryKey: financingKeys.bankSettlements(),
    queryFn: () => client.get<FinancingSettlement[]>('/bank/settlements'),
    retry: false,
  });
}

export function useMyBankSettlement(id: Uuid | null) {
  const client = useApiClient();
  return useQuery({
    queryKey: financingKeys.bankSettlement(id ?? ''),
    queryFn: () => client.get<FinancingSettlement>('/bank/settlements/' + seg(id ?? '')),
    enabled: Boolean(id),
  });
}

/** CSV de una liquidacion: del propio banco (scope 'bank') o desde el backoffice. */
export function useSettlementCsv(scope: 'bank' | 'admin') {
  const client = useApiClient();
  return useMutation({
    mutationFn: (id: Uuid) =>
      client.blob((scope === 'bank' ? '/bank/settlements/' : '/admin/financing/settlements/') + seg(id) + '/csv'),
  });
}

function nullWhenNoAgreement(error: unknown): null {
  if (error && typeof error === 'object' && 'code' in error && error.code === 'BANK_AGREEMENT_NOT_FOUND') {
    return null;
  }
  throw error;
}

// ---------- Backoffice ----------

export function useBankAgreementDefaults() {
  const client = useApiClient();
  return useQuery({
    queryKey: financingKeys.agreementDefaults(),
    queryFn: () => client.get<BankAgreementDefaults>('/admin/financing/agreement-defaults'),
    staleTime: 10 * 60_000,
  });
}

/** Convenio del banco; null cuando todavia no se ha firmado ninguno. */
export function useAdminBankAgreement(bankId: Uuid | null) {
  const client = useApiClient();
  return useQuery({
    queryKey: financingKeys.adminAgreement(bankId ?? ''),
    queryFn: () =>
      client.get<BankAgreement>('/admin/financing/banks/' + seg(bankId ?? '') + '/agreement').catch(nullWhenNoAgreement),
    enabled: Boolean(bankId),
    retry: false,
  });
}

export function useSaveBankAgreement() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ bankId, body }: { bankId: Uuid; body: BankAgreementRequest }) =>
      client.put<BankAgreement>('/admin/financing/banks/' + seg(bankId) + '/agreement', body),
    onSuccess: (data, variables) => queryClient.setQueryData(financingKeys.adminAgreement(variables.bankId), data),
  });
}

export function useAdminSettlements(period: string, bankId: string) {
  const client = useApiClient();
  return useQuery({
    queryKey: financingKeys.adminSettlements(period, bankId),
    queryFn: () =>
      client.get<FinancingSettlement[]>('/admin/financing/settlements', {
        period: period || undefined,
        bankId: bankId || undefined,
      }),
    placeholderData: (previous) => previous,
  });
}

export function useAdminSettlement(id: Uuid | null) {
  const client = useApiClient();
  return useQuery({
    queryKey: financingKeys.adminSettlement(id ?? ''),
    queryFn: () => client.get<FinancingSettlement>('/admin/financing/settlements/' + seg(id ?? '')),
    enabled: Boolean(id),
  });
}

export function useReconcileSettlement() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, note }: { id: Uuid; note?: string }) =>
      client.post<FinancingSettlement>('/admin/financing/settlements/' + seg(id) + '/reconcile', { note }),
    onSuccess: (data) => {
      queryClient.setQueryData(financingKeys.adminSettlement(data.id), data);
      void queryClient.invalidateQueries({ queryKey: ['backoffice', 'financing', 'settlements', 'list'] });
    },
  });
}

/** ADMIN: liquida un mes cerrado (el job lo hace el dia 1). */
export function useGenerateSettlements() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (period: string) =>
      client.post<FinancingSettlement[]>('/admin/financing/settlements/generate', { period }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['backoffice', 'financing', 'settlements'] }),
  });
}

export function useAdminBanks() {
  const client = useApiClient();
  return useQuery({
    queryKey: financingKeys.adminBanks(),
    queryFn: () => client.get<Bank[]>('/admin/financing/banks'),
  });
}

function useInvalidateAdminBanks() {
  const queryClient = useQueryClient();
  return () => {
    void queryClient.invalidateQueries({ queryKey: financingKeys.adminBanks() });
    void queryClient.invalidateQueries({ queryKey: financingKeys.products() });
  };
}

export function useSaveBank() {
  const client = useApiClient();
  const invalidate = useInvalidateAdminBanks();
  return useMutation({
    mutationFn: ({ id, body }: { id?: Uuid; body: BankRequest }) =>
      id
        ? client.put<Bank>('/admin/financing/banks/' + seg(id), body)
        : client.post<Bank>('/admin/financing/banks', body),
    onSuccess: invalidate,
  });
}

export function useAddBankOperator() {
  const client = useApiClient();
  const invalidate = useInvalidateAdminBanks();
  return useMutation({
    mutationFn: ({ bankId, email }: { bankId: Uuid; email: string }) =>
      client.post<Bank>('/admin/financing/banks/' + seg(bankId) + '/operators', { email }),
    onSuccess: invalidate,
  });
}

export function useRemoveBankOperator() {
  const client = useApiClient();
  const invalidate = useInvalidateAdminBanks();
  return useMutation({
    mutationFn: ({ bankId, userId }: { bankId: Uuid; userId: Uuid }) =>
      client.delete<Bank>('/admin/financing/banks/' + seg(bankId) + '/operators/' + seg(userId)),
    onSuccess: invalidate,
  });
}

export function useSaveAdminLoanProduct() {
  const client = useApiClient();
  const invalidate = useInvalidateAdminBanks();
  return useMutation({
    mutationFn: ({ bankId, id, body }: { bankId: Uuid; id?: Uuid; body: LoanProductRequest }) =>
      id
        ? client.put<LoanProduct>('/admin/financing/loan-products/' + seg(id), body)
        : client.post<LoanProduct>('/admin/financing/banks/' + seg(bankId) + '/products', body),
    onSuccess: invalidate,
  });
}

export function useAdminCreditApplications(status: CreditApplicationStatus | '', page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: financingKeys.adminApplications(status, page),
    queryFn: () =>
      client.get<Page<CreditOversightItem>>('/admin/financing/credit-applications', {
        status: status || undefined,
        page,
        size: 20,
      }),
    placeholderData: (previous) => previous,
  });
}
