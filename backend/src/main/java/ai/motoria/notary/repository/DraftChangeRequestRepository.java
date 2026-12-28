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
public class DraftChangeRequestRepository implements PanacheRepositoryBase<DraftChangeRequest, UUID> {

    public List<DraftChangeRequest> listByTransfer(UUID transferId) {
        return list("transferId", Sort.descending("createdAt").and("id"), transferId);
    }
}
