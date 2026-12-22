package ai.motoria.highend.repository;

import ai.motoria.highend.domain.SpecialistAppraisal;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class SpecialistAppraisalRepository implements PanacheRepositoryBase<SpecialistAppraisal, UUID> {

    public Optional<SpecialistAppraisal> latest(UUID listingId) {
        return find("listingId", Sort.descending("appraisedOn").and("createdAt", Sort.Direction.Descending), listingId)
                .firstResultOptional();
    }
}
