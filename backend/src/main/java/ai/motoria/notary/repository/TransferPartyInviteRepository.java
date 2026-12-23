package ai.motoria.notary.repository;

import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferPartyInvite;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence only. Fixed query fragments with named parameters (add-tramite-notarial-externo).
 */
@ApplicationScoped
public class TransferPartyInviteRepository implements PanacheRepositoryBase<TransferPartyInvite, UUID> {

    public List<TransferPartyInvite> listByTransfer(UUID transferId) {
        return list("transferId = :transfer", Sort.ascending("party"), Parameters.with("transfer", transferId));
    }

    public Optional<TransferPartyInvite> findByParty(UUID transferId, TransferParty party) {
        return find("transferId = :transfer and party = :party",
                Parameters.with("transfer", transferId).and("party", party)).firstResultOptional();
    }

    public Optional<TransferPartyInvite> findByTokenHash(String tokenHash) {
        return find("tokenHash = :hash", Parameters.with("hash", tokenHash)).firstResultOptional();
    }

    /** With a row lock held until the end of the transaction: one invitation links one account. */
    public Optional<TransferPartyInvite> findByTokenHashForUpdate(String tokenHash) {
        return find("tokenHash = :hash", Parameters.with("hash", tokenHash))
                .withLock(LockModeType.PESSIMISTIC_WRITE).firstResultOptional();
    }
}
