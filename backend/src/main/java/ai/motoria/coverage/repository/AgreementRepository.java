package ai.motoria.coverage.repository;

import ai.motoria.coverage.domain.Agreement;
import ai.motoria.coverage.domain.CoverageProduct;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class AgreementRepository implements PanacheRepositoryBase<Agreement, UUID> {

    public List<Agreement> forPartner(UUID partnerId) {
        return list("partnerId", Sort.descending("validFrom"), partnerId);
    }

    /** The agreement in force for this partner and product at this moment (the latest one when several overlap). */
    public Optional<Agreement> inForce(UUID partnerId, CoverageProduct product, Instant at) {
        return list("partnerId = ?1 and product = ?2 and active = true", Sort.descending("validFrom"), partnerId, product)
                .stream().filter(agreement -> agreement.inForceAt(at)).findFirst();
    }
}
