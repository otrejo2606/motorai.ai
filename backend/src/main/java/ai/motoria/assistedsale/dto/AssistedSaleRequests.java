package ai.motoria.assistedsale.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Requests of the assisted sale (add-plan-maestro-comercial D6). */
public final class AssistedSaleRequests {

    private AssistedSaleRequests() {
    }

    /**
     * @param termsVersion version the seller read (rejected when the terms changed meanwhile)
     * @param accepted     the seller accepts the terms
     */
    public record Create(@NotNull UUID listingId, @NotBlank @Size(max = 20) String termsVersion, boolean accepted) {
    }

    public record Cancel(@NotBlank @Size(max = 300) String reason) {
    }

    /** A buyer introduced by Motoria; {@code priorContact}: the seller documented a previous contact (not attributable). */
    public record AddLead(@NotBlank @Size(max = 120) String name,
                          @NotBlank @Size(max = 30) String phone,
                          @NotNull LocalDate introducedOn,
                          boolean priorContact,
                          @Size(max = 300) String note) {
    }

    /**
     * Confirmed closing.
     *
     * @param buyerLeadId   attributed buyer; null when the seller sold outside the service (0 %)
     * @param closedOn      date of the sale (signature or transfer); today when null
     * @param priorFilePaid the seller paid a verification of this car outside the portal (adds the credit)
     */
    public record Close(@NotNull @DecimalMin("0.01") BigDecimal finalPrice,
                        @NotNull @Pattern(regexp = "CRC|USD") String currency,
                        @NotBlank @Size(max = 1000) String evidence,
                        UUID buyerLeadId,
                        LocalDate closedOn,
                        boolean priorFilePaid) {
    }
}
