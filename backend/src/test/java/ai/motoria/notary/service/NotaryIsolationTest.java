package ai.motoria.notary.service;

import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.VehicleFiscalValuePort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.notary.domain.CheckKind;
import ai.motoria.notary.domain.CheckStatus;
import ai.motoria.notary.domain.CaseDocumentType;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.domain.TransferStatus;
import ai.motoria.notary.dto.NotaryCaseDtos.CheckRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.DocumentRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.DraftRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.RegistryRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.ScheduleRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.SignRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.TermsRequest;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.repository.CaseEventRepository;
import ai.motoria.notary.repository.DraftChangeRequestRepository;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import ai.motoria.notary.repository.TransferRequestRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * A notary never sees nor touches the file of another notary (add-tramite-notarial-externo, review of
 * add-modulo-notarios D10): notary B, approved and in force, calls every operation behind {@code /notary/cases} and
 * {@code /notary/transfers} with the id of a file of notary A. Each one answers the 404 of a missing file, before any
 * collaborator is reached; the lists are asked to the repository only with the caller's own id. The same for a file
 * born from a listing and for an external one.
 */
class NotaryIsolationTest {

    private static final Instant NOW = Instant.now();

    private final UUID notaryA = UUID.randomUUID();
    private final UUID notaryB = UUID.randomUUID();

    private final TransferRequestRepository transferRepository = mock(TransferRequestRepository.class);
    private final NotaryApplicationRepository applications = mock(NotaryApplicationRepository.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final CaseViews views = mock(CaseViews.class);
    private final TransferViews transferViews = mock(TransferViews.class);
    private final CaseEventLog eventLog = mock(CaseEventLog.class);
    private final CaseNotifier notifier = mock(CaseNotifier.class);
    private final CaseChecksService checksService = mock(CaseChecksService.class);
    private final CaseDocumentService documentService = mock(CaseDocumentService.class);
    private final CaseFeesService feesService = mock(CaseFeesService.class);
    private final DraftService draftService = mock(DraftService.class);
    private final DraftChangeRequestRepository changeRequests = mock(DraftChangeRequestRepository.class);
    private final CaseEventRepository events = mock(CaseEventRepository.class);
    private final VehicleFiscalValuePort fiscalPort = mock(VehicleFiscalValuePort.class);

    private NotaryCaseService caseService;
    private NotaryTransferService transferService;
    private TransferRequest listingFile;
    private TransferRequest externalFile;

    @BeforeEach
    void setUp() {
        NotarySettings settings = mock(NotarySettings.class);
        when(settings.today()).thenReturn(LocalDate.of(2026, 12, 1));
        when(settings.transferConsentVersion()).thenReturn("2026-12");

        CaseAccess access = new CaseAccess();
        access.transferRepository = transferRepository;
        access.currentUser = currentUser;
        access.applications = applications;
        access.settings = settings;
        NotaryApplication inForce = mock(NotaryApplication.class);
        when(inForce.inGoodStanding(any())).thenReturn(true);
        when(applications.findByUser(notaryA)).thenReturn(Optional.of(inForce));
        when(applications.findByUser(notaryB)).thenReturn(Optional.of(inForce));

        caseService = new NotaryCaseService();
        caseService.access = access;
        caseService.views = views;
        caseService.eventLog = eventLog;
        caseService.notifier = notifier;
        caseService.checksService = checksService;
        caseService.documentService = documentService;
        caseService.feesService = feesService;
        caseService.draftService = draftService;
        caseService.changeRequestRepository = changeRequests;
        caseService.eventRepository = events;
        caseService.transferRepository = transferRepository;
        caseService.settings = settings;
        caseService.caseSettings = NotaryCaseSettings.defaults();
        caseService.vehicleFiscalValuePort = fiscalPort;

        transferService = new NotaryTransferService();
        transferService.transferRepository = transferRepository;
        transferService.views = transferViews;
        transferService.settings = settings;
        transferService.currentUser = currentUser;
        transferService.access = access;

        listingFile = TransferRequest.request(new TransferRequest.Sale("CR", UUID.randomUUID(), UUID.randomUUID(),
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), TransferCostPayer.BUYER,
                        new BigDecimal("18500000"), "CRC"), TransferParty.BUYER, "buyer", NOW);
        listingFile.assignNotary(UUID.randomUUID(), notaryA, "operator", NOW);
        externalFile = TransferRequest.external(new TransferRequest.ExternalVehicle("DEM471", "Toyota", "Corolla",
                        2018), "CR", new BigDecimal("9800000"), "CRC", TransferCostPayer.BUYER, UUID.randomUUID(),
                notaryA, NOW);
        when(transferRepository.findByIdOptional(listingFile.getId())).thenReturn(Optional.of(listingFile));
        when(transferRepository.findByIdOptional(externalFile.getId())).thenReturn(Optional.of(externalFile));
        when(currentUser.id()).thenReturn(notaryB);
    }

