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
public class DeedDraftRepository implements PanacheRepositoryBase<DeedDraft, UUID> {

    public List<DeedDraft> listByTransfer(UUID transferId) {
        return list("transferId", Sort.ascending("version"), transferId);
    }

    public Optional<DeedDraft> findVersion(UUID transferId, int version) {
        return find("transferId = :transfer and version = :version",
                Parameters.with("transfer", transferId).and("version", version)).firstResultOptional();
    }

    public Optional<DeedDraft> findLatest(UUID transferId) {
        return find("transferId", Sort.descending("version"), transferId).firstResultOptional();
    }
}
