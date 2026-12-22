import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import { queryKeys } from './hooks';
import { marketKeys } from './market';
import type { IsoDateTime, ListingDetail, Page, Uuid } from './types';

// Plan maestro comercial (add-plan-maestro-comercial): los dos botones de la ficha («Escribir al vendedor» y «Pedir
// verificacion»), los planes de agencia y la venta asistida «Cierre Seguro». Los precios vienen siempre del backend.

// ---------- Ficha: dos botones ----------

/** «MOT-» y solo digitos (los codigos de solicitudes a aliados llevan letras). */
export const LISTING_CODE = /^MOT-[0-9]{4,10}$/;

/** «Escribir al vendedor»: el backend redirige a wa.me sin publicar el numero y cuenta el clic. */
export function sellerWhatsappHref(apiBaseUrl: string, listingId: Uuid): string {
  return apiBaseUrl.replace(/[/]+$/, '') + '/listings/' + seg(listingId) + '/whatsapp';
}

/**
 * «Escribir al vendedor» con sesion: el backend devuelve el enlace wa.me (con un limite diario por usuario) y la pagina
 * lo abre. El numero nunca se publica.
 */
export function useSellerWhatsapp() {
  const client = useApiClient();
  return useMutation({
    mutationFn: (listingId: Uuid) => client.get<{ url: string }>('/listings/' + seg(listingId) + '/whatsapp'),
  });
}

/** Texto de «Pedir verificacion»: el asistente reconoce el codigo y ofrece los niveles con la placa del anuncio. */
export function verifyMessage(name: string, code: string | null | undefined): string {
  return ['Quiero verificar el', name.trim(), code ?? ''].filter(Boolean).join(' ');
}

/**
 * «Pedir verificacion»: WhatsApp de Motoria con el texto prellenado; sin numero configurado, la pagina /verificar con el
 * anuncio (la placa la pone el backend; nunca se publica).
 */
export function verifyRequestHref(whatsappNumber: string, name: string, code: string | null | undefined): string {
  const digits = whatsappNumber.replace(/\D/g, '');
  if (digits.length >= 8) {
    return 'https://wa.me/' + digits + '?text=' + encodeURIComponent(verifyMessage(name, code));
  }
  return code && LISTING_CODE.test(code) ? '/verificar?anuncio=' + encodeURIComponent(code) : '/verificar';
}

/** Texto para compartir la ficha: nombre, precio y codigo de referencia. */
export function shareTitle(name: string, price: string, code: string | null | undefined): string {
  return [name, price, code].filter(Boolean).join(' · ');
}

/** Registra el clic de salida de «Pedir verificacion»; nunca falla para la persona. */
export function useReportVerifyClick() {
  const client = useApiClient();
  return (listingId: Uuid) => {
    client.post<void>('/listings/' + seg(listingId) + '/verify-click').catch(() => undefined);
  };
}

/** El vendedor elige (o quita, con vacio) el WhatsApp de este anuncio. */
export function useUpdateContactWhatsapp() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ listingId, whatsapp }: { listingId: Uuid; whatsapp: string | null }) =>
      client.put<ListingDetail>('/listings/' + seg(listingId) + '/contact-whatsapp', { whatsapp }),
    onSuccess: (_data, variables) => {
      void queryClient.invalidateQueries({ queryKey: queryKeys.listing(variables.listingId) });
      void queryClient.invalidateQueries({ queryKey: marketKeys.stats(variables.listingId) });
    },
  });
}

/** Mismo criterio que el backend: 8 digitos (Costa Rica) o con el codigo de pais; vacio quita el numero. */
export function isWhatsappNumber(value: string): boolean {
  const text = value.trim();
  if (!text) return true;
  if (!/^\+?[0-9 ()-]{8,24}$/.test(text)) return false;
  const digits = text.replace(/\D/g, '');
  return digits.length === 8 || (digits.length >= 10 && digits.length <= 15);
}

// ---------- Planes de agencia ----------

export interface AgencyPlan {
  code: string;
  maxListings: number;
  monthlyPrice: number;
  currency: string;
}

export interface AgencyPlanCatalog {
  plans: AgencyPlan[];
  currency: string;
  /** false durante el piloto: las agencias publican gratis. */
  active: boolean;
  /** Mas anuncios que este: cotizar. */
  quoteAbove: number | null;
  contactEmail: string | null;
}

