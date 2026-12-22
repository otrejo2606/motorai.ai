package ai.motoria.notary.repository;

import ai.motoria.notary.domain.*;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence only (add-modulo-notarios). Fixed query fragments with named parameters. */
@ApplicationScoped
public class DraftAcceptanceRepository implements PanacheRepositoryBase<DraftAcceptance, UUID> {

    public List<DraftAcceptance> listByTransfer(UUID transferId) {
        return list("transferId", Sort.ascending("acceptedAt").and("id"), transferId);
    }

    public List<DraftAcceptance> listValid(UUID transferId) {
        return list("transferId = :transfer and invalidatedAt is null", Parameters.with("transfer", transferId));
    }
}
