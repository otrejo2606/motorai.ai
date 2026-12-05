package ai.motoria.certification.repository;

import ai.motoria.certification.domain.Certification;
import ai.motoria.certification.domain.CertificationStatus;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class CertificationRepository implements PanacheRepositoryBase<Certification, UUID> {

    public Optional<Certification> findByInspection(UUID inspectionId) {
        return find("inspectionId", inspectionId).firstResultOptional();
    }

    public List<Certification> listActiveByListing(UUID listingId) {
        return list("listingId = :listing and status = :status",
                Parameters.with("listing", listingId).and("status", CertificationStatus.ACTIVE));
    }

    public List<Certification> listExpired(Instant now, int limit) {
        return find("status = :status and validUntil <= :now", Sort.ascending("validUntil"),
                Parameters.with("status", CertificationStatus.ACTIVE).and("now", now))
                .page(0, limit)
                .list();
    }
}
