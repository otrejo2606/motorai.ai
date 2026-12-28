package ai.motoria.partner.dto;

import ai.motoria.partner.domain.PartnerKind;
import ai.motoria.partner.domain.PartnerOffering;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * Body of POST /partners (registration) and PUT /admin/partners/{id}. Times are local times of the partner
 * (HH:mm); province uses the listing catalog codes (SAN_JOSE, ALAJUELA, ...). {@code services} (inspection offerings)
 * may be empty only for the kinds that sell car services only (add-servicios-carro); the domain checks it.
 */
public record PartnerProfileRequest(
        @NotBlank @Size(max = 200) String legalName,
        @NotBlank @Pattern(regexp = "[0-9A-Za-z-]{6,40}") String legalId,
        @NotNull PartnerKind kind,
        @NotBlank @Pattern(regexp = "[A-Z]{2}") String countryCode,
        @NotBlank @Pattern(regexp = "[A-Z_]{2,40}") String province,
        @NotBlank @Size(max = 300) String address,
        @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
        @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
        @Min(30) @Max(2000) Integer geofenceRadiusMeters,
        @NotBlank @Pattern(regexp = "[0-9+ ]{8,20}") String phone,
        @NotBlank @Email @Size(max = 200) String email,
        @NotNull @Size(max = 2) List<@NotNull PartnerOffering> services,
        @NotNull @Min(1) @Max(200) Integer dailyCapacity,
        @NotNull @Min(1) @Max(20) Integer bays,
        @NotNull @Min(15) @Max(480) Integer slotMinutes,
        @NotNull LocalTime openingTime,
        @NotNull LocalTime closingTime,
        @NotEmpty @Size(max = 7) List<@NotNull DayOfWeek> workingDays) {
}