export function useAgencyPlans() {
  const client = useApiClient();
  return useQuery({
    queryKey: ['agency-plans'] as const,
    queryFn: () => client.get<AgencyPlanCatalog>('/agency-plans'),
    staleTime: 5 * 60 * 1000,
  });
}

/** Plan configurado para un codigo (sin distinguir mayusculas). */
export function findAgencyPlan(plans: AgencyPlan[] | undefined, code: string | null | undefined): AgencyPlan | undefined {
  if (!plans || !code) return undefined;
  const wanted = code.trim().toUpperCase();
  return plans.find((plan) => plan.code.toUpperCase() === wanted);
}

// ---------- Venta asistida «Cierre Seguro» ----------

export const ASSISTED_SALE_STATUSES = ['REQUESTED', 'ACTIVE', 'CLOSED', 'CANCELLED'] as const;
export type AssistedSaleStatus = (typeof ASSISTED_SALE_STATUSES)[number];

export const COMMISSION_CHARGE_STATUSES = ['NONE', 'PENDING', 'PAID', 'UNPAID', 'NO_PROVIDER'] as const;
export type CommissionChargeStatus = (typeof COMMISSION_CHARGE_STATUSES)[number];

export interface AssistedSaleRate {
  rate: number;
  minFee: number;
  maxFee: number;
}

export interface AssistedSaleTerms {
  enabled: boolean;
  /** Version y fecha de las condiciones (AAAA-MM-DD). */
  version: string;
  currency: string;
  attributionDays: number;
  credit: number;
  privateSeller: AssistedSaleRate;
  dealer: AssistedSaleRate;
  usdCrcRate: number;
}

export interface AssistedSaleLead {
  id: Uuid;
  name: string;
  phone: string;
  introducedOn: string;
  priorContact: boolean;
  note: string | null;
  attributableUntil: string | null;
}

export interface AssistedSale {
  id: Uuid;
  listingId: Uuid;
  listingCode: string;
  listingTitle: string;
  sellerId: Uuid | null;
  sellerKind: 'PRIVATE' | 'DEALER';
  status: AssistedSaleStatus;
  termsVersion: string;
  termsAcceptedAt: IsoDateTime;
  rate: number;
  minFee: number;
  maxFee: number;
  currency: string;
  attributionDays: number;
  credit: number;
  createdAt: IsoDateTime;
  acceptedAt: IsoDateTime | null;
  closedAt: IsoDateTime | null;
  finalPrice: number | null;
  finalCurrency: string | null;
  exchangeRate: number | null;
  finalPriceFee: number | null;
  evidence: string | null;
  buyerLeadId: Uuid | null;
  attributed: boolean | null;
  creditApplied: boolean | null;
  grossFee: number | null;
  commission: number | null;
  chargeStatus: CommissionChargeStatus | null;
  chargeId: Uuid | null;
  checkoutUrl: string | null;
  cancelledAt: IsoDateTime | null;
  cancelReason: string | null;
  leadCount: number;
  /** Solo en el backoffice. */
  leads: AssistedSaleLead[] | null;
}

export interface CommissionQuote {
  gross: number;
  credit: number;
  commission: number;
}

const cents = (value: number) => Math.round(value * 100) / 100;

/**
 * Calculadora (misma regla que AssistedSaleCommission del backend): la tasa sobre el precio final, entre el minimo y el
 * maximo, menos el credito si ya pago la verificacion de ese carro; nunca menos de 0. Sin comprador atribuible: 0.
 */
export function assistedSaleCommission(
  price: number,
  rate: AssistedSaleRate,
  credit: number,
  creditApplies: boolean,
  attributed = true,
): CommissionQuote {
  if (!attributed || !Number.isFinite(price) || price <= 0) return { gross: 0, credit: 0, commission: 0 };
  const gross = Math.min(Math.max(cents(price * rate.rate), rate.minFee), rate.maxFee);
  const discount = creditApplies ? Math.min(credit, gross) : 0;
  return { gross: cents(gross), credit: cents(discount), commission: cents(gross - discount) };
}

