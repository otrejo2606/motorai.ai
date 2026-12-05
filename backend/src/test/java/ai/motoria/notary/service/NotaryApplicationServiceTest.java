package ai.motoria.notary.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaSnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.IdNumberHasher;
import ai.motoria.common.security.PersonalDataCipher;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.NotaryDocument;
import ai.motoria.notary.domain.NotaryDocumentType;
import ai.motoria.notary.domain.NotaryIdType;
import ai.motoria.notary.domain.NotaryStatus;
import ai.motoria.notary.domain.NotaryStatusChange;
import ai.motoria.notary.domain.PolicyCurrency;
import ai.motoria.notary.domain.Province;
import ai.motoria.notary.domain.ServiceModality;
import ai.motoria.notary.dto.NotaryApplicationRequest;
import ai.motoria.notary.dto.OfficeHoursDto;
import ai.motoria.notary.event.NotaryEventProducer;
import ai.motoria.notary.exception.NotaryErrorCodes;
import ai.motoria.notary.mapper.NotaryMapper;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import ai.motoria.notary.repository.NotaryDocumentRepository;
import ai.motoria.notary.repository.NotaryStatusChangeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Applicant flow (add-inscripcion-notarios): draft, formats, uniqueness, documents and submission. Repositories and
 * ports are mocks; the identity number is encrypted with a test key and never kept in clear.
 */
class NotaryApplicationServiceTest {

    private static final String TEST_KEY = Base64.getEncoder().encodeToString(new byte[32]);

    private final NotaryApplicationRepository applicationRepository = mock(NotaryApplicationRepository.class);
    private final NotaryDocumentRepository documentRepository = mock(NotaryDocumentRepository.class);
    private final NotaryStatusChangeRepository statusChangeRepository = mock(NotaryStatusChangeRepository.class);
    private final NotaryEventProducer events = mock(NotaryEventProducer.class);
    private final MediaPort mediaPort = mock(MediaPort.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final UUID userId = UUID.randomUUID();
    private final LocalDate today = LocalDate.now(ZoneId.of("America/Costa_Rica"));
    private NotaryApplicationService service;

    @BeforeEach
    void setUp() {
        NotarySettings settings = new NotarySettings();
        settings.country = "CR";
        settings.dataConsentVersion = "2026-11";
        settings.termsVersion = "2026-11";
        settings.expiryWarningDays = 30;
        settings.zone = "America/Costa_Rica";

        service = new NotaryApplicationService();
        service.applicationRepository = applicationRepository;
        service.documentRepository = documentRepository;
        service.statusChangeRepository = statusChangeRepository;
        service.mapper = new NotaryMapper() {
        };
        service.events = events;
        service.mediaPort = mediaPort;
        service.cipher = new PersonalDataCipher(Optional.of(TEST_KEY));
        service.hasher = new IdNumberHasher(Optional.of(TEST_KEY));
        service.currentUser = currentUser;
        service.settings = settings;

        when(currentUser.id()).thenReturn(userId);
        when(applicationRepository.findByUser(userId)).thenReturn(Optional.empty());
        when(documentRepository.mapByApplication(any())).thenReturn(new EnumMap<>(NotaryDocumentType.class));
    }

    @Test
    void firstSaveCreatesADraftWithTheNumberEncrypted() {
        var response = service.saveMine(request("1-0234-0567", "12345", true));

        ArgumentCaptor<NotaryApplication> saved = ArgumentCaptor.forClass(NotaryApplication.class);
        verify(applicationRepository).persist(saved.capture());
        NotaryApplication application = saved.getValue();
        assertEquals(NotaryStatus.DRAFT, application.getStatus());
        assertEquals("0567", application.getIdNumberLast4());
        assertNotNull(application.getIdNumberHash());
        assertFalse(application.getIdNumberEnc().contains("102340567"), "never stored in clear");
        assertEquals("2026-11", application.getDataConsentVersion());
        assertEquals("0567", response.idNumberLast4());
        assertEquals(NotaryStatus.DRAFT, response.status());

        ArgumentCaptor<NotaryStatusChange> history = ArgumentCaptor.forClass(NotaryStatusChange.class);
        verify(statusChangeRepository).persist(history.capture());
        assertEquals(null, history.getValue().getFromStatus(), "the history starts at (none)");
        assertEquals(NotaryStatus.DRAFT, history.getValue().getToStatus());
    }

    @Test
    void secondSaveDoesNotRepeatTheCreationRow() {
        NotaryApplication application = NotaryApplication.start(userId, "CR");
        when(applicationRepository.findByUser(userId)).thenReturn(Optional.of(application));

        service.saveMine(request("102340567", "12345", true));

        verify(statusChangeRepository, never()).persist(any(NotaryStatusChange.class));
    }

    @Test
    void consentWithdrawalIsRecordedAndBlocksTheAssignment() {
        NotaryApplication application = NotaryApplication.start(userId, "CR");
        when(applicationRepository.findByUser(userId)).thenReturn(Optional.of(application));
        service.saveMine(request("102340567", "12345", true));

        var response = service.withdrawConsent(ai.motoria.notary.domain.NotaryConsent.DATA_PROCESSING);

        assertFalse(response.consentsInForce());
        assertFalse(response.assignable());
        assertNotNull(response.dataConsentRevokedAt());
        assertEquals("2026-11", response.dataConsentRevokedVersion());
        assertEquals(userId.toString(), response.dataConsentRevokedBy());
    }

    @Test
    void malformedCedulaIsRefusedWithItsCode() {
        InvalidRequestException error = assertThrows(InvalidRequestException.class,
                () -> service.saveMine(request("12345", "12345", true)));

        assertEquals(NotaryErrorCodes.NOTARY_DATA_INVALID, error.getCode());
        assertTrue(error.getDetails().contains(NotaryErrorCodes.NOTARY_ID_NUMBER_INVALID));
        verify(applicationRepository, never()).persist(any(NotaryApplication.class));
    }

    @Test
    void barCardOfAnotherApplicationInProgressIsRefused() {
        when(applicationRepository.barCardTakenByOther(eq("12345"), any())).thenReturn(true);

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.saveMine(request("102340567", "12345", true)));

        assertEquals(NotaryErrorCodes.NOTARY_BAR_CARD_TAKEN, error.getCode());
    }

