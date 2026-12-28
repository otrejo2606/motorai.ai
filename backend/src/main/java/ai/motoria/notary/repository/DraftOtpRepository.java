package ai.motoria.notary.repository;

import ai.motoria.notary.domain.*;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence only (add-modulo-notarios). Fixed query fragments with named parameters. */
@ApplicationScoped
public class DraftOtpRepository implements PanacheRepositoryBase<DraftOtp, UUID> {

    public Optional<DraftOtp> findOpen(UUID transferId, TransferParty party) {
        return find("transferId = :transfer and party = :party and consumedAt is null and closedAt is null",
                Sort.descending("lastSentAt"), Parameters.with("transfer", transferId).and("party", party))
                .firstResultOptional();
    }

    /** Same as {@link #findOpen} with a row lock: two verifications of one challenge run one after the other. */
    public Optional<DraftOtp> findOpenForUpdate(UUID transferId, TransferParty party) {
        return find("transferId = :transfer and party = :party and consumedAt is null and closedAt is null",
                Sort.descending("lastSentAt"), Parameters.with("transfer", transferId).and("party", party))
                .withLock(LockModeType.PESSIMISTIC_WRITE)
                .firstResultOptional();
    }

    /** Challenges of a party since a moment (limits new challenges after a locked one). */
    public long countSince(UUID transferId, TransferParty party, java.time.Instant since) {
        return count("transferId = :transfer and party = :party and createdAt >= :since",
                Parameters.with("transfer", transferId).and("party", party).and("since", since));
    }

    public List<DraftOtp> listOpen(UUID transferId) {
        return list("transferId = :transfer and consumedAt is null and closedAt is null",
                Parameters.with("transfer", transferId));
    }
}
