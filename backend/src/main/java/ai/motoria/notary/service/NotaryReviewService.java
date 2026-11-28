package ai.motoria.notary.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.DependencyUnavailableException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaReadUrl;
import ai.motoria.common.port.MediaSnapshot;
import ai.motoria.common.port.OwnershipMatch;
import ai.motoria.common.port.UserIdentityPort;
import ai.motoria.common.port.UserIdentitySnapshot;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.common.security.PersonalDataCipher;
import ai.motoria.notary.domain.AlertFilter;
import ai.motoria.notary.domain.DocumentReviewStatus;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.NotaryCredential;
import ai.motoria.notary.domain.NotaryDocument;
import ai.motoria.notary.domain.NotaryDocumentType;
import ai.motoria.notary.domain.NotaryStatus;
import ai.motoria.notary.domain.NotaryStatusChange;
import ai.motoria.notary.dto.AdminNotaryDetailResponse;
import ai.motoria.notary.dto.AdminNotarySummaryResponse;
import ai.motoria.notary.dto.NotaryDocumentViewResponse;
import ai.motoria.notary.event.NotaryEventProducer;
import ai.motoria.notary.exception.NotaryErrorCodes;
import ai.motoria.notary.mapper.NotaryMapper;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import ai.motoria.notary.repository.NotaryDocumentRepository;
import ai.motoria.notary.repository.NotaryStatusChangeRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Backoffice review of the notary applications by an ADMIN (add-inscripcion-notarios, design D3): manual check of each
 * certification against the public DNN and Colegio lookups, review of each document, and the decisions (approve, reject,
 * request changes, suspend, reinstate). Nothing is verified automatically.
 */
@ApplicationScoped
public class NotaryReviewService {

    static final String READ_PURPOSE = "NOTARY_REVIEW";
    static final String PDF = "application/pdf";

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
    UserIdentityPort userIdentityPort;

    @Inject
    PersonalDataCipher cipher;

    @Inject
    CurrentUser currentUser;

    @Inject
    NotarySettings settings;

    /** Same limit media uses to render PDF pages (not changed here). */
    @ConfigProperty(name = "motoria.media.pdf.max-pages", defaultValue = "10")
    int maxPdfPages;

    /**
     * @param status null lists every status except DRAFT (drafts stay private to the applicant)
     * @param alert  null is ANY
     */
    public PageResponse<AdminNotarySummaryResponse> list(NotaryStatus status, AlertFilter alert, int page, int size) {
        if (status == NotaryStatus.DRAFT) {
            return new PageResponse<>(List.of(), Math.max(page, 0), Math.min(Math.max(size, 1), 100), 0);
        }
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        LocalDate today = settings.today();
        int warningDays = settings.expiryWarningDays();
        PanacheQuery<NotaryApplication> query = applicationRepository.search(status,
                alert == null ? AlertFilter.ANY : alert, today, today.plusDays(warningDays));
        List<AdminNotarySummaryResponse> items = query.page(safePage, safeSize).list().stream()
                .map(application -> mapper.toSummary(application, today, warningDays))
                .toList();
        return new PageResponse<>(items, safePage, safeSize, query.count());
    }

    /** Decrypts the identity number for the ADMIN; audited. */
    @Audited
    public AdminNotaryDetailResponse detail(UUID applicationId) {
        return toDetail(findForReview(applicationId));
    }

    @Audited
    @Transactional
    public AdminNotaryDetailResponse verifyCredential(UUID applicationId, NotaryCredential credential, boolean verified) {
        NotaryApplication application = findForReview(applicationId);
        Instant now = Instant.now();
        application.verifyCredential(credential, verified, reviewer(), now);
        boolean lapsedNow = application.refreshLapse(settings.today(), now);
        if (lapsedNow) {
            events.credentialsLapsed(application, application.lapsedCredentials(settings.today()));
        }
        return toDetail(application);
    }

    @Audited
    @Transactional
    public AdminNotaryDetailResponse reviewDocument(UUID applicationId, NotaryDocumentType type,
                                                    DocumentReviewStatus decision, String reason) {
        NotaryApplication application = findForReview(applicationId);
        if (!application.getStatus().isReviewable()) {
            throw new InvalidStateException(NotaryErrorCodes.NOTARY_INVALID_STATE,
                    "Documents can only be reviewed while the application is reviewed or approved");
        }
        NotaryDocument document = documentRepository.findByApplicationAndType(application.getId(), type)
                .orElseThrow(() -> new NotFoundException(NotaryErrorCodes.NOTARY_DOCUMENT_NOT_FOUND, "Document not found"));
        document.review(decision, reason, reviewer(), Instant.now());
        return toDetail(application);
    }

