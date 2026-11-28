package ai.motoria.notary.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaSnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.IdNumberHasher;
import ai.motoria.common.security.PersonalDataCipher;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.NotaryConsent;
import ai.motoria.notary.domain.NotaryDetails;
import ai.motoria.notary.domain.NotaryDocument;
import ai.motoria.notary.domain.NotaryDocumentType;
import ai.motoria.notary.domain.NotaryRules;
import ai.motoria.notary.domain.NotaryStatusChange;
import ai.motoria.notary.domain.ProtectedIdNumber;
import ai.motoria.notary.dto.NotaryApplicationRequest;
import ai.motoria.notary.dto.NotaryApplicationResponse;
import ai.motoria.notary.event.NotaryEventProducer;
import ai.motoria.notary.exception.NotaryErrorCodes;
import ai.motoria.notary.mapper.NotaryMapper;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import ai.motoria.notary.repository.NotaryDocumentRepository;
import ai.motoria.notary.repository.NotaryStatusChangeRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Self-registration of an allied notary from the portal (add-inscripcion-notarios): one application per user, saved as
 * a draft and submitted when complete. Personal data never goes to the logs: errors carry codes and field names only.
 */
@ApplicationScoped
public class NotaryApplicationService {

    static final String NOTARY_DOCUMENT_KIND = "NOTARY_DOCUMENT";
    static final Set<String> DOCUMENT_CONTENT_TYPES = Set.of("application/pdf", "image/jpeg", "image/png");

    @Inject
    NotaryApplicationRepository applicationRepository;

    @Inject
    NotaryDocumentRepository documentRepository;

    @Inject
    NotaryStatusChangeRepository statusChangeRepository;

    @Inject
    NotaryMapper mapper;

    @Inject
    NotaryEventProducer events;

    @Inject
    MediaPort mediaPort;

    @Inject
    PersonalDataCipher cipher;

    @Inject
    IdNumberHasher hasher;

    @Inject
    CurrentUser currentUser;

    @Inject
    NotarySettings settings;

    public NotaryApplicationResponse getMine() {
        NotaryApplication application = findMine();
        return toResponse(application, documentRepository.mapByApplication(application.getId()));
    }

    /**
     * Creates the application on the first save and replaces the declared data afterwards (DRAFT, CHANGES_REQUESTED,
     * REJECTED and, for renewals, ACTIVE or SUSPENDED). Values must be well formed and coherent; completeness is checked
     * on submit.
     */
    @Audited
    @Transactional
    public NotaryApplicationResponse saveMine(NotaryApplicationRequest request) {
        UUID userId = currentUser.id();
        LocalDate today = settings.today();
        Instant now = Instant.now();
        Optional<NotaryApplication> existing = applicationRepository.findByUser(userId);
        NotaryApplication application = existing.orElseGet(() -> NotaryApplication.start(userId, settings.country()));

        NotaryDetails details = NotaryRequestNormalizer.toDetails(request);
        String idNumber = NotaryRequestNormalizer.idNumber(request.idNumber());
        List<String> problems = new ArrayList<>(
                NotaryRules.formatProblems(details, details.person().idType(), idNumber, today));
        if (idNumber == null && application.getIdNumberHash() != null
                && details.person().idType() != application.getIdType()
                && !problems.contains(NotaryErrorCodes.NOTARY_ID_NUMBER_INVALID)) {
            // The document type changed but the number was not entered again for the new type.
            problems.add(NotaryErrorCodes.NOTARY_ID_NUMBER_INVALID);
        }
        if (!problems.isEmpty()) {
            throw new InvalidRequestException(NotaryErrorCodes.NOTARY_DATA_INVALID, "Some values are not valid", problems);
        }

        // Checked before changing the entity, so no automatic flush runs into the unique indexes first.
        ensureNumbersAvailable(details.bar().cardNumber(), details.dnn().notaryCode(), application.getId());
        application.applyDetails(details, idNumber == null ? null : protect(idNumber));
        boolean keepData = request.dataConsent() == null;
        boolean keepTerms = request.termsAccepted() == null;
        application.recordConsents(
                keepData ? application.getDataConsentVersion() != null : request.dataConsent(),
                keepData ? application.getDataConsentVersion() : settings.dataConsentVersion(),
                keepTerms ? application.getTermsVersion() != null : request.termsAccepted(),
                keepTerms ? application.getTermsVersion() : settings.termsVersion(),
                userId.toString(),
                now);
        boolean lapsedNow = application.refreshLapse(today, now);
        if (existing.isEmpty()) {
            applicationRepository.persist(application);
            // First row of the history: (none) to DRAFT (design D2). Persisted after the application (foreign key).
            statusChangeRepository.persist(application.creationChange(now));
        }
        flush();
        if (lapsedNow) {
            events.credentialsLapsed(application, application.lapsedCredentials(today));
        }
        return toResponse(application, documentRepository.mapByApplication(application.getId()));
    }

