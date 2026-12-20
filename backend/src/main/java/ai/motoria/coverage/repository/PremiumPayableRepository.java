package ai.motoria.coverage.repository;

import ai.motoria.coverage.domain.PremiumPayable;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class PremiumPayableRepository implements PanacheRepositoryBase<PremiumPayable, UUID> {

    public Optional<PremiumPayable> forIncludedWarranty(UUID includedWarrantyId) {
        return find("includedWarrantyId", includedWarrantyId).firstResultOptional();
    }
}
