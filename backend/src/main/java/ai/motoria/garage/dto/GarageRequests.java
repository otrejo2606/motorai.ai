package ai.motoria.garage.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Requests of «Mi Garaje» (add-mi-garaje). */
public final class GarageRequests {

    private GarageRequests() {
    }

    /**
     * A car of the garage. Make and model come from the catalog (codes) or, when they are not in the list, as text.
     */
    public record SaveCar(
            @NotBlank @Size(max = 20) String plate,
            @Size(max = 120) String makeCode,
            @Size(max = 160) String modelCode,
            @Size(max = 80) String brand,
            @Size(max = 120) String model,
            @Min(1950) @Max(2100) Integer modelYear,
            @Size(max = 40) String nickname,
            @Min(0) @Max(2_000_000) Integer mileage,
            @Size(max = 20) String tireSize) {

        /** Without the tire size (add-marketplace-accesorios added it at the end). */
        public SaveCar(String plate, String makeCode, String modelCode, String brand, String model, Integer modelYear,
                       String nickname, Integer mileage) {
            this(plate, makeCode, modelCode, brand, model, modelYear, nickname, mileage, null);
        }
    }

    /** The expiry date of the policy as the owner declares it, and the insurer (free text, optional). */
    public record SaveInsurance(
            @NotNull LocalDate expiresOn,
            @Size(max = 80) String insurer) {
    }

    /** Accept (with the version of the text shown) or withdraw the permission for reminders. */
    public record ReminderConsentChange(
            boolean granted,
            @Size(max = 20) String textVersion) {
    }

    /** Backoffice: the policy checked against the issued document. */
    public record VerifyInsurance(
            @NotBlank @Size(max = 60) String policyNumber,
            @NotNull LocalDate startsOn,
            @NotNull LocalDate expiresOn,
            @Size(max = 80) String insurer,
            boolean documentReviewed) {
    }
}