    /**
     * Short-lived read URLs of the page images (PDF rendered by the server) or of the image itself. Every read is in
     * the media access log with the purpose NOTARY_REVIEW.
     */
    @Audited
    public NotaryDocumentViewResponse viewDocument(UUID applicationId, NotaryDocumentType type) {
        NotaryApplication application = findForReview(applicationId);
        NotaryDocument document = documentRepository.findByApplicationAndType(application.getId(), type)
                .orElseThrow(() -> new NotFoundException(NotaryErrorCodes.NOTARY_DOCUMENT_NOT_FOUND, "Document not found"));
        MediaSnapshot media = mediaPort.findMedia(document.getMediaId())
                .orElseThrow(() -> new NotFoundException(NotaryErrorCodes.NOTARY_DOCUMENT_NOT_FOUND, "Document not found"));
        List<NotaryDocumentViewResponse.Page> pages = new ArrayList<>();
        if (PDF.equals(media.contentType())) {
            List<UUID> pageIds = mediaPort.ensurePdfPageImages(media.id());
            for (int index = 0; index < pageIds.size(); index++) {
                MediaReadUrl url = mediaPort.createReadUrl(pageIds.get(index), READ_PURPOSE);
                pages.add(new NotaryDocumentViewResponse.Page(index + 1, url.url(), url.expiresAt()));
            }
        } else {
            MediaReadUrl url = mediaPort.createReadUrl(media.id(), READ_PURPOSE);
            pages.add(new NotaryDocumentViewResponse.Page(1, url.url(), url.expiresAt()));
        }
        // Media keeps no page total: reaching the render limit means the PDF may have more pages (design D5).
        boolean limitReached = PDF.equals(media.contentType()) && pages.size() >= maxPdfPages;
        return new NotaryDocumentViewResponse(type, media.contentType(), pages, maxPdfPages, limitReached);
    }

    @Audited
    @Transactional
    public AdminNotaryDetailResponse approve(UUID applicationId) {
        NotaryApplication application = findForReview(applicationId);
        Map<NotaryDocumentType, NotaryDocument> documents = documentRepository.mapByApplication(application.getId());
        saveChange(application.approve(reviewer(), Instant.now(), settings.today(), documents));
        events.approved(application);
        return toDetail(application);
    }

    @Audited
    @Transactional
    public AdminNotaryDetailResponse reject(UUID applicationId, String reason) {
        NotaryApplication application = findForReview(applicationId);
        saveChange(application.reject(reviewer(), reason, Instant.now()));
        events.rejected(application);
        return toDetail(application);
    }

    @Audited
    @Transactional
    public AdminNotaryDetailResponse requestChanges(UUID applicationId, String comment) {
        NotaryApplication application = findForReview(applicationId);
        saveChange(application.requestChanges(reviewer(), comment, Instant.now()));
        events.changesRequested(application);
        return toDetail(application);
    }

    @Audited
    @Transactional
    public AdminNotaryDetailResponse suspend(UUID applicationId, String reason) {
        NotaryApplication application = findForReview(applicationId);
        saveChange(application.suspend(reviewer(), reason, Instant.now()));
        events.suspended(application);
        return toDetail(application);
    }

    @Audited
    @Transactional
    public AdminNotaryDetailResponse reinstate(UUID applicationId, String reason) {
        NotaryApplication application = findForReview(applicationId);
        Map<NotaryDocumentType, NotaryDocument> documents = documentRepository.mapByApplication(application.getId());
        saveChange(application.reinstate(reviewer(), reason, Instant.now(), settings.today(), documents));
        events.reinstated(application);
        return toDetail(application);
    }

    private void saveChange(NotaryStatusChange change) {
        statusChangeRepository.persist(change);
        try {
            applicationRepository.flush();
        } catch (PersistenceException exception) {
            if (UniqueViolations.isUniqueViolation(exception)) {
                throw new InvalidStateException(NotaryErrorCodes.NOTARY_CONFLICT,
                        "Another application holds the same bar card or DNN code");
            }
            throw exception;
        }
    }

    private NotaryApplication findForReview(UUID applicationId) {
        NotaryApplication application = applicationRepository.findByIdOptional(applicationId)
                .filter(candidate -> candidate.getStatus() != NotaryStatus.DRAFT)
                .orElseThrow(() -> new NotFoundException(NotaryErrorCodes.NOTARY_APPLICATION_NOT_FOUND,
                        "Notary application not found"));
        if (application.getUserId().equals(currentUser.id())) {
            throw new ForbiddenOperationException(NotaryErrorCodes.NOTARY_SELF_REVIEW_FORBIDDEN,
                    "An administrator cannot review their own application");
        }
        return application;
    }

    private String reviewer() {
        return currentUser.id().toString();
    }

    private AdminNotaryDetailResponse toDetail(NotaryApplication application) {
        Map<NotaryDocumentType, NotaryDocument> documents = documentRepository.mapByApplication(application.getId());
        LocalDate today = settings.today();
        UserIdentitySnapshot identity = userIdentityPort.findIdentity(application.getUserId()).orElse(null);
        return mapper.toAdminDetail(
                mapper.toResponse(application, documents, today, settings.expiryWarningDays(),
                        settings.dataConsentVersion(), settings.termsVersion()),
                application.getUserId(),
                decryptIdNumber(application),
                identity == null ? null : identity.identityRank(),
                identityMatch(application, identity),
                application.getReviewedBy(),
                statusChangeRepository.listByApplication(application.getId()));
    }

    private String decryptIdNumber(NotaryApplication application) {
        try {
            return cipher.decrypt(application.getIdNumberEnc());
        } catch (DependencyUnavailableException exception) {
            // Never the value: only that it could not be read (missing or rotated key).
            Log.warnv("Notary identity number not readable | application={0} | code={1}",
                    application.getId(), exception.getCode());
            return null;
        }
    }

    /** Compares the declared document with the verified identity of the profile (keyed hashes, never the number). */
    static OwnershipMatch identityMatch(NotaryApplication application, UserIdentitySnapshot identity) {
        if (identity == null || identity.idNumberHash() == null || application.getIdNumberHash() == null) {
            return OwnershipMatch.UNKNOWN;
        }
        return identity.idNumberHash().equals(application.getIdNumberHash()) ? OwnershipMatch.MATCH : OwnershipMatch.MISMATCH;
    }
}
