import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import { DEFAULT_PAGE_SIZE } from './hooks';
import type { GarageInsuranceStatus, GarageReportKind, ManualCoverageVehicle, Page, Uuid } from './types';

// «Mi Garaje» (add-mi-garaje): el propietario registra su carro sin publicarlo, guarda sus informes fechados, declara el
// vencimiento del seguro y, con su permiso, recibe un aviso antes de renovar. Una poliza solo se muestra «vigente» si el
// backoffice verifico numero, fechas y documento; lo declarado se muestra como «declarado por usted».

export interface GarageInsurance {
  expiresOn: string;
  insurer: string | null;
  status: GarageInsuranceStatus;
  /** Solo true con una poliza VERIFIED que no ha vencido. */
  current: boolean;
  daysLeft: number;
  policyNumber: string | null;
  startsOn: string | null;
  verifiedAt: string | null;
  reminderOn: string;
  reminderSentAt: string | null;
}

export interface GarageReport {
  id: Uuid;
  kind: GarageReportKind;
  sourceId: Uuid;
  code: string | null;
  /** Nivel de certificacion de una inspeccion (NOT_CERTIFIED, AI_INSPECTED...). */
  level: string | null;
  reportDate: string;
  savedBy: 'AUTO' | 'USER';
  /** Ruta del portal del informe. */
  link: string;
}

export interface GarageCar {
  id: Uuid;
  plate: string;
  makeCode: string | null;
  modelCode: string | null;
  brand: string | null;
  model: string | null;
  modelYear: number | null;
  nickname: string | null;
  mileage: number | null;
  insurance: GarageInsurance | null;
  reports: GarageReport[];
  createdAt: string;
  /** add-marketplace-accesorios: medida canónica de la llanta (225/55R18) o null. */
  tireSize?: string | null;
}

export interface GarageConsent {
  granted: boolean;
  textVersion: string | null;
  acceptedAt: string | null;
  withdrawnAt: string | null;
  currentVersion: string;
}

export interface Garage {
  cars: GarageCar[];
  consent: GarageConsent;
  maxCars: number;
  reminderDaysBefore: number;
}

export interface SaveGarageCarRequest {
  plate: string;
  makeCode?: string | null;
  modelCode?: string | null;
  brand?: string | null;
  model?: string | null;
  modelYear: number | null;
  nickname?: string | null;
  mileage?: number | null;
  /** add-marketplace-accesorios: sin medida (null) la borra. */
  tireSize?: string | null;
}

export interface SaveGarageInsuranceRequest {
  expiresOn: string;
  insurer?: string | null;
}

export interface GarageSummary {
  cars: number;
  owners: number;
  withInsurance: number;
  verifiedInsurance: number;
  withReminderConsent: number;
  remindersSent: number;
  whatsappSent: number;
  brokerContacts: number;
}

export interface BackofficeGarageCar {
  id: Uuid;
  plate: string;
  brand: string | null;
  model: string | null;
  modelYear: number | null;
  nickname: string | null;
  ownerName: string | null;
  insurance: GarageInsurance | null;
  reminderConsent: boolean;
  reports: number;
  remindersSent: number;
  createdAt: string;
}

export const GARAGE_FILTERS = ['ALL', 'WITH_INSURANCE', 'DECLARED', 'VERIFIED'] as const;
export type GarageFilter = (typeof GARAGE_FILTERS)[number];

export interface VerifyGarageInsuranceRequest {
  policyNumber: string;
  startsOn: string;
  expiresOn: string;
  insurer?: string | null;
  documentReviewed: boolean;
}

// ---------- Reglas puras ----------

const MAX_PLATE = 12;

/** Misma regla que la orden de verificacion: mayusculas, letras, numeros y guiones, hasta 12. */
export function normalizeGaragePlate(value: string): string {
  return value.toUpperCase().replace(/[^A-Z0-9-]/g, '').slice(0, MAX_PLATE);
}

/** De 3 a 12 caracteres con al menos un numero. */
export function isGaragePlate(value: string): boolean {
  const plate = normalizeGaragePlate(value);
  return plate.length >= 3 && /[0-9]/.test(plate);
}

/** Estado que ve el propietario: nunca «vigente» con una fecha solo declarada. */
export type GarageInsuranceState = 'NONE' | 'DECLARED' | 'DUE_SOON' | 'VERIFIED' | 'EXPIRED';

export function garageInsuranceState(insurance: GarageInsurance | null, dueSoonDays = 30): GarageInsuranceState {
  if (!insurance) return 'NONE';
  if (insurance.daysLeft < 0) return 'EXPIRED';
  if (insurance.status === 'VERIFIED' && insurance.current) return 'VERIFIED';
  if (insurance.daysLeft <= dueSoonDays) return 'DUE_SOON';
  return 'DECLARED';
}

/** Nombre del carro: el apodo o marca, modelo y anio. */
export function garageCarTitle(car: Pick<GarageCar, 'nickname' | 'brand' | 'model' | 'modelYear' | 'plate'>): string {
  if (car.nickname) return car.nickname;
  const name = [car.brand, car.model, car.modelYear].filter((part) => part !== null && part !== '').join(' ');
  return name || car.plate;
}

/** «Verificar este carro»: /verificar con la placa prellenada. */
export function garageVerifyHref(plate: string): string {
  return '/verificar?placa=' + encodeURIComponent(normalizeGaragePlate(plate));
}