    @Test
    void submittingAnIncompleteApplicationListsWhatIsMissing() {
        NotaryApplication application = NotaryApplication.start(userId, "CR");
        when(applicationRepository.findByUser(userId)).thenReturn(Optional.of(application));

        BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.submitMine());

        assertEquals(NotaryErrorCodes.NOTARY_SUBMISSION_INVALID, error.getCode());
        assertTrue(error.getDetails().contains(NotaryErrorCodes.NOTARY_FIELDS_MISSING));
        assertTrue(error.getDetails().contains(NotaryErrorCodes.NOTARY_DOCUMENTS_MISSING));
        assertEquals(NotaryStatus.DRAFT, application.getStatus());
        verify(events, never()).submitted(any());
    }

    @Test
    void completeApplicationIsSubmittedAndThePendingEventPublished() {
        NotaryApplication application = NotaryApplication.start(userId, "CR");
        when(applicationRepository.findByUser(userId)).thenReturn(Optional.of(application));
        service.saveMine(request("102340567", "12345", true));
        Map<NotaryDocumentType, NotaryDocument> documents = new EnumMap<>(NotaryDocumentType.class);
        for (NotaryDocumentType type : NotaryDocumentType.values()) {
            documents.put(type, NotaryDocument.attach(application.getId(), type, UUID.randomUUID(), java.time.Instant.now()));
        }
        when(documentRepository.mapByApplication(application.getId())).thenReturn(documents);

        var response = service.submitMine();

        assertEquals(NotaryStatus.PENDING, response.status());
        verify(statusChangeRepository).persist(any(NotaryStatusChange.class));
        verify(events).submitted(application);
    }

    @Test
    void submittingWithoutAnApplicationIsNotFound() {
        NotFoundException error = assertThrows(NotFoundException.class, () -> service.submitMine());

        assertEquals(NotaryErrorCodes.NOTARY_APPLICATION_NOT_FOUND, error.getCode());
    }

    @Test
    void documentMustBeAConfirmedNotaryDocumentOfTheApplicant() {
        NotaryApplication application = NotaryApplication.start(userId, "CR");
        when(applicationRepository.findByUser(userId)).thenReturn(Optional.of(application));
        UUID mediaId = UUID.randomUUID();
        when(mediaPort.findMedia(mediaId)).thenReturn(Optional.of(new MediaSnapshot(mediaId, UUID.randomUUID(),
                "NOTARY_DOCUMENT", null, MediaSnapshot.STATUS_CONFIRMED, "application/pdf", null, "sha", null)));

        BusinessRuleException error = assertThrows(BusinessRuleException.class,
                () -> service.attachDocument(NotaryDocumentType.DNN_CERTIFICATE, mediaId));

        assertEquals(NotaryErrorCodes.NOTARY_DOCUMENT_INVALID, error.getCode());
        verify(documentRepository, never()).persist(any(NotaryDocument.class));
    }

    @Test
    void confirmedPdfOfTheApplicantIsAttachedPendingReview() {
        NotaryApplication application = NotaryApplication.start(userId, "CR");
        when(applicationRepository.findByUser(userId)).thenReturn(Optional.of(application));
        UUID mediaId = UUID.randomUUID();
        when(mediaPort.findMedia(mediaId)).thenReturn(Optional.of(new MediaSnapshot(mediaId, userId,
                "NOTARY_DOCUMENT", null, MediaSnapshot.STATUS_CONFIRMED, "application/pdf", null, "sha", null)));

        var response = service.attachDocument(NotaryDocumentType.DNN_CERTIFICATE, mediaId);

        verify(documentRepository).persist(any(NotaryDocument.class));
        var dnn = response.documents().stream()
                .filter(document -> document.type() == NotaryDocumentType.DNN_CERTIFICATE)
                .findFirst()
                .orElseThrow();
        assertEquals(mediaId, dnn.mediaId());
        assertEquals(ai.motoria.notary.domain.DocumentReviewStatus.PENDING, dnn.reviewStatus());
    }

    @Test
    void pendingApplicationCannotChangeDocuments() {
        NotaryApplication application = NotaryApplication.start(userId, "CR");
        when(applicationRepository.findByUser(userId)).thenReturn(Optional.of(application));
        service.saveMine(request("102340567", "12345", true));
        Map<NotaryDocumentType, NotaryDocument> documents = new EnumMap<>(NotaryDocumentType.class);
        for (NotaryDocumentType type : NotaryDocumentType.values()) {
            documents.put(type, NotaryDocument.attach(application.getId(), type, UUID.randomUUID(), java.time.Instant.now()));
        }
        when(documentRepository.mapByApplication(application.getId())).thenReturn(documents);
        service.submitMine();

        var error = assertThrows(ai.motoria.common.exception.InvalidStateException.class,
                () -> service.attachDocument(NotaryDocumentType.DNN_CERTIFICATE, UUID.randomUUID()));

        assertEquals(NotaryErrorCodes.NOTARY_NOT_EDITABLE, error.getCode());
        verify(mediaPort, never()).findMedia(any());
    }

    private NotaryApplicationRequest request(String idNumber, String barCard, boolean consents) {
        return new NotaryApplicationRequest(
                "Ana Lucia Mora Solis", NotaryIdType.NATIONAL_ID, idNumber, "notaria@example.com", "8888-8888",
                barCard, today.minusYears(10), true, today.minusDays(5), today.plusYears(1),
                "NOT-1234", today.minusYears(5), today.plusYears(1), true,
                true, today.plusYears(1),
                "Notaria Mora", Province.SAN_JOSE, "Montes de Oca", "San Pedro", "100 metros norte de la iglesia",
                "2222-4444", List.of(new OfficeHoursDto(DayOfWeek.MONDAY, "08:00", "17:00")),
                List.of(ServiceModality.OFFICE), true, List.of(Province.SAN_JOSE),
                "Aseguradora de Prueba", "RC-2026-001", new BigDecimal("50000000"), PolicyCurrency.CRC,
                today.minusMonths(1), today.plusYears(1),
                consents, consents);
    }
}
