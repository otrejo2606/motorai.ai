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
public class TransferFeeChargeRepository implements PanacheRepositoryBase<TransferFeeCharge, UUID> {

    public List<TransferFeeCharge> listByTransfer(UUID transferId) {
        return list("transferId", Sort.ascending("createdAt").and("id"), transferId);
    }

    public Optional<TransferFeeCharge> findPending(UUID transferId, TransferParty party) {
        return find("transferId = :transfer and party = :party and status = :status",
                Parameters.with("transfer", transferId).and("party", party).and("status", TransferFeeCharge.PENDING))
                .firstResultOptional();
    }
}