    @Audited
    @Transactional
    public NotaryApplicationResponse submitMine() {
        NotaryApplication application = findMine();
        if (!application.getStatus().canBeSubmitted()) {
            throw new InvalidStateException(NotaryErrorCodes.NOTARY_INVALID_STATE,
                    "The application cannot be submitted in its current state");
        }
        LocalDate today = settings.today();
        Map<NotaryDocumentType, NotaryDocument> documents = documentRepository.mapByApplication(application.getId());
        List<String> problems = NotaryRules.submissionProblems(application, documents, today,
                settings.dataConsentVersion(), settings.termsVersion());
        if (!problems.isEmpty()) {
            throw new BusinessRuleException(NotaryErrorCodes.NOTARY_SUBMISSION_INVALID,
                    "The application is not complete", problems);
        }
        ensureNumbersAvailable(application.getBarCardNumber(), application.getDnnNotaryCode(), application.getId());
        NotaryStatusChange change = application.submit(Instant.now());
        statusChangeRepository.persist(change);
        flush();
        events.submitted(application);
        return toResponse(application, documents);
    }

    /**
     * Withdraws a consent in any status, also while PENDING or ACTIVE (design D13): the withdrawal is recorded with
     * when, version and user, and without consents the notary is not assignable nor approvable. The portal warns the
     * notary before calling it. Withdrawing a consent that is not in force changes nothing.
     */
    @Audited
    @Transactional
    public NotaryApplicationResponse withdrawConsent(NotaryConsent consent) {
        NotaryApplication application = findMine();
        application.withdrawConsent(consent, currentUser.id().toString(), Instant.now());
        flush();
        return toResponse(application, documentRepository.mapByApplication(application.getId()));
    }

    /**
     * Attaches or replaces one document. The file must be a confirmed NOTARY_DOCUMENT (PDF, JPEG or PNG) uploaded by the
     * applicant; replacing it sends its review back to PENDING and clears the verification it supports.
     */
    @Audited
    @Transactional
    public NotaryApplicationResponse attachDocument(NotaryDocumentType type, UUID mediaId) {
        UUID userId = currentUser.id();
        NotaryApplication application = findMine();
        if (!application.getStatus().isEditableByApplicant()) {
            throw new InvalidStateException(NotaryErrorCodes.NOTARY_NOT_EDITABLE,
                    "The application is being reviewed and cannot be changed");
        }
        MediaSnapshot media = mediaPort.findMedia(mediaId)
                .filter(candidate -> userId.equals(candidate.ownerId())
                        && NOTARY_DOCUMENT_KIND.equals(candidate.kind())
                        && candidate.isConfirmed()
                        && DOCUMENT_CONTENT_TYPES.contains(candidate.contentType()))
                .orElseThrow(() -> new BusinessRuleException(NotaryErrorCodes.NOTARY_DOCUMENT_INVALID,
                        "The file must be a confirmed notary document uploaded by the applicant"));

        Map<NotaryDocumentType, NotaryDocument> documents = documentRepository.mapByApplication(application.getId());
        for (NotaryDocument other : documents.values()) {
            if (other.getDocumentType() != type && other.getMediaId().equals(media.id())) {
                throw new BusinessRuleException(NotaryErrorCodes.NOTARY_DOCUMENT_INVALID,
                        "The same file cannot be used for two documents");
            }
        }
        Instant now = Instant.now();
        NotaryDocument document = documents.get(type);
        if (document == null) {
            application.documentReplaced(type);
            document = NotaryDocument.attach(application.getId(), type, media.id(), now);
            documentRepository.persist(document);
            documents.put(type, document);
        } else if (!document.getMediaId().equals(media.id())) {
            application.documentReplaced(type);
            document.replace(media.id(), now);
        }
        LocalDate today = settings.today();
        boolean lapsedNow = application.refreshLapse(today, now);
        flush();
        if (lapsedNow) {
            events.credentialsLapsed(application, application.lapsedCredentials(today));
        }
        return toResponse(application, documents);
    }

    private NotaryApplication findMine() {
        return applicationRepository.findByUser(currentUser.id())
                .orElseThrow(() -> new NotFoundException(NotaryErrorCodes.NOTARY_APPLICATION_NOT_FOUND,
                        "No notary application yet"));
    }

    private ProtectedIdNumber protect(String idNumber) {
        String last4 = idNumber.length() <= 4 ? idNumber : idNumber.substring(idNumber.length() - 4);
        return new ProtectedIdNumber(cipher.encrypt(idNumber), hasher.hash(idNumber), last4);
    }

    /** Design D4: one bar card and one DNN code among applications in progress or approved. */
    private void ensureNumbersAvailable(String barCard, String dnnCode, UUID applicationId) {
        if (barCard != null && applicationRepository.barCardTakenByOther(barCard, applicationId)) {
            throw new BusinessRuleException(NotaryErrorCodes.NOTARY_BAR_CARD_TAKEN,
                    "The bar card already belongs to another application");
        }
        if (dnnCode != null && applicationRepository.dnnCodeTakenByOther(dnnCode, applicationId)) {
            throw new BusinessRuleException(NotaryErrorCodes.NOTARY_DNN_CODE_TAKEN,
                    "The DNN code already belongs to another application");
        }
    }

    /** A concurrent save or submission that hits a unique index (user, bar card, DNN code, document type). */
    private void flush() {
        try {
            applicationRepository.flush();
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw new InvalidStateException(NotaryErrorCodes.NOTARY_CONFLICT,
                        "The application changed at the same time; reload and try again");
            }
            throw exception;
        }
    }

    private NotaryApplicationResponse toResponse(NotaryApplication application,
                                                 Map<NotaryDocumentType, NotaryDocument> documents) {
        return mapper.toResponse(application, documents, settings.today(), settings.expiryWarningDays(),
                settings.dataConsentVersion(), settings.termsVersion());
    }
}
