import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import { DEFAULT_PAGE_SIZE } from './hooks';
import type {
  AddCoverageOfferRequest,
  BackofficeClaim,
  BackofficeCoverageRequest,
  BackofficeIncludedWarranty,
  ClaimCaseView,
  ClaimStatus,
  CoverageAgreement,
  CoverageContract,
  CoveragePartner,
  CoveragePartnerOption,
  CoverageProduct,
  CoveragePublicSettings,
  CoverageReconciliation,
  CoverageRequest,
  CoverageRequestCounts,
  CoverageRequestOrigin,
  CoverageRequestStatus,
  CreateCoverageRequest,
  IncludedWarrantyStatus,
  InsuranceContactRequest,
  InsuranceContactResult,
  IssueContractRequest,
  LineStatus,
  ManualCoverageVehicle,
  MoveClaimRequest,
  MyCoverage,
  Page,
  PublicListingWarranty,
  ReconciliationStatus,
  RegisterIncludedSaleRequest,
  ReportClaimRequest,
  SaveCoverageAgreementRequest,
  SaveCoveragePartnerRequest,
  Uuid,
  WarrantyCatalog,
  WarrantyPlan,
} from './types';

// Respaldo con aliados (add-respaldo-aliados): seguro canalizado por una corredora (D13), garantia mecanica opcional
// que elige el comprador (D12), financiamiento con aliados y casos de averia. La garantia incluida en la certificacion
// (D11) fue reemplazada y ya no se ofrece. Motoria no emite polizas: el portal nunca muestra «cubierto» por una
// cotizacion; solo con poliza emitida (numero, fechas verificadas y documento), garantia activa o credito desembolsado.

export type CoverageTone = 'success' | 'warning' | 'error' | 'neutral' | 'info';

