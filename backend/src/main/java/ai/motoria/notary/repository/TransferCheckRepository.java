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
public class TransferCheckRepository implements PanacheRepositoryBase<TransferCheck, UUID> {

    public List<TransferCheck> listByTransfer(UUID transferId) {
        return list("transferId", Sort.ascending("kind"), transferId);
    }
}
