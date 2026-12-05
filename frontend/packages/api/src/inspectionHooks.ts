import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import { DEFAULT_PAGE_SIZE } from './hooks';
import type {
  AddFindingRequest,
  AlertStatus,
  CaptureSession,
  CapturePhotoRequest,
  ChecklistItem,
  ChecklistItemUpdateRequest,
  CorrectReadingsRequest,
  CreateInspectionRequest,
  FindingStatus,
  Inspection,
  InspectionLevel,
  InspectionOptions,
  InspectionReport,
  InspectionReviewDetail,
  InspectionStatus,
  InspectionSummary,
  Page,
  Partner,
  PartnerAppointment,
  PartnerAvailability,
  PartnerDetail,
  PartnerProfileRequest,
  PartnerService,
  PartnerStatus,
  PartnerSummary,
  PhotoSlotCode,
  SaveChecklistRequest,
  Uuid,
} from './types';

// Hooks de F2 (design D9 de add-inspeccion-ia-certificacion): inspeccion, certificacion y aliados.

export const inspectionKeys = {
  options: (listingId: Uuid) => ['inspection-options', listingId] as const,
  mine: (listingId: Uuid | undefined, page: number) => ['me', 'inspections', listingId ?? 'all', page] as const,
  inspection: (id: Uuid) => ['inspection', id] as const,
  report: (id: Uuid) => ['inspection-report', id] as const,
  capture: (id: Uuid) => ['inspection-capture', id] as const,
  checklist: (country: string) => ['inspection-checklist', country] as const,
  partners: (province: string, service: string, page: number) => ['partners', province, service, page] as const,
  availability: (partnerId: Uuid, date: string) => ['partner-availability', partnerId, date] as const,
  myPartners: () => ['me', 'partners'] as const,
  portalAppointments: (date: string, page: number) => ['partner-portal', 'appointments', date, page] as const,
  reviewTray: (status: string, page: number) => ['backoffice', 'inspections', status, page] as const,
  review: (id: Uuid) => ['backoffice', 'inspection', id] as const,
  adminPartners: (status: string, page: number) => ['admin', 'partners', status, page] as const,
  adminPartner: (id: Uuid) => ['admin', 'partner', id] as const,
  adminChecklist: (country: string) => ['admin', 'checklist', country] as const,
};

const INSPECTION_POLL_MS = 15000;

// ---------- Vendedor ----------

export function useInspectionOptions(listingId: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: inspectionKeys.options(listingId ?? ''),
    queryFn: () => client.get<InspectionOptions>('/inspections/options', { listingId }),
    enabled: Boolean(listingId),
  });
}

export function useMyInspections(listingId: Uuid | undefined, page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: inspectionKeys.mine(listingId, page),
    queryFn: () =>
      client.get<Page<InspectionSummary>>('/inspections', { listingId, page, size: DEFAULT_PAGE_SIZE }),
    placeholderData: (previous) => previous,
  });
}

/** Se actualiza sola mientras la inspeccion esta en analisis o revision. */
export function useInspection(id: Uuid | null | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: inspectionKeys.inspection(id ?? ''),
    queryFn: () => client.get<Inspection>('/inspections/' + seg(id ?? '')),
    enabled: Boolean(id),
    refetchInterval: (query) => {
      const status = query.state.data?.status;
      return status === 'ANALYZING' || status === 'IN_REVIEW' ? INSPECTION_POLL_MS : false;
    },
  });
}

function useStoreInspection() {
  const queryClient = useQueryClient();
  return (inspection: Inspection | undefined) => {
    if (inspection && inspection.id) {
      queryClient.setQueryData(inspectionKeys.inspection(inspection.id), inspection);
      void queryClient.invalidateQueries({ queryKey: inspectionKeys.options(inspection.listingId) });
    }
    void queryClient.invalidateQueries({ queryKey: ['me', 'inspections'] });
  };
}

export function useCreateInspection() {
  const client = useApiClient();
  const store = useStoreInspection();
  return useMutation({
    mutationFn: (body: CreateInspectionRequest) => client.post<Inspection>('/inspections', body),
    onSuccess: store,
  });
}