/** Codigo de solicitud MOT-XXXXX y de caso de averia MOT-A-XXXXX (sin 0, O, 1, I ni L). */
export const COVERAGE_REQUEST_CODE = /^MOT-[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{5}$/;
export const CLAIM_CODE = /^MOT-A-[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{5}$/;

const COVERED: readonly CoverageRequestStatus[] = ['ISSUED', 'ACTIVE', 'DISBURSED'];
const EXITS: readonly CoverageRequestStatus[] = ['DECLINED_BY_PARTNER', 'DECLINED_BY_BUYER', 'EXPIRED', 'CANCELLED'];

/** Producto que atiende cada tipo de aliado. */
export function productForPartnerType(type: CoveragePartner['type']): CoverageProduct {
  return type === 'INSURER' || type === 'INSURANCE_BROKER' ? 'INSURANCE' : type === 'WARRANTY_PROVIDER' ? 'WARRANTY' : 'FINANCING';
}

/** Planes de la garantia opcional que el comprador puede elegir ahora (los reservados no se muestran). */
export function availableWarrantyPlans(catalog: Pick<WarrantyCatalog, 'plans'> | null | undefined): WarrantyPlan[] {
  return (catalog?.plans ?? []).filter((plan) => plan.available);
}

/**
 * Casas rodantes (design D12): con la categoria RV hay que decir si se pide tambien el habitaculo; si la categoria no
 * se conoce (un informe), la eleccion es opcional; para otros vehiculos no aplica.
 */
export function rvScopeMode(category: string | null | undefined): 'required' | 'optional' | 'none' {
  if (category === 'RV') return 'required';
  return category ? 'none' : 'optional';
}

/** Cuerpo de «Solicitar contacto de …» segun el origen; null si falta el dato del carro. */
export function insuranceContactPayload(
  origin: CoverageRequestOrigin,
  target: {
    listingId?: Uuid | null;
    verificationOrderId?: Uuid | null;
    reportToken?: string | null;
    inspectionId?: Uuid | null;
    vehicle?: ManualCoverageVehicle | null;
  },
  consentVersion: string,
): InsuranceContactRequest | null {
  const base = { origin, consentAccepted: true, consentVersion };
  switch (origin) {
    case 'LISTING':
      return target.listingId ? { ...base, listingId: target.listingId } : null;
    case 'VERIFICATION_REPORT':
      return target.verificationOrderId ? { ...base, verificationOrderId: target.verificationOrderId } : null;
    case 'SHARED_REPORT':
      return target.reportToken ? { ...base, reportToken: target.reportToken } : null;
    case 'CERTIFICATION_REPORT':
      return target.inspectionId ? { ...base, inspectionId: target.inspectionId } : null;
    case 'MI_GARAJE':
      if (target.listingId) return { ...base, listingId: target.listingId };
      if (target.verificationOrderId) return { ...base, verificationOrderId: target.verificationOrderId };
      return target.vehicle && target.vehicle.plate.trim() ? { ...base, vehicle: target.vehicle } : null;
  }
}

/** Sigue en curso (cuenta para la regla de una solicitud abierta por vehiculo y producto). */
export function isCoverageRequestOpen(status: CoverageRequestStatus): boolean {
  return !COVERED.includes(status) && !EXITS.includes(status);
}

/**
 * «Cubierto» solo con el dato del backend (contrato activo o desembolso) y un estado cubierto. Una cotizacion o una
 * oferta aceptada nunca se muestran como cobertura.
 */
export function isCovered(request: Pick<CoverageRequest, 'covered' | 'status'>): boolean {
  return request.covered && COVERED.includes(request.status);
}

/** Tono del estado de una solicitud. */
export function coverageStatusTone(request: Pick<CoverageRequest, 'covered' | 'status'>): CoverageTone {
  if (isCovered(request)) return 'success';
  switch (request.status) {
    case 'QUOTED':
    case 'OFFERED':
    case 'PREAPPROVED':
    case 'ACCEPTED':
      return 'info';
    case 'DECLINED_BY_PARTNER':
      return 'error';
    case 'DECLINED_BY_BUYER':
    case 'EXPIRED':
    case 'CANCELLED':
      return 'neutral';
    default:
      return 'warning';
  }
}

/** Pasos visibles de cada producto (maquinas de estados separadas, design D3). */
export function coverageSteps(product: CoverageProduct): CoverageRequestStatus[] {
  switch (product) {
    case 'INSURANCE':
      return ['REQUESTED', 'SENT', 'QUOTED', 'ACCEPTED', 'ISSUED'];
    case 'WARRANTY':
      return ['REQUESTED', 'ELIGIBILITY_CHECK', 'OFFERED', 'ACCEPTED', 'ACTIVE'];
    default:
      return ['SENT', 'IN_REVIEW', 'PREAPPROVED', 'DISBURSED'];
  }
}

/** Acciones del comprador (las mismas reglas que el backend). El financiamiento se gestiona en su propia pagina. */
export function coverageRequestActions(request: Pick<CoverageRequest, 'product' | 'status' | 'offers'>) {
  const offered = request.status === 'QUOTED' || request.status === 'OFFERED';
  return {
    acceptOffer: request.product !== 'FINANCING' && offered && request.offers.some((offer) => offer.status === 'PENDING'),
    withdraw: request.product !== 'FINANCING' && isCoverageRequestOpen(request.status),
  };
}

/** Tono de un caso de averia. */
export function claimTone(status: ClaimStatus): CoverageTone {
  switch (status) {
    case 'AUTHORIZED':
    case 'REPAIRED':
    case 'PAID':
      return 'success';
    case 'PARTIALLY_AUTHORIZED':
      return 'info';
    case 'REJECTED':
      return 'error';
    case 'CLOSED':
      return 'neutral';
    default:
      return 'warning';
  }
}

/** El caso paso su plazo (SLA) sin cambiar de estado. Se vuelve a revisar la hora por si la pagina quedo abierta. */
export function isClaimDelayed(claim: Pick<ClaimCaseView, 'status' | 'statusDueAt' | 'delayed'>, now: Date = new Date()): boolean {
  if (claim.status === 'CLOSED') return false;
  if (claim.delayed) return true;
  if (!claim.statusDueAt) return false;
  const due = Date.parse(claim.statusDueAt);
  return Number.isFinite(due) && due < now.getTime();
}

/** Se puede reportar una averia con una garantia activa y vigente. */
export function canReportClaim(contract: Pick<CoverageContract, 'product' | 'active' | 'status' | 'endsAt'>, now: Date = new Date()): boolean {
  if (contract.product !== 'WARRANTY' || !contract.active || contract.status !== 'ACTIVE') return false;
  const ends = Date.parse(contract.endsAt);
  return Number.isFinite(ends) && ends > now.getTime();
}

export interface ClaimFormInput {
  description: string;
  mileage: string;
}

/** Errores del formulario «Reportar una avería» (claves de i18n en coverage.claimForm.*). */
export function validateClaimForm(input: ClaimFormInput): { description?: string; mileage?: string } {
  const errors: { description?: string; mileage?: string } = {};
  const description = input.description.trim();
  if (description.length < 10) errors.description = 'descriptionShort';
  else if (description.length > 2000) errors.description = 'descriptionLong';
  const raw = input.mileage.trim();
  const km = Number(raw);
  if (!raw || !/^\d+$/.test(raw) || !Number.isInteger(km) || km < 0 || km > 2_000_000) errors.mileage = 'mileageInvalid';
  return errors;
}

/** Garantia incluida (D11, historico): solo ACTIVE es una cobertura; en venta todavia no cubre nada. */
export function includedWarrantyTone(status: IncludedWarrantyStatus): CoverageTone {
  switch (status) {
    case 'ACTIVE':
      return 'success';
    case 'ON_SALE':
      return 'info';
    case 'PENDING_PAYMENT':
    case 'AWAITING_CERTIFICATION':
      return 'warning';
    default:
      return 'neutral';
  }
}

/** Transiciones de una conciliacion mensual (las mismas reglas que el backend). */
export function reconciliationNext(status: ReconciliationStatus): ReconciliationStatus[] {
  switch (status) {
    case 'DRAFT':
      return ['SENT'];
    case 'SENT':
      return ['CONFIRMED', 'DISPUTED'];
    case 'DISPUTED':
      return ['CONFIRMED', 'DRAFT'];
    case 'CONFIRMED':
      return ['CLOSED'];
    default:
      return [];
  }
}

/** Periodo yyyy-MM en hora de Costa Rica (UTC-6, sin horario de verano), desplazado en meses. */
export function coveragePeriod(now: Date = new Date(), offsetMonths = 0): string {
  const local = new Date(now.getTime() - 6 * 3_600_000);
  const date = new Date(Date.UTC(local.getUTCFullYear(), local.getUTCMonth() + offsetMonths, 1));
  return date.getUTCFullYear() + '-' + String(date.getUTCMonth() + 1).padStart(2, '0');
}

/** Enlace externo seguro del aliado (solo https y wa.me). */
export function safePartnerUrl(url: string | null | undefined): string | null {
  if (!url) return null;
  try {
    const parsed = new URL(url);
    return parsed.protocol === 'https:' ? parsed.href : null;
  } catch {
    return null;
  }
}

export const coverageKeys = {
  settings: () => ['coverage', 'settings'] as const,
  partners: (product: CoverageProduct) => ['coverage', 'partners', product] as const,
  listing: (id: Uuid) => ['coverage', 'listing', id] as const,
  listings: (ids: string) => ['coverage', 'listings', ids] as const,
  mine: () => ['coverage', 'mine'] as const,
};

// ---------- Publico ----------

export function useCoverageSettings() {
  const client = useApiClient();
  return useQuery({
    queryKey: coverageKeys.settings(),
    queryFn: () => client.get<CoveragePublicSettings>('/coverage/public/settings'),
    staleTime: 5 * 60_000,
  });
}

export function useCoveragePartners(product: CoverageProduct, enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: coverageKeys.partners(product),
    queryFn: () => client.get<CoveragePartnerOption[]>('/coverage/partners', { product }),
    enabled,
    staleTime: 60_000,
  });
}

