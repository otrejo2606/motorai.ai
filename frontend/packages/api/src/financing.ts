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
  CreditApplication,
  CreditApplicationRequest,
  CreditApplicationStatus,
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
  LoanProductRequest,
  MyFinancialProfile,
  Page,
  PriorContactRequest,
  Uuid,
} from './types';

// Estudio crediticio (add-estudio-crediticio): simulador publico por banco, perfil financiero del comprador,
// solicitudes de precalificacion, portal del banco y supervision del backoffice. Motoria no consulta el CIC de la
// SUGEF: el banco decide.

export const financingKeys = {
  products: () => ['financing', 'products'] as const,
  simulation: (request: CreditSimulationRequest, signedIn: boolean) =>
    ['financing', 'simulation', request.listingId, request.downPayment, request.termMonths, signedIn] as const,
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

/** Criterios para ordenar la comparativa entre bancos. */
export const CREDIT_COMPARE_SORTS = ['monthlyPayment', 'creditCost', 'annualRate'] as const;
export type CreditCompareSort = (typeof CREDIT_COMPARE_SORTS)[number];

/**
 * Una fila de la comparativa: los montos de la opcion llevados a la moneda del anuncio (con el tipo de cambio de
 * referencia cuando el banco presta en otra moneda), para poder compararlos entre si.
 */
export interface CreditComparisonRow {
  option: CreditSimulationOption;
  converted: boolean;
  monthlyPayment: number;
  originationFee: number;
  totalInterest: number;
  /** Lo que cuesta el credito: intereses mas comision de formalizacion. */
  creditCost: number;
  totalPaid: number;
  eligible: boolean;
  lowestPayment: boolean;
  lowestCost: boolean;
}

export function toCurrency(amount: number, from: string, to: string, colonesPerDollar: number): number {
  if (from === to || !colonesPerDollar) return amount;
  if (from === 'USD' && to === 'CRC') return Math.round(amount * colonesPerDollar * 100) / 100;
  if (from === 'CRC' && to === 'USD') return Math.round((amount / colonesPerDollar) * 100) / 100;
  return amount;
}

/**
 * Comparativa de financiamientos (add-estudio-crediticio): ordena las opciones por el criterio elegido, primero las
 * que cumplen las condiciones del banco, y marca la menor cuota y el menor costo total entre las que cumplen.
 */
export function compareCreditOptions(
  options: CreditSimulationOption[],
  listingCurrency: string,
  colonesPerDollar: number,
  sort: CreditCompareSort = 'monthlyPayment',
): CreditComparisonRow[] {
  const rows = options.map((option) => {
    const to = (amount: number) => toCurrency(amount, option.currency, listingCurrency, colonesPerDollar);
    const totalInterest = to(option.totalInterest);
    const originationFee = to(option.originationFee);
    return {
      option,
      converted: option.currency !== listingCurrency,
      monthlyPayment: to(option.monthlyPayment),
      originationFee,
      totalInterest,
      creditCost: Math.round((totalInterest + originationFee) * 100) / 100,
      totalPaid: to(option.totalPaid),
      eligible: canApplyOption(option),
      lowestPayment: false,
      lowestCost: false,
    };
  });
  const eligible = rows.filter((row) => row.eligible);
  if (eligible.length > 1) {
    const minPayment = Math.min(...eligible.map((row) => row.monthlyPayment));
    const minCost = Math.min(...eligible.map((row) => row.creditCost));
    for (const row of eligible) {
      row.lowestPayment = row.monthlyPayment === minPayment;
      row.lowestCost = row.creditCost === minCost;
    }
  }
  const key = (row: CreditComparisonRow) =>
    sort === 'annualRate' ? row.option.annualRate : sort === 'creditCost' ? row.creditCost : row.monthlyPayment;
  return rows.sort((a, b) => Number(b.eligible) - Number(a.eligible) || key(a) - key(b));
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

/** Abrir una solicitud SENT la pasa a IN_REVIEW: se refresca la lista. */
export function useBankCreditApplication(id: Uuid | undefined) {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useQuery({
    queryKey: financingKeys.bankApplication(id ?? ''),
    queryFn: async () => {
      const data = await client.get<BankCreditApplication>('/bank/credit-applications/' + seg(id ?? ''));
      void queryClient.invalidateQueries({ queryKey: ['bank', 'credit-applications', 'list'] });
      return data;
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
