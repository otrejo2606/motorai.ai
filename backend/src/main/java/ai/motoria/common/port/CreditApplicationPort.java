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
     * Whether the bank reported a loan with insurance included for this buyer and car (add-estudio-crediticio D14):
     * true when the moment falls in the attribution window of that credit request. With {@code listingId} null (a car
     * not bought on Motoria) any such loan of the buyer counts.
     */
    boolean loanIncludesInsurance(UUID buyerId, UUID listingId, Instant at);

    /**
     * @param status          SENT, IN_REVIEW, PREAPPROVED, DECLINED, WITHDRAWN, FORMALIZED or CANCELLED
     * @param motCode         the MOT code of the request (the mirror reuses it when it is free)
     * @param disbursedAmount with FORMALIZED, the amount the bank disbursed (loan currency)
     */
    record CreditApplicationSnapshot(UUID id, UUID buyerId, UUID listingId, UUID bankId, String bankName,
                                     String status, BigDecimal loanAmount, String currency, String vehicleTitle,
                                     Integer vehicleYear, Instant createdAt, String motCode,
                                     BigDecimal disbursedAmount, boolean includesInsurance) {

        public CreditApplicationSnapshot(UUID id, UUID buyerId, UUID listingId, UUID bankId, String bankName,
                                         String status, BigDecimal loanAmount, String currency, String vehicleTitle,
                                         Integer vehicleYear, Instant createdAt) {
            this(id, buyerId, listingId, bankId, bankName, status, loanAmount, currency, vehicleTitle, vehicleYear,
                    createdAt, null, null, false);
        }
    }
}
