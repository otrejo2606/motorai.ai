import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import { DEFAULT_PAGE_SIZE } from './hooks';
import { inspectionKeys } from './inspectionHooks';
import type { CaptureSession, IsoDateTime, MatchResult, Page, Uuid } from './types';

// Lectura OBD (add-lectura-obd): catalogo de codigos de falla por marca, importacion del reporte de cualquier escaner
// (archivo, texto pegado o foto) con vista previa que el taller confirma, e informe OBD impreso.

export const OBD_PROTOCOLS = ['OBD_II', 'OBD_I'] as const;
export type ObdProtocol = (typeof OBD_PROTOCOLS)[number];

/** Estado del codigo; UNKNOWN cuenta como activo para el semaforo y el taller lo puede corregir. */
export const OBD_CODE_STATUSES = ['ACTIVE', 'PERMANENT', 'PENDING', 'HISTORY', 'UNKNOWN'] as const;
export type ObdCodeStatus = (typeof OBD_CODE_STATUSES)[number];

export const DTC_SEVERITIES = ['CRITICAL', 'HIGH', 'MEDIUM', 'LOW', 'INFO'] as const;
export type DtcSeverity = (typeof DTC_SEVERITIES)[number];

export const DTC_SYSTEMS = ['POWERTRAIN', 'CHASSIS', 'BODY', 'NETWORK'] as const;
export type DtcSystem = (typeof DTC_SYSTEMS)[number];

/** De donde salio el codigo: escrito a mano, leido por las reglas de Motoria o leido con IA. */
export const OBD_CODE_ORIGINS = ['MANUAL', 'RULES', 'AI'] as const;
export type ObdCodeOrigin = (typeof OBD_CODE_ORIGINS)[number];

/** Archivos del reporte del escaner: texto, PDF o foto (cualquier escaner). */
export const OBD_REPORT_ACCEPT = '.csv,.txt,.pdf,.jpg,.jpeg,.png,.webp,.heic,text/csv,text/plain,application/pdf,image/*';
export const OBD_REPORT_MAX_BYTES = 5 * 1024 * 1024;
/** Codigos OBD-II (letra, digito 0-3 y tres hexadecimales) u OBD-I (2 a 4 digitos). */
export const DTC_CODE_PATTERN = /^(?:[PBCU][0-3][0-9A-F]{3}|[0-9]{2,4})$/;
export const DTC_IMPORT_CHUNK = 1000;

export interface ObdCodeView {
  code: string;
  protocol?: ObdProtocol;
  /** Descripcion del catalogo de Motoria; null si el catalogo no tiene el codigo. */
  description: string | null;
  /** Texto propio del escaner o del taller, tal cual. */
  scannerDescription?: string | null;
  status?: ObdCodeStatus;
  faultByte?: string | null;
  severity?: DtcSeverity | null;
  system?: DtcSystem | null;
  catalogSource?: string | null;
  catalogued?: boolean;
  manufacturerSpecific?: boolean;
  origin?: ObdCodeOrigin;
  critical?: boolean;
}

export interface ObdReportSummary {
  id: Uuid;
  fileName: string | null;
  contentType: string;
  sizeBytes: number;
  protocol: ObdProtocol;
  detectedVin: string | null;
  detectedKm: number | null;
  codeCount: number;
  noCodes: boolean;
  aiUsed: boolean;
  uploadedAt: IsoDateTime;
}

export interface ObdReportInput {
  fileName?: string;
  /** Archivo en base64 (sin el prefijo data:). */
  contentBase64?: string;
  text?: string;
  protocol?: ObdProtocol;
}

export interface ObdPreviewCode {
  code: string;
  origin: ObdCodeOrigin;
  faultByte: string | null;
  status: ObdCodeStatus;
  scannerDescription: string | null;
  description: string | null;
  severity: DtcSeverity;
  system: DtcSystem | null;
  source: string | null;
  catalogued: boolean;
  manufacturerSpecific: boolean;
  severityRule: string | null;
  critical: boolean;
}

export interface ObdPreview {
  fileName: string | null;
  contentType: string;
  sizeBytes: number;
  protocol: ObdProtocol;
  suggestedProtocol: ObdProtocol;
  makeCode: string | null;
  modelYear: number | null;
  codes: ObdPreviewCode[];
  noCodes: boolean;
  detectedVin: string | null;
  expectedVin: string | null;
  vinMatch: MatchResult | null;
  detectedKm: number | null;
  expectedKm: number | null;
  kmMatch: MatchResult | null;
  aiUsed: boolean;
  aiError: string | null;
}

export interface ObdImportLine {
  code: string;
  status: ObdCodeStatus;
  faultByte?: string | null;
  scannerDescription?: string | null;
  origin: ObdCodeOrigin;
}

export interface ConfirmObdReportRequest {
  report: ObdReportInput;
  codes: ObdImportLine[];
  noCodes: boolean;
}

export interface ObdReportFile {
  url: string;
  expiresAt: IsoDateTime;
  fileName: string | null;
  contentType: string;
}

// ---------- Logica pura ----------

/** Cuenta como activo para el semaforo: activo, permanente o sin dato del estado. */
export function obdCountsAsActive(status: ObdCodeStatus | undefined): boolean {
  return status === undefined || status === 'ACTIVE' || status === 'PERMANENT' || status === 'UNKNOWN';
}

/**
 * Tono de un codigo: rojo si es critico (suspende el sello), ambar si es una observacion (activo de gravedad alta,
 * media o baja) e informativo si esta pendiente, en historial o es de gravedad informativa.
 */
