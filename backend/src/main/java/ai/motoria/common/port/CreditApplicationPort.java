package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Implemented by {@code financing} (add-respaldo-aliados, design D3): the credit requests of add-estudio-crediticio as
 * the coverage module mirrors them, so a financing request to a partner is linked to the existing one, never duplicated.
 */
public interface CreditApplicationPort {

    List<CreditApplicationSnapshot> forBuyer(UUID buyerId);

    /** Requests created since this moment (for the mirror job), oldest first, at most {@code limit}. */
    List<CreditApplicationSnapshot> createdSince(Instant since, int limit);

    /**
     * @param status SENT, IN_REVIEW, PREAPPROVED, DECLINED or WITHDRAWN
     */
    record CreditApplicationSnapshot(UUID id, UUID buyerId, UUID listingId, UUID bankId, String bankName,
                                     String status, BigDecimal loanAmount, String currency, String vehicleTitle,
                                     Integer vehicleYear, Instant createdAt) {
    }
}
