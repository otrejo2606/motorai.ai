import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import type {
  AmortizationSchedule,
  Bank,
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
  LoanProduct,
  LoanProductRequest,
  MyFinancialProfile,
  Page,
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

// ---------- Backoffice ----------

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
