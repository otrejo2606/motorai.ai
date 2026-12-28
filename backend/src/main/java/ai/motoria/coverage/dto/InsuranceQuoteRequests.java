package ai.motoria.coverage.dto;

import ai.motoria.coverage.domain.CostaRicaProvince;
import ai.motoria.coverage.domain.DeductiblePreference;
import ai.motoria.coverage.domain.HolderIdType;
import ai.motoria.coverage.domain.InsuranceCoverage;
import ai.motoria.coverage.domain.InsuredVehicleType;
import ai.motoria.coverage.domain.RequestOrigin;
import ai.motoria.coverage.domain.VehicleUse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Bodies of the online insurance quote (add-respaldo-aliados, design D14). */
public final class InsuranceQuoteRequests {

    private InsuranceQuoteRequests() {
    }

    /**
     * The quote: where it was asked from (listing, reports or «Mi Garaje»), the vehicle, the policyholder, the coverages
     * and the deductible, with the explicit consent to send the data to Broker Nexus and to the broker (GSI).
     */
    public record CreateQuote(
            @NotNull RequestOrigin origin,
            UUID listingId,
            UUID verificationOrderId,
            @Size(max = 100) String reportToken,
            UUID inspectionId,
            @NotNull @Valid QuoteVehicle vehicle,
            @NotNull @Valid QuoteHolder holder,
            @NotEmpty @Size(max = 4) Set<@NotNull InsuranceCoverage> coverages,
            @NotNull DeductiblePreference deductible,
            boolean consentAccepted,
            @Size(max = 20) String consentVersion) {
    }

    public record QuoteVehicle(
            @NotBlank @Size(max = 12) String plate,
            @NotBlank @Size(max = 80) String brand,
            @NotBlank @Size(max = 80) String model,
            @NotNull @Min(1950) @Max(2100) Integer year,
            @NotNull InsuredVehicleType type,
            @NotNull VehicleUse use,
            @NotNull @DecimalMin("1") @DecimalMax("9999999999") BigDecimal insuredValue,
            @NotNull @Pattern(regexp = "CRC|USD") String currency) {
    }

    public record QuoteHolder(
            @NotBlank @Size(max = 160) String name,
            @NotNull HolderIdType idType,
            @NotBlank @Size(max = 20) String idNumber,
            @NotNull @Past LocalDate birthDate,
            @NotNull CostaRicaProvince province,
            @NotBlank @Size(max = 20) String phone,
            @NotBlank @Email @Size(max = 160) String email) {
    }

    /** Backoffice, manual adapter: the options the broker sent. */
    public record LoadOptions(
            @NotEmpty @Size(max = 6) List<@NotNull @Valid OptionInput> options,
            @Size(max = 80) String externalReference) {
    }

    public record OptionInput(
            @NotBlank @Size(max = 120) String insurer,
            @Size(max = 120) String product,
            @NotNull @DecimalMin("0.01") @DecimalMax("9999999999") BigDecimal annualPremium,
            @NotNull @DecimalMin("0.01") @DecimalMax("9999999999") BigDecimal monthlyPremium,
            @NotNull @Pattern(regexp = "CRC|USD") String currency,
            @NotEmpty Set<@NotNull InsuranceCoverage> coverages,
            @NotBlank @Size(max = 200) String deductible,
            @Size(max = 1000) String conditions,
            @NotNull LocalDate validUntil) {
    }

    /** Backoffice: the broker could not quote. */
    public record FailQuote(@NotBlank @Size(max = 500) String reason) {
    }
}
