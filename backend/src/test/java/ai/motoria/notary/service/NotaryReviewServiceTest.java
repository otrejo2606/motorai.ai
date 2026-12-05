package ai.motoria.notary.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaReadUrl;
import ai.motoria.common.port.MediaSnapshot;
import ai.motoria.common.port.OwnershipMatch;
import ai.motoria.common.port.UserIdentityPort;
import ai.motoria.common.port.UserIdentitySnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.PersonalDataCipher;
import ai.motoria.notary.NotaryFixtures;
import ai.motoria.notary.domain.DocumentReviewStatus;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.NotaryCredential;
import ai.motoria.notary.domain.NotaryDocument;
import ai.motoria.notary.domain.NotaryDocumentType;
import ai.motoria.notary.domain.NotaryStatus;
import ai.motoria.notary.domain.NotaryStatusChange;
import ai.motoria.notary.dto.AdminNotaryDetailResponse;
import ai.motoria.notary.dto.NotaryDocumentViewResponse;
import ai.motoria.notary.event.NotaryEventProducer;
import ai.motoria.notary.exception.NotaryErrorCodes;
import ai.motoria.notary.mapper.NotaryMapper;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import ai.motoria.notary.repository.NotaryDocumentRepository;
import ai.motoria.notary.repository.NotaryStatusChangeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ADMIN review (add-inscripcion-notarios, design D3): self-review, approval rules, events, identity comparison and the
 * document view through page images.
 */
class NotaryReviewServiceTest {

    private final NotaryApplicationRepository applicationRepository = mock(NotaryApplicationRepository.class);
    private final NotaryDocumentRepository documentRepository = mock(NotaryDocumentRepository.class);
    private final NotaryStatusChangeRepository statusChangeRepository = mock(NotaryStatusChangeRepository.class);
    private final NotaryEventProducer events = mock(NotaryEventProducer.class);
    private final MediaPort mediaPort = mock(MediaPort.class);
    private final UserIdentityPort userIdentityPort = mock(UserIdentityPort.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final UUID adminId = UUID.randomUUID();
    private final LocalDate today = LocalDate.now(ZoneId.of("America/Costa_Rica"));
    private NotaryReviewService service;

    @BeforeEach
    void setUp() {
        NotarySettings settings = new NotarySettings();
        settings.country = "CR";
        settings.dataConsentVersion = NotaryFixtures.VERSION;
        settings.termsVersion = NotaryFixtures.VERSION;
        settings.expiryWarningDays = 30;
        settings.zone = "America/Costa_Rica";

        service = new NotaryReviewService();
        service.applicationRepository = applicationRepository;
        service.documentRepository = documentRepository;
        service.statusChangeRepository = statusChangeRepository;
        service.mapper = new NotaryMapper() {
        };
        service.events = events;
        service.mediaPort = mediaPort;
        service.userIdentityPort = userIdentityPort;
        // No key: the detail still works and shows the number as unavailable.
        service.cipher = new PersonalDataCipher(Optional.empty());
        service.currentUser = currentUser;
        service.settings = settings;
        service.maxPdfPages = 2;

        when(currentUser.id()).thenReturn(adminId);
        when(statusChangeRepository.listByApplication(any())).thenReturn(List.of());
        when(userIdentityPort.findIdentity(any())).thenReturn(Optional.empty());
    }

    @Test
    void adminCannotReviewTheirOwnApplication() {
        NotaryApplication own = submitted(adminId);

        ForbiddenOperationException error = assertThrows(ForbiddenOperationException.class,
                () -> service.approve(own.getId()));

        assertEquals(NotaryErrorCodes.NOTARY_SELF_REVIEW_FORBIDDEN, error.getCode());
    }

    @Test
    void draftsAreNotVisibleToTheBackoffice() {
        NotaryApplication draft = NotaryFixtures.completeDraft(today);
        when(applicationRepository.findByIdOptional(draft.getId())).thenReturn(Optional.of(draft));

        NotFoundException error = assertThrows(NotFoundException.class, () -> service.detail(draft.getId()));

        assertEquals(NotaryErrorCodes.NOTARY_APPLICATION_NOT_FOUND, error.getCode());
    }

    @Test
    void approvalWithoutVerificationsIsRefusedAndNothingIsPublished() {
        NotaryApplication application = submitted(UUID.randomUUID());
        when(documentRepository.mapByApplication(application.getId()))
                .thenReturn(NotaryFixtures.documents(application, DocumentReviewStatus.ACCEPTED));

        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.approve(application.getId()));

        assertEquals(NotaryErrorCodes.NOTARY_APPROVAL_INCOMPLETE, error.getCode());
        verify(events, never()).approved(any());
        verify(statusChangeRepository, never()).persist(any(NotaryStatusChange.class));
    }