    /** Every operation of NotaryCaseResource and NotaryTransferResource that takes the id of a file. */
    private Map<String, Executable> operations(UUID id) {
        UUID other = UUID.randomUUID();
        Map<String, Executable> calls = new LinkedHashMap<>();
        calls.put("GET /notary/cases/{id}", () -> caseService.get(id));
        calls.put("PUT terms", () -> caseService.updateTerms(id, new TermsRequest(new BigDecimal("1000000"), null,
                null, null, null)));
        calls.put("POST checks", () -> caseService.check(id, CheckKind.LIENS, new CheckRequest(CheckStatus.OK, "ok",
                null)));
        calls.put("POST documents", () -> caseService.uploadDocument(id, new DocumentRequest(
                CaseDocumentType.REGISTRY_CERTIFICATE, "NOTARY", other)));
        calls.put("POST documents/review", () -> caseService.reviewDocument(id, other, true, null));
        calls.put("GET documents/url", () -> caseService.documentUrl(id, other));
        calls.put("POST drafts/generate", () -> caseService.generate(id, other));
        calls.put("POST drafts", () -> caseService.saveDraft(id, new DraftRequest("PRIMERO: texto", null, null)));
        calls.put("POST drafts/send", () -> caseService.sendDraft(id, 1));
        calls.put("GET drafts/diff", () -> caseService.diff(id, 1, 2));
        calls.put("GET drafts/pdf", () -> caseService.draftPdf(id, 1));
        calls.put("POST change-requests/resolve", () -> caseService.resolveChange(id, other, "Listo"));
        calls.put("POST fees/offline", () -> caseService.recordOfflinePayment(id, "SINPE 123"));
        calls.put("PUT invoice", () -> caseService.recordInvoice(id, "FE-1"));
        calls.put("POST signing", () -> caseService.schedule(id, new ScheduleRequest(NOW.plusSeconds(86_400),
                "Oficina")));
        calls.put("POST signing/digital", () -> caseService.requestDigitalSignature(id));
        calls.put("POST deed", () -> caseService.sign(id, new SignRequest("123", "Tomo 1", LocalDate.of(2026, 12, 1))));
        calls.put("POST registry", () -> caseService.registry(id, new RegistryRequest("PRESENT", "2026-1",
                LocalDate.of(2026, 12, 2), null)));
        calls.put("GET events", () -> caseService.events(id));
        calls.put("GET /notary/transfers/{id}", () -> transferService.get(id));
        calls.put("POST /notary/transfers/{id}/status", () -> transferService.advance(id,
                TransferStatus.DOCUMENTS_PENDING, null, "nota"));
        return calls;
    }