/** «Publicarlo»: «Vender mi carro» con la placa prellenada. */
export function garageSellHref(plate: string): string {
  return '/sell?placa=' + encodeURIComponent(normalizeGaragePlate(plate));
}

/** Carro de la solicitud a la corredora (origen MI_GARAJE): lo que el propietario registro. */
export function garageCoverageVehicle(car: GarageCar): ManualCoverageVehicle {
  return { plate: car.plate, brand: car.brand, model: car.model, year: car.modelYear };
}

/** Solo rutas internas del portal (el backend las arma; se valida igual). */
export function safeGarageReportLink(link: string | null | undefined): string | null {
  if (!link || !link.startsWith('/') || link.startsWith('//')) return null;
  return /^\/(mis-verificaciones\/[0-9a-f-]{36}\/informe|inspections\/[0-9a-f-]{36}\/report)$/.test(link) ? link : null;
}

/** Ordenes de verificacion ya guardadas en el garaje (para «Guardado en Mi Garaje»). */
export function savedVerificationIds(garage: Garage | undefined): Set<Uuid> {
  const ids = new Set<Uuid>();
  garage?.cars.forEach((car) =>
    car.reports.forEach((report) => {
      if (report.kind === 'VERIFICATION') ids.add(report.sourceId);
    }),
  );
  return ids;
}

/** Fecha local AAAA-MM-DD sumando dias (para la fecha minima del formulario). */
export function isoDatePlusDays(days: number, from = new Date()): string {
  const date = new Date(from.getFullYear(), from.getMonth(), from.getDate() + days);
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return date.getFullYear() + '-' + month + '-' + day;
}

// ---------- Hooks del propietario ----------

const ME = '/me/garage';

export const garageKeys = {
  mine: () => ['garage', 'mine'] as const,
  summary: () => ['backoffice', 'garage', 'summary'] as const,
  cars: (filter: GarageFilter, page: number) => ['backoffice', 'garage', 'cars', filter, page] as const,
};

export function useMyGarage(enabled = true) {
  const client = useApiClient();
  return useQuery({ queryKey: garageKeys.mine(), queryFn: () => client.get<Garage>(ME), enabled });
}

function useGarageMutation<A, R>(fn: (args: A) => Promise<R>) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: fn,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['garage'] }),
  });
}

export function useCreateGarageCar() {
  const client = useApiClient();
  return useGarageMutation((body: SaveGarageCarRequest) => client.post<GarageCar>(ME + '/cars', body));
}

export function useUpdateGarageCar() {
  const client = useApiClient();
  return useGarageMutation(({ id, body }: { id: Uuid; body: SaveGarageCarRequest }) =>
    client.put<GarageCar>(ME + '/cars/' + seg(id), body),
  );
}

export function useDeleteGarageCar() {
  const client = useApiClient();
  return useGarageMutation((id: Uuid) => client.delete<void>(ME + '/cars/' + seg(id)));
}

export function useDeleteGarage() {
  const client = useApiClient();
  return useGarageMutation(() => client.delete<void>(ME));
}

export function useSaveGarageInsurance() {
  const client = useApiClient();
  return useGarageMutation(({ id, body }: { id: Uuid; body: SaveGarageInsuranceRequest }) =>
    client.put<GarageCar>(ME + '/cars/' + seg(id) + '/insurance', body),
  );
}

export function useClearGarageInsurance() {
  const client = useApiClient();
  return useGarageMutation((id: Uuid) => client.delete<GarageCar>(ME + '/cars/' + seg(id) + '/insurance'));
}

export function useRemoveGarageReport() {
  const client = useApiClient();
  return useGarageMutation(({ carId, reportId }: { carId: Uuid; reportId: Uuid }) =>
    client.delete<GarageCar>(ME + '/cars/' + seg(carId) + '/reports/' + seg(reportId)),
  );
}

/** «Guardar en Mi Garaje» desde «Mis verificaciones». */
export function useSaveVerificationToGarage() {
  const client = useApiClient();
  return useGarageMutation((orderId: Uuid) => client.post<GarageCar>(ME + '/verifications/' + seg(orderId)));
}

export function useChangeGarageConsent() {
  const client = useApiClient();
  return useGarageMutation((body: { granted: boolean; textVersion: string | null }) =>
    client.put<GarageConsent>(ME + '/reminder-consent', body),
  );
}

// ---------- Backoffice ----------

const BO = '/backoffice/garage';

export function useGarageSummary() {
  const client = useApiClient();
  return useQuery({ queryKey: garageKeys.summary(), queryFn: () => client.get<GarageSummary>(BO + '/summary') });
}

export function useBackofficeGarageCars(filter: GarageFilter, page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: garageKeys.cars(filter, page),
    queryFn: () =>
      client.get<Page<BackofficeGarageCar>>(BO + '/cars', { filter, page, size: DEFAULT_PAGE_SIZE }),
    placeholderData: (previous) => previous,
  });
}

export function useVerifyGarageInsurance() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, body }: { id: Uuid; body: VerifyGarageInsuranceRequest }) =>
      client.post<BackofficeGarageCar>(BO + '/cars/' + seg(id) + '/insurance/verify', body),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['backoffice', 'garage'] }),
  });
}