/** Sello de garantia de un anuncio: solo con una garantia vigente. */
export function useListingWarranty(listingId: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: coverageKeys.listing(listingId ?? ''),
    queryFn: () => client.get<PublicListingWarranty>('/coverage/listings/' + seg(listingId ?? '') + '/warranty'),
    enabled: Boolean(listingId),
    staleTime: 60_000,
  });
}

/** De estas tarjetas, cuales tienen una garantia vigente (hasta 60 ids). */
export function useListingsWithWarranty(ids: Uuid[]) {
  const client = useApiClient();
  const joined = [...ids].sort().slice(0, 60).join(',');
  return useQuery({
    queryKey: coverageKeys.listings(joined),
    queryFn: () => client.get<Uuid[]>('/coverage/listings/warranty', { ids: joined }),
    enabled: joined.length > 0,
    staleTime: 60_000,
  });
}

// ---------- Comprador ----------

export function useMyCoverage(enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: coverageKeys.mine(),
    queryFn: () => client.get<MyCoverage>('/me/coverage'),
    enabled,
  });
}

function useCoverageMutation<A, R>(fn: (args: A) => Promise<R>) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: fn,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['coverage'] }),
  });
}

export function useCreateCoverageRequest() {
  const client = useApiClient();
  return useCoverageMutation((request: CreateCoverageRequest) => client.post<CoverageRequest>('/me/coverage/requests', request));
}

