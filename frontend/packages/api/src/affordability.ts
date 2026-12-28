import { useQuery } from '@tanstack/react-query';
import { useApiClient } from './context';
import { toCurrency } from './financing';
import { monthlyPayment } from './partsFit';
import type { ComparisonOffer, ListingSummary, LoanCurrency, Uuid } from './types';

// «¿Qué carro me alcanza?» (add-que-carro-me-alcanza): del presupuesto (cuota, prima y plazo) al carro más caro que
// financia el mejor producto bancario, y los anuncios publicados hasta ese precio con su cuota estimada.

/** De dónde sale la cuota: la que escribió la persona, la capacidad de su perfil financiero o ninguna. */
export type AffordabilityBasis = 'PROFILE' | 'PAYMENT' | 'NONE';

export interface AffordabilityRequest {
  currency: LoanCurrency;
  downPayment: number;
  termMonths: number;
  /** Cuota que la persona puede pagar; null para usar la capacidad del perfil financiero (con sesión y perfil). */
  monthlyPayment: number | null;
}

/** Respuesta de POST /financing/affordability. Montos en `currency`; los del producto son null si ninguno financia. */
export interface Affordability {
  currency: LoanCurrency;
  downPayment: number;
  termMonths: number;
  basis: AffordabilityBasis;
  signedIn: boolean;
  hasProfile: boolean;
  /** Precio máximo: prima más el préstamo máximo del mejor producto. */
  maxPrice: number | null;
  loanAmount: number | null;
  /** Cuota tope: la escrita o la capacidad del perfil para el producto elegido. */
  maxMonthlyPayment: number | null;
  /** Cuota del préstamo máximo con el producto elegido. */
  monthlyPayment: number | null;
  /** Tasa inicial del producto elegido, la misma que usa el comparador para la primera cuota. */
  annualRate: number | null;
  productId: Uuid | null;
  bankName: string | null;
  productName: string | null;
  productCurrency: LoanCurrency | null;
  /** Colones por dólar de las conversiones (la referencia del comparador). */
  exchangeRate: number;
  productCount: number;
  /** Año modelo más antiguo que financia el producto elegido con este plazo (su antigüedad máxima); null sin límite. */
  minModelYear: number | null;
}

/**
 * Anuncios que muestra la fila bajo el resultado (del más barato al tope) y cuántos se piden; se piden de más por si
 * alguno llega sin precio público.
 */
export const AFFORDABLE_ROW_SIZE = 12;
export const AFFORDABLE_FETCH_SIZE = 24;

export const affordabilityKeys = {
  result: (request: AffordabilityRequest, signedIn: boolean) => ['financing', 'affordability', request, signedIn] as const,
};

// ---------- Lógica pura (probada con Vitest) ----------

/** Precio del anuncio en la moneda del presupuesto; null con «Precio a consultar» o sin precio. */
export function priceInCurrency(
  listing: Pick<ListingSummary, 'price' | 'currency'>,
  currency: LoanCurrency,
  colonesPerDollar: number,
): number | null {
  const price = listing.price as number | null | undefined;
  if (typeof price !== 'number' || !Number.isFinite(price) || price <= 0) return null;
  return toCurrency(price, listing.currency, currency, colonesPerDollar);
}

/**
 * Cuota estimada de un anuncio con la prima, el plazo y la tasa del resultado (sistema francés, la misma función
 * `monthlyPayment` del portal). 0 si la prima cubre el precio; null sin tasa o sin precio público.
 */
export function estimatedMonthlyPayment(
  listing: Pick<ListingSummary, 'price' | 'currency'>,
  result: Pick<Affordability, 'currency' | 'downPayment' | 'termMonths' | 'annualRate' | 'exchangeRate'>,
): number | null {
  if (result.annualRate === null) return null;
  const price = priceInCurrency(listing, result.currency, result.exchangeRate);
  if (price === null) return null;
  return monthlyPayment(price - result.downPayment, result.annualRate, result.termMonths);
}

/**
 * Anuncios de la fila: sin «Precio a consultar» y en el orden de la búsqueda (precio de menor a mayor, desde el más
 * barato hasta el tope). A lo sumo `size`. El precio justo se ve en el chip de cada tarjeta, no cambia el orden.
 */
export function affordableListings<T extends Pick<ListingSummary, 'price'>>(
  items: readonly T[],
  size: number = AFFORDABLE_ROW_SIZE,
): T[] {
  return items.filter((item) => typeof item.price === 'number' && item.price > 0).slice(0, size);
}

/**
 * ¿Algún producto financia un vehículo de `modelYear` por su antigüedad, con el plazo más corto de cada uno? La misma
 * regla del backend (LoanProduct.issues): la edad al terminar el préstamo, año actual menos año modelo más los años del
 * plazo redondeados hacia arriba, no pasa de la antigüedad máxima. Sin año o sin ofertas no se sabe y devuelve true,
 * para no bloquear nada por falta de datos.
 */
export function financeableByAge(
  offers: readonly Pick<ComparisonOffer, 'maxVehicleAgeYears' | 'minTermMonths'>[],
  modelYear: number | null,
  currentYear: number,
): boolean {
  if (modelYear === null || offers.length === 0) return true;
  return offers.some(
    (offer) =>
      offer.maxVehicleAgeYears === null ||
      currentYear - modelYear + Math.floor((offer.minTermMonths + 11) / 12) <= offer.maxVehicleAgeYears,
  );
}

/** La consulta se puede hacer: con cuota mayor que cero, o sin cuota solo con sesión (para usar el perfil). */
export function affordabilityRequestReady(request: AffordabilityRequest, signedIn: boolean): boolean {
  if (!Number.isFinite(request.downPayment) || request.downPayment < 0) return false;
  if (request.monthlyPayment === null) return signedIn;
  return Number.isFinite(request.monthlyPayment) && request.monthlyPayment > 0;
}

// ---------- Público ----------

/** «¿Qué carro me alcanza?»: público; con sesión y perfil financiero, sin cuota usa la capacidad del perfil. */
export function useAffordability(request: AffordabilityRequest | null, signedIn: boolean) {
  const client = useApiClient();
  return useQuery({
    queryKey: request ? affordabilityKeys.result(request, signedIn) : (['financing', 'affordability', 'none'] as const),
    queryFn: () => client.post<Affordability>('/financing/affordability', request),
    enabled: request !== null,
    placeholderData: (previous) => previous,
    retry: false,
  });
}
