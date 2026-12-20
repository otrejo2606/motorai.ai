package ai.motoria.verification.dto;

import ai.motoria.verification.domain.VerificationLevel;
import ai.motoria.verification.domain.VerificationStatus;
import ai.motoria.verification.domain.VerificationVerdict;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Views of the verification orders (add-orden-verificacion). Contact data is only in the backoffice view; the shared
 * report never carries personal data.
 */
public final class VerificationViews {

    private VerificationViews() {
    }

    /** Price of a level from the configuration; {@code available} false when it is not offered. */
    public record Offer(VerificationLevel level, BigDecimal price, String currency, boolean available) {
    }

    public record Offers(boolean available, List<Offer> levels, String consentVersion) {
    }

    /**
     * Order as the requester sees it.
     *
     * @param checkoutUrl where to pay while PENDING_PAYMENT
     * @param shareActive a share link of the report is valid now (the link itself is only shown when created)
     */
    public record Order(
            UUID id,
            String code,
            String plate,
            String listingUrl,
            VerificationLevel level,
            BigDecimal amount,
            String currency,
            VerificationStatus status,
            UUID chargeId,
            String checkoutUrl,
            Instant createdAt,
            Instant paidAt,
            Instant deliveredAt,
            Instant closedAt,
            String closeReason,
            boolean shareActive,
            Instant reportExpiresAt) {
    }

    /** Order in the backoffice tray. */
    public record BackofficeOrder(
            UUID id,
            String code,
            String plate,
            String countryCode,
            String listingUrl,
            VerificationLevel level,
            BigDecimal amount,
            String currency,
            VerificationStatus status,
            UUID requesterId,
            String contactName,
            String contactPhone,
            String contactEmail,
            boolean ownerConsent,
            String consentVersion,
            UUID chargeId,
            String assignedTo,
            UUID partnerId,
            String partnerName,
            UUID vehicleId,
            String registryAnswer,
            Instant registryCheckedAt,
            UUID inspectionId,
            String aiSummary,
            String mechanicalSummary,
            String conclusion,
            VerificationVerdict verdict,
            String missingForDelivery,
            Instant createdAt,
            Instant paidAt,
            Instant deliveredAt,
            Instant closedAt,
            String closeReason,
            Instant updatedAt) {
    }

    /** Link to share the delivered report, shown once: only its hash is stored. */
    public record ShareLink(String token, String path, Instant expiresAt) {
    }

    public record RegistryAttribute(String key, String value) {
    }

    /**
     * Registry section of the report.
     *
     * @param status REGISTRY_VERIFIED, REGISTRY_IN_REVIEW, REGISTRY_PENDING or REGISTRY_REJECTED; null without data
     */
    public record RegistrySection(String answer, String status, boolean transferBlocked, String transferBlockReason,
                                  Instant checkedAt, List<RegistryAttribute> attributes) {
    }

    public record PartnerSection(String name, String province) {
    }

    /** The delivered report (read only); the same view for the requester and the shared link. */
    public record Report(
            String code,
            String plate,
            VerificationLevel level,
            Instant deliveredAt,
            Instant expiresAt,
            RegistrySection registry,
            String aiSummary,
            String mechanicalSummary,
            PartnerSection partner,
            UUID inspectionId,
            String conclusion,
            VerificationVerdict verdict) {
    }
}