// Cita de inspeccion con un aliado (modulo partner); no es la cita comprador-vendedor de appointments.ts.
export function useBookPartnerAppointment() {
  const client = useApiClient();
  const store = useStoreInspection();
  return useMutation({
    mutationFn: ({ inspectionId, partnerId, startsAt }: { inspectionId: Uuid; partnerId: Uuid; startsAt: string }) =>
      client.post<Inspection>('/inspections/' + seg(inspectionId) + '/appointment', { partnerId, startsAt }),
    onSuccess: store,
  });
}

export function useCancelPartnerAppointment() {
  const client = useApiClient();
  const store = useStoreInspection();
  return useMutation({
    mutationFn: (inspectionId: Uuid) => client.delete<Inspection>('/inspections/' + seg(inspectionId) + '/appointment'),
    onSuccess: store,
  });
}

export function useCancelInspection() {
  const client = useApiClient();
  const store = useStoreInspection();
  return useMutation({
    mutationFn: (inspectionId: Uuid) => client.post<Inspection>('/inspections/' + seg(inspectionId) + '/cancel'),
    onSuccess: store,
  });
}

// ---------- Publico ----------

export function useInspectionReport(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: inspectionKeys.report(id ?? ''),
    queryFn: () => client.get<InspectionReport>('/inspections/' + seg(id ?? '') + '/report'),
    enabled: Boolean(id),
    retry: false,
  });
}

/** Descarga el PDF del informe en el idioma activo. */
export function useDownloadReportPdf() {
  const client = useApiClient();
  return useMutation({
    mutationFn: ({ inspectionId, language }: { inspectionId: Uuid; language: string }) =>
      client.blob('/inspections/' + seg(inspectionId) + '/report.pdf', { language: language === 'en' ? 'en' : 'es' }),
  });
}

export function usePartners(province: string, service: PartnerService | '', page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: inspectionKeys.partners(province, service, page),
    queryFn: () =>
      client.get<Page<PartnerSummary>>('/partners', {
        province: province || undefined,
        service: service || undefined,
        page,
        size: DEFAULT_PAGE_SIZE,
      }),
    placeholderData: (previous) => previous,
  });
}

export function usePartnerAvailability(partnerId: Uuid | undefined, date: string) {
  const client = useApiClient();
  return useQuery({
    queryKey: inspectionKeys.availability(partnerId ?? '', date),
    queryFn: () => client.get<PartnerAvailability>('/partners/' + seg(partnerId ?? '') + '/availability', { date }),
    enabled: Boolean(partnerId) && Boolean(date),
  });
}

// ---------- Registro del aliado ----------

export function useMyPartners(enabled = true) {
  const client = useApiClient();
  return useQuery({
    queryKey: inspectionKeys.myPartners(),
    queryFn: () => client.get<Partner[]>('/partners/mine'),
    enabled,
  });
}

export function useRegisterPartner() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: PartnerProfileRequest) => client.post<Partner>('/partners', body),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: inspectionKeys.myPartners() }),
  });
}

// ---------- Operador del aliado ----------

export function usePortalAppointments(date: string, page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: inspectionKeys.portalAppointments(date, page),
    queryFn: () =>
      client.get<Page<PartnerAppointment>>('/partner-portal/appointments', { date, page, size: 50 }),
    placeholderData: (previous) => previous,
  });
}

export function useCaptureSession(inspectionId: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: inspectionKeys.capture(inspectionId ?? ''),
    queryFn: () => client.get<CaptureSession>('/inspections/' + seg(inspectionId ?? '') + '/capture'),
    enabled: Boolean(inspectionId),
  });
}

function useOperatorAction(action: 'check-in' | 'no-show' | 'capture-complete') {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (inspectionId: Uuid) => client.post<Inspection>('/inspections/' + seg(inspectionId) + '/' + action),
    onSuccess: (_data, inspectionId) => {
      void queryClient.invalidateQueries({ queryKey: inspectionKeys.capture(inspectionId) });
      void queryClient.invalidateQueries({ queryKey: ['partner-portal'] });
    },
  });
}

export function useCheckIn() {
  return useOperatorAction('check-in');
}

export function useMarkNoShow() {
  return useOperatorAction('no-show');
}

export function useCompleteCapture() {
  return useOperatorAction('capture-complete');
}