export function useAcceptCoverageOffer() {
  const client = useApiClient();
  return useCoverageMutation(({ requestId, offerId }: { requestId: Uuid; offerId: Uuid }) =>
    client.post<CoverageRequest>('/me/coverage/requests/' + seg(requestId) + '/offers/' + seg(offerId) + '/accept'),
  );
}

export function useWithdrawCoverageRequest() {
  const client = useApiClient();
  return useCoverageMutation((requestId: Uuid) =>
    client.post<CoverageRequest>('/me/coverage/requests/' + seg(requestId) + '/withdraw'),
  );
}

export function useReportClaim() {
  const client = useApiClient();
  return useCoverageMutation((request: ReportClaimRequest) => client.post<ClaimCaseView>('/me/coverage/claims', request));
}

export function useRequestClaimReview() {
  const client = useApiClient();
  return useCoverageMutation((claimId: Uuid) => client.post<ClaimCaseView>('/me/coverage/claims/' + seg(claimId) + '/review'));
}

/**
 * «Solicitar contacto de …» (design D13): entrada publica del servicio de seguros con la corredora. La usan la ficha,
 * los informes y «Mi Garaje» (origen MI_GARAJE).
 */
export function useRequestInsuranceContact() {
  const client = useApiClient();
  return useCoverageMutation((request: InsuranceContactRequest) =>
    client.post<InsuranceContactResult>('/me/coverage/insurance-contact', request),
  );
}

// ---------- Backoffice ----------

const BO = '/backoffice/coverage';

function useBackofficeMutation<A, R>(fn: (args: A) => Promise<R>) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: fn,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['backoffice', 'coverage'] }),
  });
}

export function useCoverageAdminPartners() {
  const client = useApiClient();
  return useQuery({
    queryKey: ['backoffice', 'coverage', 'partners'],
    queryFn: () => client.get<CoveragePartner[]>(BO + '/partners'),
  });
}

export function useSaveCoveragePartner() {
  const client = useApiClient();
  return useBackofficeMutation(({ id, data }: { id?: Uuid; data: SaveCoveragePartnerRequest }) =>
    id ? client.put<CoveragePartner>(BO + '/partners/' + seg(id), data) : client.post<CoveragePartner>(BO + '/partners', data),
  );
}

export function useCoverageAgreements(partnerId?: Uuid) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['backoffice', 'coverage', 'agreements', partnerId ?? ''],
    queryFn: () => client.get<CoverageAgreement[]>(BO + '/agreements', { partnerId }),
  });
}

export function useSaveCoverageAgreement() {
  const client = useApiClient();
  return useBackofficeMutation(({ id, data }: { id?: Uuid; data: SaveCoverageAgreementRequest }) =>
    id
      ? client.put<CoverageAgreement>(BO + '/agreements/' + seg(id), data)
      : client.post<CoverageAgreement>(BO + '/agreements', data),
  );
}

export function useCoverageRequestsTray(product: CoverageProduct | '', status: CoverageRequestStatus | '', page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['backoffice', 'coverage', 'requests', product, status, page],
    queryFn: () =>
      client.get<Page<CoverageRequest>>(BO + '/requests', {
        product: product || undefined,
        status: status || undefined,
        page,
        size: DEFAULT_PAGE_SIZE,
      }),
    placeholderData: (previous) => previous,
  });
}

/** Conteos por estado y embudo de seguros (solicitudes, cotizaciones, polizas y renovaciones por separado). */
export function useCoverageRequestCounts(product: CoverageProduct | '') {
  const client = useApiClient();
  return useQuery({
    queryKey: ['backoffice', 'coverage', 'counts', product],
    queryFn: () => client.get<CoverageRequestCounts>(BO + '/requests/counts', { product: product || undefined }),
  });
}

export function useBackofficeCoverageRequest(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['backoffice', 'coverage', 'request', id ?? ''],
    queryFn: () => client.get<BackofficeCoverageRequest>(BO + '/requests/' + seg(id ?? '')),
    enabled: Boolean(id),
  });
}

export type CoverageRequestAction =
  | { kind: 'transition'; to: CoverageRequestStatus; note?: string }
  | { kind: 'offer'; offer: AddCoverageOfferRequest }
  | { kind: 'decision'; note: string }
  | { kind: 'priorCustomer'; priorCustomer: boolean }
  | { kind: 'issue'; issue: IssueContractRequest }
  | { kind: 'disburse'; amount: number; currency: string };