const ME = '/assisted-sales';
const BACKOFFICE = '/backoffice/assisted-sales';

export const assistedSaleKeys = {
  terms: () => ['assisted-sales', 'terms'] as const,
  mine: () => ['assisted-sales', 'mine'] as const,
  backoffice: () => ['backoffice', 'assisted-sales'] as const,
  list: (status: AssistedSaleStatus | '', page: number) => ['backoffice', 'assisted-sales', 'list', status, page] as const,
  detail: (id: Uuid) => ['backoffice', 'assisted-sales', 'detail', id] as const,
};

export function useAssistedSaleTerms() {
  const client = useApiClient();
  return useQuery({ queryKey: assistedSaleKeys.terms(), queryFn: () => client.get<AssistedSaleTerms>(ME + '/terms') });
}

export function useMyAssistedSales(enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: assistedSaleKeys.mine(),
    queryFn: () => client.get<AssistedSale[]>(ME + '/mine'),
    enabled,
  });
}

/** La solicitud abierta (o la ultima) de un anuncio. */
export function saleForListing(sales: AssistedSale[] | undefined, listingId: Uuid): AssistedSale | undefined {
  if (!sales) return undefined;
  const mine = sales.filter((sale) => sale.listingId === listingId);
  return mine.find((sale) => sale.status === 'REQUESTED' || sale.status === 'ACTIVE') ?? mine[0];
}

export function useRequestAssistedSale() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (request: { listingId: Uuid; termsVersion: string; accepted: boolean }) =>
      client.post<AssistedSale>(ME, request),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: assistedSaleKeys.mine() }),
  });
}

export function useCancelMyAssistedSale() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, reason }: { id: Uuid; reason: string }) =>
      client.post<AssistedSale>(ME + '/' + seg(id) + '/cancel', { reason }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: assistedSaleKeys.mine() }),
  });
}

// ---------- Backoffice ----------

export function useAssistedSales(status: AssistedSaleStatus | '', page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: assistedSaleKeys.list(status, page),
    queryFn: () => client.get<Page<AssistedSale>>(BACKOFFICE, { status: status || undefined, page, size: 20 }),
  });
}

export function useAssistedSale(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: assistedSaleKeys.detail(id ?? ''),
    queryFn: () => client.get<AssistedSale>(BACKOFFICE + '/' + seg(id ?? '')),
    enabled: Boolean(id),
  });
}

function useBackofficeMutation<TVariables>(run: (variables: TVariables) => Promise<AssistedSale>) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: run,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: assistedSaleKeys.backoffice() }),
  });
}

export function useAcceptAssistedSale() {
  const client = useApiClient();
  return useBackofficeMutation((id: Uuid) => client.post<AssistedSale>(BACKOFFICE + '/' + seg(id) + '/accept'));
}

export interface AddAssistedSaleLead {
  name: string;
  phone: string;
  introducedOn: string;
  priorContact: boolean;
  note?: string | null;
}

export function useAddAssistedSaleLead() {
  const client = useApiClient();
  return useBackofficeMutation(({ id, lead }: { id: Uuid; lead: AddAssistedSaleLead }) =>
    client.post<AssistedSale>(BACKOFFICE + '/' + seg(id) + '/leads', lead),
  );
}

export interface CloseAssistedSale {
  finalPrice: number;
  currency: 'CRC' | 'USD';
  evidence: string;
  buyerLeadId: Uuid | null;
  closedOn: string | null;
  priorFilePaid: boolean;
}

export function useCloseAssistedSale() {
  const client = useApiClient();
  return useBackofficeMutation(({ id, closing }: { id: Uuid; closing: CloseAssistedSale }) =>
    client.post<AssistedSale>(BACKOFFICE + '/' + seg(id) + '/close', closing),
  );
}

export function useRetryAssistedSaleCharge() {
  const client = useApiClient();
  return useBackofficeMutation((id: Uuid) => client.post<AssistedSale>(BACKOFFICE + '/' + seg(id) + '/charge'));
}

export function useCancelAssistedSale() {
  const client = useApiClient();
  return useBackofficeMutation(({ id, reason }: { id: Uuid; reason: string }) =>
    client.post<AssistedSale>(BACKOFFICE + '/' + seg(id) + '/cancel', { reason }),
  );
}
