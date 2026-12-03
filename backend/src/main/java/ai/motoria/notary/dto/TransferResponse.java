package ai.motoria.notary.dto;

import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A transfer for a party, the assigned notary or the backoffice (add-citas-y-compraventa, design D7 and D8).
 * <ul>
 *     <li>{@code viewerRole}: BUYER, SELLER, NOTARY or MOTORIA.</li>
 *     <li>{@code buyerContact} and {@code sellerContact}: the notary sees a party's contact only while that party's
 *     consent is in force; the backoffice sees both; the parties never get them here.</li>
 *     <li>{@code notary}: the professional data of the assigned notary, null until assigned.</li>
 *     <li>{@code allowedMoves}: states the assigned notary may move to; empty for everyone else.</li>
 *     <li>{@code consentVersion}: current version of the consent text the portal must show.</li>
 * </ul>
 */
public record TransferResponse(
        UUID id,
        UUID listingId,
        String listingTitle,
        UUID appointmentId,
        TransferStatus status,
        TransferParty requestedByParty,
        TransferCostPayer costPayer,
        BigDecimal listingPrice,
        String listingCurrency,
        String viewerRole,
        TransferNotaryResponse notary,
        Instant scheduledAt,
        String statusNote,
        String cancellationReason,
        TransferConsentResponse buyerConsent,
        TransferConsentResponse sellerConsent,
        TransferContactResponse buyerContact,
        TransferContactResponse sellerContact,
        List<TransferStatus> allowedMoves,
        String consentVersion,
        Instant statusChangedAt,
        Instant createdAt) {
}