export function useCapturePhoto() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ inspectionId, slot, body }: { inspectionId: Uuid; slot: PhotoSlotCode; body: CapturePhotoRequest }) =>
      client.put<CaptureSession>('/inspections/' + seg(inspectionId) + '/captured-photos/' + seg(slot), body),
    onSuccess: (session, variables) => queryClient.setQueryData(inspectionKeys.capture(variables.inspectionId), session),
  });
}

export function useSaveChecklist() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ inspectionId, body }: { inspectionId: Uuid; body: SaveChecklistRequest }) =>
      client.put<CaptureSession>('/inspections/' + seg(inspectionId) + '/checklist', body),
    onSuccess: (session, variables) => queryClient.setQueryData(inspectionKeys.capture(variables.inspectionId), session),
  });
}

// ---------- Backoffice ----------

export function useInspectionTray(status: InspectionStatus, page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: inspectionKeys.reviewTray(status, page),
    queryFn: () =>
      client.get<Page<InspectionSummary>>('/backoffice/inspections', { status, page, size: DEFAULT_PAGE_SIZE }),
    placeholderData: (previous) => previous,
  });
}

export function useInspectionReview(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: inspectionKeys.review(id ?? ''),
    queryFn: () => client.get<InspectionReviewDetail>('/backoffice/inspections/' + seg(id ?? '')),
    enabled: Boolean(id),
    refetchOnWindowFocus: false,
  });
}

function useReviewMutation<V>(request: (variables: V) => Promise<InspectionReviewDetail>, idOf: (variables: V) => Uuid) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: request,
    onSuccess: (detail, variables) => queryClient.setQueryData(inspectionKeys.review(idOf(variables)), detail),
  });
}

export function useCorrectReadings() {
  const client = useApiClient();
  return useReviewMutation(
    ({ inspectionId, body }: { inspectionId: Uuid; body: CorrectReadingsRequest }) =>
      client.put<InspectionReviewDetail>('/backoffice/inspections/' + seg(inspectionId) + '/readings', body),
    (variables) => variables.inspectionId,
  );
}

export function useAddFinding() {
  const client = useApiClient();
  return useReviewMutation(
    ({ inspectionId, body }: { inspectionId: Uuid; body: AddFindingRequest }) =>
      client.post<InspectionReviewDetail>('/backoffice/inspections/' + seg(inspectionId) + '/findings', body),
    (variables) => variables.inspectionId,
  );
}

export function useReviewFinding() {
  const client = useApiClient();
  return useReviewMutation(
    ({ inspectionId, findingId, status }: { inspectionId: Uuid; findingId: Uuid; status: FindingStatus }) =>
      client.put<InspectionReviewDetail>(
        '/backoffice/inspections/' + seg(inspectionId) + '/findings/' + seg(findingId),
        { status },
      ),
    (variables) => variables.inspectionId,
  );
}

export function useResolveAlert() {
  const client = useApiClient();
  return useReviewMutation(
    ({ inspectionId, alertId, status, note }: { inspectionId: Uuid; alertId: Uuid; status: AlertStatus; note?: string }) =>
      client.put<InspectionReviewDetail>(
        '/backoffice/inspections/' + seg(inspectionId) + '/alerts/' + seg(alertId),
        { status, note },
      ),
    (variables) => variables.inspectionId,
  );
}

function useDecision<V extends { inspectionId: Uuid }>(request: (variables: V) => Promise<Inspection>) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: request,
    onSuccess: (_inspection, variables) => {
      void queryClient.invalidateQueries({ queryKey: inspectionKeys.review(variables.inspectionId) });
      void queryClient.invalidateQueries({ queryKey: ['backoffice', 'inspections'] });
    },
  });
}

export function useApproveInspection() {
  const client = useApiClient();
  return useDecision(({ inspectionId, level, notes }: { inspectionId: Uuid; level: InspectionLevel; notes?: string }) =>
    client.post<Inspection>('/backoffice/inspections/' + seg(inspectionId) + '/approve', { level, notes }),
  );
}

export function useRejectInspection() {
  const client = useApiClient();
  return useDecision(({ inspectionId, reason }: { inspectionId: Uuid; reason: string }) =>
    client.post<Inspection>('/backoffice/inspections/' + seg(inspectionId) + '/reject', { reason }),
  );
}

