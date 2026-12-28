package ai.motoria.parts.dto;

import ai.motoria.parts.domain.DriveRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Requests of «Accesorios para su carro» in the backoffice (add-accesorios-compatibles). */
public final class FitRequests {

    private FitRequests() {
    }

    /** Wheel data of a catalog model and years; {@code boltPattern} like «6x139.7». */
    public record SaveWheelSpec(
            @NotBlank @Size(max = 120) String make,
            @NotBlank @Size(max = 160) String model,
            @NotNull @Min(1950) @Max(2100) Integer yearFrom,
            @NotNull @Min(1950) @Max(2100) Integer yearTo,
            @NotBlank @Size(max = 12) String boltPattern,
            @DecimalMin("40") @DecimalMax("200") BigDecimal centerBoreMm,
            @Min(-80) @Max(80) Integer offsetMin,
            @Min(-80) @Max(80) Integer offsetMax,
            @Size(max = 16) String drivetrain,
            @Size(max = 30) String bodyType,
            @Size(max = 12) String tireSize) {
    }

    public record KitItem(@NotNull UUID offerId, @Min(1) @Max(20) int quantity) {
    }

    public record SaveKit(
            @NotBlank @Size(max = 80) String name,
            @Size(max = 300) String description,
            @DecimalMin("0") @DecimalMax("25") BigDecimal discountPct,
            boolean active,
            DriveRequirement targetDrive,
            @Size(max = 12) List<@Size(max = 30) String> targetBodyTypes,
            @Size(max = 120) String targetMake,
            @Size(max = 160) String targetModel,
            @Min(1950) @Max(2100) Integer yearFrom,
            @Min(1950) @Max(2100) Integer yearTo,
            @NotNull @Size(max = 12) List<@Valid @NotNull KitItem> items,
            @Min(0) @Max(9999) int sortOrder,
            @Size(max = 6) List<@NotNull UUID> services) {

        /** A kit of products only. */
        public SaveKit(String name, String description, BigDecimal discountPct, boolean active,
                       DriveRequirement targetDrive, List<String> targetBodyTypes, String targetMake,
                       String targetModel, Integer yearFrom, Integer yearTo, List<KitItem> items, int sortOrder) {
            this(name, description, discountPct, active, targetDrive, targetBodyTypes, targetMake, targetModel,
                    yearFrom, yearTo, items, sortOrder, List.of());
        }

        /** A kit needs at least one product or (a mixed pack, add-servicios-carro) one service. */
        @AssertTrue(message = "items")
        public boolean isNotEmpty() {
            return items != null && !items.isEmpty() || services != null && !services.isEmpty();
        }
    }
}
