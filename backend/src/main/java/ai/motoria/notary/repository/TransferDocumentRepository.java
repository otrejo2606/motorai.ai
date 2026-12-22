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
public class TransferDocumentRepository implements PanacheRepositoryBase<TransferDocument, UUID> {

    /** Current documents (not superseded), oldest first. */
    public List<TransferDocument> listCurrent(UUID transferId) {
        return list("transferId = :transfer and supersededAt is null", Sort.ascending("uploadedAt").and("id"),
                Parameters.with("transfer", transferId));
    }

    public Optional<TransferDocument> findCurrent(UUID transferId, CaseDocumentType type, String party) {
        return find("transferId = :transfer and documentType = :type and party = :party and supersededAt is null",
                Parameters.with("transfer", transferId).and("type", type).and("party", party)).firstResultOptional();
    }
}