    @Test
    void approvalRecordsTheChangeAndPublishesNotaryApproved() {
        NotaryApplication application = submitted(UUID.randomUUID());
        Map<NotaryDocumentType, NotaryDocument> documents = NotaryFixtures.documents(application, DocumentReviewStatus.ACCEPTED);
        when(documentRepository.mapByApplication(application.getId())).thenReturn(documents);
        for (NotaryCredential credential : application.requiredCredentials()) {
            service.verifyCredential(application.getId(), credential, true);
        }

        AdminNotaryDetailResponse response = service.approve(application.getId());

        assertEquals(NotaryStatus.ACTIVE, response.application().status());
        assertTrue(response.application().assignable());
        assertEquals(adminId.toString(), response.reviewedBy());
        assertNull(response.idNumber(), "without the key the number is not shown");
        verify(statusChangeRepository).persist(any(NotaryStatusChange.class));
        verify(events).approved(application);
    }

    @Test
    void rejectingADocumentNeedsAReason() {
        NotaryApplication application = submitted(UUID.randomUUID());
        NotaryDocument document = NotaryDocument.attach(application.getId(), NotaryDocumentType.LIABILITY_POLICY,
                UUID.randomUUID(), Instant.now());
        when(documentRepository.findByApplicationAndType(application.getId(), NotaryDocumentType.LIABILITY_POLICY))
                .thenReturn(Optional.of(document));

        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.reviewDocument(
                application.getId(), NotaryDocumentType.LIABILITY_POLICY, DocumentReviewStatus.REJECTED, " "));

        assertEquals(NotaryErrorCodes.NOTARY_DOCUMENT_REASON_REQUIRED, error.getCode());
    }

    @Test
    void pdfIsShownAsServerRenderedPages() {
        NotaryApplication application = submitted(UUID.randomUUID());
        UUID mediaId = UUID.randomUUID();
        NotaryDocument document = NotaryDocument.attach(application.getId(), NotaryDocumentType.DNN_CERTIFICATE, mediaId,
                Instant.now());
        when(documentRepository.findByApplicationAndType(application.getId(), NotaryDocumentType.DNN_CERTIFICATE))
                .thenReturn(Optional.of(document));
        when(mediaPort.findMedia(mediaId)).thenReturn(Optional.of(new MediaSnapshot(mediaId, application.getUserId(),
                "NOTARY_DOCUMENT", null, MediaSnapshot.STATUS_CONFIRMED, "application/pdf", null, "sha", null)));
        UUID page1 = UUID.randomUUID();
        UUID page2 = UUID.randomUUID();
        when(mediaPort.ensurePdfPageImages(mediaId)).thenReturn(List.of(page1, page2));
        when(mediaPort.createReadUrl(eq(page1), eq("NOTARY_REVIEW")))
                .thenReturn(new MediaReadUrl(page1, "https://storage.example/1", Instant.now()));
        when(mediaPort.createReadUrl(eq(page2), eq("NOTARY_REVIEW")))
                .thenReturn(new MediaReadUrl(page2, "https://storage.example/2", Instant.now()));

        NotaryDocumentViewResponse view = service.viewDocument(application.getId(), NotaryDocumentType.DNN_CERTIFICATE);

        assertEquals(2, view.pages().size());
        assertEquals(2, view.pages().get(1).page());
        assertEquals(2, view.maxPages());
        assertTrue(view.pageLimitReached(), "the render limit was reached: the PDF may have more pages");
        verify(mediaPort, never()).createReadUrl(eq(mediaId), any());
    }

    @Test
    void approvalIsRefusedWhenTheNotaryWithdrewAConsent() {
        NotaryApplication application = submitted(UUID.randomUUID());
        Map<NotaryDocumentType, NotaryDocument> documents = NotaryFixtures.documents(application, DocumentReviewStatus.ACCEPTED);
        when(documentRepository.mapByApplication(application.getId())).thenReturn(documents);
        for (NotaryCredential credential : application.requiredCredentials()) {
            service.verifyCredential(application.getId(), credential, true);
        }
        application.withdrawConsent(ai.motoria.notary.domain.NotaryConsent.TERMS, application.getUserId().toString(),
                Instant.now());

        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.approve(application.getId()));

        assertTrue(error.getDetails().contains(NotaryErrorCodes.NOTARY_CONSENT_WITHDRAWN));
        verify(events, never()).approved(any());
    }

    @Test
    void identityIsComparedByTheKeyedHash() {
        NotaryApplication application = NotaryFixtures.completeDraft(today);

        assertEquals(OwnershipMatch.MATCH, NotaryReviewService.identityMatch(application,
                new UserIdentitySnapshot(application.getUserId(), 2, "hash-1", "CR")));
        assertEquals(OwnershipMatch.MISMATCH, NotaryReviewService.identityMatch(application,
                new UserIdentitySnapshot(application.getUserId(), 2, "other", "CR")));
        assertEquals(OwnershipMatch.UNKNOWN, NotaryReviewService.identityMatch(application, null));
    }

    private NotaryApplication submitted(UUID userId) {
        NotaryApplication application = NotaryApplication.start(userId, "CR");
        application.applyDetails(NotaryFixtures.completeDetails(today), NotaryFixtures.protectedId());
        application.recordConsents(true, NotaryFixtures.VERSION, true, NotaryFixtures.VERSION, userId.toString(),
                Instant.now());
        application.submit(Instant.now());
        when(applicationRepository.findByIdOptional(application.getId())).thenReturn(Optional.of(application));
        return application;
    }
}
