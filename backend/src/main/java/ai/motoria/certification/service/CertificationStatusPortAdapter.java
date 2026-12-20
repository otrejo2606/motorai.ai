package ai.motoria.certification.service;

import ai.motoria.certification.repository.CertificationRepository;
import ai.motoria.common.port.CertificationSnapshot;
import ai.motoria.common.port.CertificationStatusPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of the shared {@link CertificationStatusPort} owned by the certification module.
 */
@ApplicationScoped
public class CertificationStatusPortAdapter implements CertificationStatusPort {

    @Inject
    CertificationRepository certificationRepository;

    @Override
    @Transactional
    public Optional<CertificationSnapshot> findByInspection(UUID inspectionId) {
        return certificationRepository.findByInspection(inspectionId).map(CertificationStatusPortAdapter::snapshot);
    }

    @Override
    @Transactional
    public Optional<CertificationSnapshot> findCurrentByListing(UUID listingId) {
        return certificationRepository.listActiveByListing(listingId).stream()
                .max(java.util.Comparator.comparing(ai.motoria.certification.domain.Certification::getValidUntil))
                .map(CertificationStatusPortAdapter::snapshot);
    }

    private static CertificationSnapshot snapshot(ai.motoria.certification.domain.Certification certification) {
        return new CertificationSnapshot(
                        certification.getId(),
                        certification.getInspectionId(),
                        certification.getListingId(),
                        certification.getLevel().name(),
                        certification.getStatus().name(),
                        certification.getIssuedAt(),
                        certification.getValidUntil());
    }
}
