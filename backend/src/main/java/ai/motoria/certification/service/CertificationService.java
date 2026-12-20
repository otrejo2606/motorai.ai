package ai.motoria.certification.service;

import ai.motoria.certification.domain.Certification;
import ai.motoria.certification.dto.CertificationVerificationResponse;
import ai.motoria.certification.event.CertificationEventProducer;
import ai.motoria.certification.exception.CertificationErrorCodes;
import ai.motoria.certification.repository.CertificationRepository;
import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.persistence.AuditSubject;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import ai.motoria.common.port.ListingTrustSealPort;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Public verification, revocation by the backoffice and expiry of certificates (F2 design D8).
 */
@ApplicationScoped
public class CertificationService {

    @Inject
    CertificationRepository certificationRepository;

    @Inject
    CertificationEventProducer certificationEventProducer;

    @Inject
    Instance<ListingTrustSealPort> trustSealPort;

    @Transactional
    public CertificationVerificationResponse verify(UUID certificationId) {
        return toResponse(find(certificationId), Instant.now());
    }

    @Audited
    @Transactional
    public CertificationVerificationResponse revoke(UUID certificationId, String reason) {
        Certification certification = find(certificationId);
        try {
            certification.revoke(reason, AuditSubject.current(), Instant.now());
        } catch (IllegalStateException exception) {
            throw new InvalidStateException(CertificationErrorCodes.CERTIFICATION_INVALID_STATE, exception.getMessage());
        }
        certificationEventProducer.certificationChanged(certification);
        return toResponse(certification, Instant.now());
    }

    /**
     * Expires the active certificates whose validity ended. Returns how many were expired.
     */
    @Transactional
    public int expireDue(int limit) {
        List<Certification> due = certificationRepository.listExpired(Instant.now(), limit);
        for (Certification certification : due) {
            certification.expire();
            certificationEventProducer.certificationChanged(certification);
        }
        if (!due.isEmpty()) {
            Log.infov("Expired {0} certifications", due.size());
        }
        return due.size();
    }

    private Certification find(UUID certificationId) {
        return certificationRepository.findByIdOptional(certificationId)
                .orElseThrow(() -> new NotFoundException(CertificationErrorCodes.CERTIFICATION_NOT_FOUND,
                        "Certification not found"));
    }

    private CertificationVerificationResponse toResponse(Certification certification, Instant now) {
        return new CertificationVerificationResponse(
                certification.getId(),
                certification.getInspectionId(),
                certification.getLevel(),
                certification.getStatus(),
                certification.isActiveAt(now),
                certification.getIssuedAt(),
                certification.getValidUntil(),
                trustSealPort != null && trustSealPort.isResolvable()
                        ? trustSealPort.get().find(certification.getListingId()).orElse(null)
                        : null);
    }
}
