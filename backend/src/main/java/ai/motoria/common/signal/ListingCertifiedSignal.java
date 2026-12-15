package ai.motoria.common.signal;

import java.util.UUID;

/**
 * A partner-workshop certificate was applied to a listing (add-captacion-mercado D8): it includes a featured
 * placement. Fired in the transaction that applies the certificate.
 *
 * @param level PARTNER_INSPECTED or MOTORIA_CERTIFIED
 */
public record ListingCertifiedSignal(UUID listingId, UUID sellerId, String level) {
}