export function useReanalyzeInspection() {
  const client = useApiClient();
  return useDecision(({ inspectionId }: { inspectionId: Uuid }) =>
    client.post<Inspection>('/backoffice/inspections/' + seg(inspectionId) + '/reanalyze'),
  );
}

export function useRevokeCertification() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (variables: { certificationId: Uuid; inspectionId: Uuid; reason: string }) =>
      client.post<unknown>('/backoffice/certifications/' + seg(variables.certificationId) + '/revoke', {
        reason: variables.reason,
      }),
    onSuccess: (_data, variables) =>
      queryClient.invalidateQueries({ queryKey: inspectionKeys.review(variables.inspectionId) }),
  });
}

// ---------- Administracion de aliados y lista mecanica (ADMIN) ----------

export function useAdminPartners(status: PartnerStatus, page = 0) {
  const client = useApiClient();
  return useQuery({
    queryKey: inspectionKeys.adminPartners(status, page),
    queryFn: () => client.get<Page<Partner>>('/admin/partners', { status, page, size: DEFAULT_PAGE_SIZE }),
    placeholderData: (previous) => previous,
  });
}

export function useAdminPartner(id: Uuid | undefined) {
  const client = useApiClient();
  return useQuery({
    queryKey: inspectionKeys.adminPartner(id ?? ''),
    queryFn: () => client.get<PartnerDetail>('/admin/partners/' + seg(id ?? '')),
    enabled: Boolean(id),
  });
}

function usePartnerMutation<V extends { partnerId: Uuid }>(request: (variables: V) => Promise<PartnerDetail>) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: request,
    onSuccess: (detail, variables) => {
      queryClient.setQueryData(inspectionKeys.adminPartner(variables.partnerId), detail);
      void queryClient.invalidateQueries({ queryKey: ['admin', 'partners'] });
    },
  });
}

export function useApprovePartner() {
  const client = useApiClient();
  return usePartnerMutation(
    ({ partnerId, documentsVerified, protocolTrained }: { partnerId: Uuid; documentsVerified: boolean; protocolTrained: boolean }) =>
      client.post<PartnerDetail>('/admin/partners/' + seg(partnerId) + '/approve', { documentsVerified, protocolTrained }),
  );
}

export function useSuspendPartner() {
  const client = useApiClient();
  return usePartnerMutation(({ partnerId, reason }: { partnerId: Uuid; reason: string }) =>
    client.post<PartnerDetail>('/admin/partners/' + seg(partnerId) + '/suspend', { reason }),
  );
}

export function useReactivatePartner() {
  const client = useApiClient();
  return usePartnerMutation(({ partnerId }: { partnerId: Uuid }) =>
    client.post<PartnerDetail>('/admin/partners/' + seg(partnerId) + '/reactivate'),
  );
}

export function useAddOperator() {
  const client = useApiClient();
  return usePartnerMutation(({ partnerId, userId }: { partnerId: Uuid; userId: Uuid }) =>
    client.post<PartnerDetail>('/admin/partners/' + seg(partnerId) + '/operators', { userId }),
  );
}

export function useRemoveOperator() {
  const client = useApiClient();
  return usePartnerMutation(({ partnerId, userId }: { partnerId: Uuid; userId: Uuid }) =>
    client.delete<PartnerDetail>('/admin/partners/' + seg(partnerId) + '/operators/' + seg(userId)),
  );
}

export function useAdminChecklist(country: string) {
  const client = useApiClient();
  return useQuery({
    queryKey: inspectionKeys.adminChecklist(country),
    queryFn: () => client.get<ChecklistItem[]>('/admin/inspection-checklist/' + seg(country)),
    enabled: Boolean(country),
  });
}

export function useUpdateChecklistItem() {
  const client = useApiClient();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ country, code, body }: { country: string; code: string; body: ChecklistItemUpdateRequest }) =>
      client.put<ChecklistItem>('/admin/inspection-checklist/' + seg(country) + '/' + seg(code), body),
    onSuccess: (_data, variables) =>
      queryClient.invalidateQueries({ queryKey: inspectionKeys.adminChecklist(variables.country) }),
  });
}
