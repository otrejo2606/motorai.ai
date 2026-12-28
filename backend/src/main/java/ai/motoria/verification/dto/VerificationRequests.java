package ai.motoria.verification.dto;

import ai.motoria.verification.domain.VerificationLevel;
import ai.motoria.verification.domain.VerificationVerdict;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Requests of the verification orders (add-orden-verificacion).
 */
public final class VerificationRequests {

    private VerificationRequests() {
    }

    /**
     * @param acceptedPrice the price the person saw; compared with the configured one (never charged from the client)
     * @param ownerConsent  the owner authorized the in-person review; required for FULL
     * @param listingCode   «MOT-2587» of a Motoria listing (add-plan-maestro-comercial D2): the plate is taken from the
     *                      listing, so the person does not type it; {@code plate} may then be empty
     */
    public record CreateOrder(
            @Size(max = 20) String plate,
            @Size(max = 500) String listingUrl,
            @NotNull VerificationLevel level,
            @NotNull @DecimalMin("0.01") BigDecimal acceptedPrice,
            @NotBlank @Size(max = 120) String contactName,
            @NotBlank @Size(max = 30) String contactPhone,
            @Size(max = 254) String contactEmail,
            boolean ownerConsent,
            @Size(max = 14) String listingCode) {

        /** Without the listing code (the form of «Verificar otro carro»). */
        public CreateOrder(String plate, String listingUrl, VerificationLevel level, BigDecimal acceptedPrice,
                           String contactName, String contactPhone, String contactEmail, boolean ownerConsent) {
            this(plate, listingUrl, level, acceptedPrice, contactName, contactPhone, contactEmail, ownerConsent, null);
        }
    }

    public record AssignPartner(@NotNull UUID partnerId) {
    }

    /** Inspection done for this vehicle (by the partner or on a Motoria listing); null removes the link. */
    public record LinkInspection(UUID inspectionId) {
    }

    public record SaveResults(
            @Size(max = 2000) String aiSummary,
            @Size(max = 2000) String mechanicalSummary,
            @Size(max = 2000) String conclusion,
            VerificationVerdict verdict) {
    }

    public record Refund(@NotBlank @Size(max = 300) String reason) {
    }
}