export function obdCodeTone(code: Pick<ObdCodeView, 'critical' | 'status' | 'severity'>): 'critical' | 'observation' | 'info' {
  if (code.critical) return 'critical';
  if (!obdCountsAsActive(code.status) || code.severity === 'INFO') return 'info';
  return 'observation';
}

/** Normaliza un codigo escrito a mano: mayusculas, sin espacios ni guiones. */
export function normalizeDtcCode(value: string): string {
  return value.trim().toUpperCase().replace(/[\s-]/g, '');
}

/** Lineas a confirmar: un codigo una sola vez (gana el primero), con el estado que el taller dejo. */
export function obdImportLines(codes: Pick<ObdPreviewCode, 'code' | 'status' | 'faultByte' | 'scannerDescription' | 'origin'>[]): ObdImportLine[] {
  const seen = new Set<string>();
  const lines: ObdImportLine[] = [];
  for (const code of codes) {
    if (seen.has(code.code)) continue;
    seen.add(code.code);
    lines.push({
      code: code.code,
      status: code.status,
      faultByte: code.faultByte ?? undefined,
      scannerDescription: code.scannerDescription ?? undefined,
      origin: code.origin,
    });
  }
  return lines;
}

/** Contenido base64 de un data URL (lo que devuelve FileReader.readAsDataURL). */
export function base64OfDataUrl(dataUrl: string): string {
  const comma = dataUrl.indexOf(',');
  return comma >= 0 ? dataUrl.slice(comma + 1) : dataUrl;
}

/** Lee un archivo como base64 en el navegador. */
export function readFileBase64(file: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(base64OfDataUrl(String(reader.result)));
    reader.onerror = () => reject(reader.error);
    reader.readAsDataURL(file);
  });
}

// ---------- Taller ----------

export function usePreviewObdReport() {
  const client = useApiClient();
  return useMutation({
    mutationFn: ({ inspectionId, body }: { inspectionId: Uuid; body: ObdReportInput }) =>
      client.post<ObdPreview>('/inspections/' + seg(inspectionId) + '/obd-report/preview', body),
  });
}

export function useConfirmObdReport() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ inspectionId, body }: { inspectionId: Uuid; body: ConfirmObdReportRequest }) =>
      client.post<CaptureSession>('/inspections/' + seg(inspectionId) + '/obd-report', body),
    onSuccess: (session, variables) => queryClient.setQueryData(inspectionKeys.capture(variables.inspectionId), session),
  });
}

// ---------- Informe impreso y archivo original ----------

/** Descarga el informe OBD en PDF en el idioma activo (mismo acceso que el informe de la inspeccion). */
export function useDownloadObdReportPdf() {
  const client = useApiClient();
  return useMutation({
    mutationFn: ({ inspectionId, language }: { inspectionId: Uuid; language: string }) =>
      client.blob('/inspections/' + seg(inspectionId) + '/obd-report.pdf', { language: language === 'en' ? 'en' : 'es' }),
  });
}

/** Enlace temporal al reporte original del escaner (evidencia privada, solo backoffice). */
export function useObdReportFile() {
  const client = useApiClient();
  return useMutation({
    mutationFn: (inspectionId: Uuid) =>
      client.get<ObdReportFile>('/backoffice/inspections/' + seg(inspectionId) + '/obd-report/file'),
  });
}

// ---------- Catalogo de codigos (backoffice) ----------

export interface DtcCodeView {
  id: Uuid;
  protocol: ObdProtocol;
  makeCode: string | null;
  makeName: string | null;
  yearFrom: number | null;
  yearTo: number | null;
  code: string;
  system: DtcSystem | null;
  description: string;
  severity: DtcSeverity | null;
  source: string;
  active: boolean;
  updatedAt: IsoDateTime | null;
  updatedBy: string | null;
}

export interface DtcRow {
  protocol: ObdProtocol;
  make?: string;
  yearFrom?: number;
  yearTo?: number;
  code: string;
  system?: string;
  description: string;
  severity?: string;
  source: string;
}

export interface DtcSearch {
  q?: string;
  /** Codigo de marca del catalogo; '-' para solo los genericos. */
  make?: string;
  protocol?: ObdProtocol | '';
  source?: string;
  active?: boolean;
  page?: number;
}

export const dtcKeys = {
  search: (search: DtcSearch) => ['admin', 'dtc-codes', search] as const,
  sources: () => ['admin', 'dtc-codes', 'sources'] as const,
};

export function useDtcCodes(search: DtcSearch) {
  const client = useApiClient();
  return useQuery({
    queryKey: dtcKeys.search(search),
    queryFn: () =>
      client.get<Page<DtcCodeView>>('/admin/catalog/dtc-codes', {
        q: search.q || undefined,
        make: search.make || undefined,
        protocol: search.protocol || undefined,
        source: search.source || undefined,
        active: search.active,
        page: search.page ?? 0,
        size: DEFAULT_PAGE_SIZE,
      }),
    placeholderData: (previous) => previous,
  });
}

export function useDtcSources() {
  const client = useApiClient();
  return useQuery({ queryKey: dtcKeys.sources(), queryFn: () => client.get<string[]>('/admin/catalog/dtc-codes/sources') });
}

export function useImportDtcCodes() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: { rows: DtcRow[]; replaceSource?: string }) =>
      client.post<{ created: number; updated: number; deactivated: number }>('/admin/catalog/dtc-codes/import', body),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['admin', 'dtc-codes'] }),
  });
}

export function useUpdateDtcCode() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, body }: { id: Uuid; body: { description: string; severity?: string | null; active: boolean } }) =>
      client.put<DtcCodeView>('/admin/catalog/dtc-codes/' + seg(id), body),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['admin', 'dtc-codes'] }),
  });
}