    @Test
    void notaryBGetsNotFoundOnEveryOperationOfAFileOfNotaryA() {
        for (TransferRequest file : List.of(listingFile, externalFile)) {
            TransferStatus before = file.getStatus();
            operations(file.getId()).forEach((name, call) -> {
                NotFoundException error = assertThrows(NotFoundException.class, call,
                        name + " (" + file.getOrigin() + ")");
                assertEquals(TransferErrorCodes.TRANSFER_NOT_FOUND, error.getCode(), name);
            });
            assertEquals(before, file.getStatus());
        }
        // Nothing was read, written, logged nor notified on behalf of notary B.
        verifyNoInteractions(views, transferViews, eventLog, notifier, checksService, documentService, feesService,
                draftService, changeRequests, events, fiscalPort);
        verify(transferRepository, never()).lockForUpdate(any());
    }

    @Test
    void theAnswerIsTheSameAsForAFileThatDoesNotExist() {
        UUID missing = UUID.randomUUID();
        when(transferRepository.findByIdOptional(missing)).thenReturn(Optional.empty());

        operations(missing).forEach((name, call) -> assertEquals(TransferErrorCodes.TRANSFER_NOT_FOUND,
                assertThrows(NotFoundException.class, call, name).getCode(), name));
    }

    @Test
    void theOwnerOfTheFileIsNotRefusedByTheAccessCheck() {
        when(currentUser.id()).thenReturn(notaryA);

        for (TransferRequest file : List.of(listingFile, externalFile)) {
            operations(file.getId()).forEach((name, call) -> {
                try {
                    call.execute();
                } catch (MotoriaException error) {
                    // A rule of the file may refuse the step, but never as «not found».
                    assertTrue(!TransferErrorCodes.TRANSFER_NOT_FOUND.equals(error.getCode()), name);
                } catch (Throwable other) {
                    // The collaborators are mocks: what matters here is that the access check let the owner in.
                }
            });
        }
        verify(views, org.mockito.Mockito.atLeastOnce()).detail(eq(listingFile), eq(CaseAccess.NOTARY), eq(notaryA));
    }

    @Test
    @SuppressWarnings("unchecked")
    void theListsAreAskedOnlyWithTheCallersOwnId() {
        when(transferRepository.listByNotary(any(), any(), anyInt())).thenReturn(List.of());
        PanacheQuery<TransferRequest> page = mock(PanacheQuery.class);
        when(page.list()).thenReturn(List.of());
        when(transferRepository.pageByNotary(any(), anyInt(), anyInt())).thenReturn(page);

        caseService.list(null, false);
        transferService.assigned(0, 20);

        verify(transferRepository).listByNotary(eq(notaryB), any(), anyInt());
        verify(transferRepository).pageByNotary(eq(notaryB), anyInt(), anyInt());
        verify(transferRepository, never()).listByNotary(eq(notaryA), any(), anyInt());
        verify(transferRepository, never()).pageByNotary(eq(notaryA), anyInt(), anyInt());
    }

    @Test
    void aSuspendedNotaryDoesNotEvenListTheirFiles() {
        NotaryApplication suspended = mock(NotaryApplication.class);
        when(suspended.inGoodStanding(any())).thenReturn(false);
        when(applications.findByUser(notaryB)).thenReturn(Optional.of(suspended));

        assertEquals(TransferErrorCodes.NOTARY_NOT_IN_GOOD_STANDING, assertThrows(ForbiddenOperationException.class,
                () -> caseService.list(null, false)).getCode());
        assertEquals(TransferErrorCodes.NOTARY_NOT_IN_GOOD_STANDING, assertThrows(ForbiddenOperationException.class,
                () -> transferService.assigned(0, 20)).getCode());
        verify(transferRepository, never()).listByNotary(any(), any(), anyInt());
    }

    @Test
    void aFileReassignedToAnotherNotaryIsClosedToTheFormerOne() {
        listingFile.assignNotary(UUID.randomUUID(), notaryB, "operator", NOW);
        when(currentUser.id()).thenReturn(notaryA);

        operations(listingFile.getId()).forEach((name, call) -> assertEquals(TransferErrorCodes.TRANSFER_NOT_FOUND,
                assertThrows(NotFoundException.class, call, name).getCode(), name));
    }
}