export function useCoverageRequestAction(id: Uuid) {
  const client = useApiClient();
  const base = BO + '/requests/' + seg(id);
  return useBackofficeMutation((action: CoverageRequestAction) => {
    switch (action.kind) {
      case 'transition':
        return client.post<BackofficeCoverageRequest>(base + '/transition', { to: action.to, note: action.note });
      case 'offer':
        return client.post<BackofficeCoverageRequest>(base + '/offers', action.offer);
      case 'decision':
        return client.put<BackofficeCoverageRequest>(base + '/partner-decision', { note: action.note });
      case 'priorCustomer':
        return client.put<BackofficeCoverageRequest>(base + '/prior-customer', { priorCustomer: action.priorCustomer });
      case 'issue':
        return client.post<BackofficeCoverageRequest>(base + '/issue', action.issue);
      case 'disburse':
        return client.post<BackofficeCoverageRequest>(base + '/disburse', { amount: action.amount, currency: action.currency });
    }
  });
}

export function useClaimsTray(status: ClaimStatus | '', overdue: boolean, page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['backoffice', 'coverage', 'claims', status, overdue, page],
    queryFn: () =>
      client.get<Page<ClaimCaseView>>(BO + '/claims', {
        status: status || undefined,
        overdue: overdue || undefined,
        page,
        size: DEFAULT_PAGE_SIZE,
      }),
    placeholderData: (previous) => previous,
    refetchInterval: 60_000,
  });
}

export function useBackofficeClaim(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['backoffice', 'coverage', 'claim', id ?? ''],
    queryFn: () => client.get<BackofficeClaim>(BO + '/claims/' + seg(id ?? '')),
    enabled: Boolean(id),
  });
}

export function useMoveClaim(id: Uuid) {
  const client = useApiClient();
  return useBackofficeMutation((request: MoveClaimRequest) =>
    client.post<BackofficeClaim>(BO + '/claims/' + seg(id) + '/move', request),
  );
}

export function useReconciliations(period: string) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['backoffice', 'coverage', 'reconciliations', period],
    queryFn: () => client.get<CoverageReconciliation[]>(BO + '/reconciliations', { period }),
    enabled: /^\d{4}-(0[1-9]|1[0-2])$/.test(period),
  });
}

export function useGenerateReconciliations() {
  const client = useApiClient();
  return useBackofficeMutation((request: { period: string; partnerId?: Uuid }) =>
    client.post<CoverageReconciliation[]>(BO + '/reconciliations/generate', request),
  );
}

export function useMoveReconciliation() {
  const client = useApiClient();
  return useBackofficeMutation(({ id, to, note }: { id: Uuid; to: ReconciliationStatus; note?: string }) =>
    client.post<CoverageReconciliation>(BO + '/reconciliations/' + seg(id) + '/move', { to, note }),
  );
}

export function useAnswerReconciliationLine() {
  const client = useApiClient();
  return useBackofficeMutation(
    ({ id, lineId, status, note }: { id: Uuid; lineId: Uuid; status: LineStatus; note?: string }) =>
      client.put<CoverageReconciliation>(BO + '/reconciliations/' + seg(id) + '/lines/' + seg(lineId), { status, note }),
  );
}

export function useIncludedWarrantiesTray(status: IncludedWarrantyStatus | '', page: number) {
  const client = useApiClient();
  return useQuery({
    queryKey: ['backoffice', 'coverage', 'included', status, page],
    queryFn: () =>
      client.get<Page<BackofficeIncludedWarranty>>(BO + '/included-warranties', {
        status: status || undefined,
        page,
        size: DEFAULT_PAGE_SIZE,
      }),
    placeholderData: (previous) => previous,
  });
}

export type IncludedWarrantyAction =
  | { kind: 'sale'; sale: RegisterIncludedSaleRequest }
  | { kind: 'premiumPaid' }
  | { kind: 'refresh' };

export function useIncludedWarrantyAction(id: Uuid) {
  const client = useApiClient();
  const base = BO + '/included-warranties/' + seg(id);
  return useBackofficeMutation((action: IncludedWarrantyAction) => {
    switch (action.kind) {
      case 'sale':
        return client.post<BackofficeIncludedWarranty>(base + '/sale', action.sale);
      case 'premiumPaid':
        return client.post<BackofficeIncludedWarranty>(base + '/premium-paid');
      case 'refresh':
        return client.post<BackofficeIncludedWarranty>(base + '/refresh');
    }
  });
}
