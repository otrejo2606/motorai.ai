package ai.motoria.coverage.repository;

import ai.motoria.coverage.domain.Contract;
import ai.motoria.coverage.domain.ContractStatus;
import ai.motoria.coverage.domain.CoverageProduct;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ContractRepository implements PanacheRepositoryBase<Contract, UUID> {

    public List<Contract> forHolder(UUID holderId) {
        return list("holderId", Sort.descending("startsAt"), holderId);
    }

    public Optional<Contract> findByRequest(UUID requestId) {
        return find("requestId", requestId).firstResultOptional();
    }

    /** Policies that can be shown in force: active, within dates, with document and verified dates (design D13). */
    public long countEvidencedPolicies(Instant now) {
        return count("product = ?1 and status = ?2 and startsAt <= ?3 and endsAt > ?3 and documentUrl is not null"
                + " and datesVerifiedAt is not null", CoverageProduct.INSURANCE, ContractStatus.ACTIVE, now);
    }

    /** Warranties really in force for these listings (the listing seal; never a warranty that only «would» apply). */
    public List<Contract> activeWarrantiesForListings(Collection<UUID> listingIds, Instant now) {
        if (listingIds.isEmpty()) {
            return List.of();
        }
        return list("product = ?1 and status = ?2 and startsAt <= ?3 and endsAt > ?3 and listingId in ?4",
                Sort.descending("endsAt"), CoverageProduct.WARRANTY, ContractStatus.ACTIVE, now, listingIds);
    }
}
