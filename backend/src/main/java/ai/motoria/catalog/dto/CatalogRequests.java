package ai.motoria.catalog.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Bodies of the ADMIN endpoints of the catalog (add-catalogo-vehiculos, design D7). Codes are never sent for a new
 * entry: the service computes them from the name (VehicleCatalogCodes), the same way as OMNIA.
 */
public final class CatalogRequests {

    private CatalogRequests() {
    }

    public record CreateMake(
            @NotBlank @Size(max = 80) String name,
            @NotEmpty @Size(max = 5) List<@NotBlank @Size(max = 12) String> vehicleTypes) {
    }

    public record CreateModel(
            @NotBlank @Size(max = 40) String makeCode,
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 12) String vehicleType) {
    }

    public record CreateVersion(
            @NotBlank @Size(max = 120) String modelCode,
            @NotBlank @Size(max = 120) String name,
            @NotNull @Min(1900) @Max(2100) Integer yearFrom,
            @Min(1900) @Max(2100) Integer yearTo,
            @Size(max = 30) String bodyType,
            @Size(max = 12) String fuelType,
            @Min(1) @Max(20000) Integer displacementCc,
            @Size(max = 6) String driveType,
            @Size(max = 12) String transmission,
            @Min(0) @Max(9) Integer doors) {
    }

    /** New name; the code does not change. */
    public record Rename(@NotBlank @Size(max = 120) String name) {
    }

    public record SetActive(@NotNull Boolean active) {
    }

    /**
     * CSV text of versions with the header {@code model_code,name,year_from,year_to,body_type,fuel_type,
     * displacement_cc,drive_type,transmission,doors}; {@code dryRun} only validates.
     */
    public record ImportVersions(
            @NotBlank @Size(max = 2000000) String csv,
            boolean dryRun) {
    }

    /**
     * Decision on a pending name.
     *
     * @param decision    APPROVED (create it in the catalog), MAPPED (alias of {@code code}) or REJECTED
     * @param code        existing code of the same level, required for MAPPED
     * @param name        name of the new entry for APPROVED; the received text when blank
     * @param vehicleType type of a new make or model for APPROVED; AUTOMOVIL when blank
     * @param yearFrom    first year of a new version for APPROVED; the year of the listing when null
     */
    public record DecidePending(
            @NotBlank @Size(max = 10) String decision,
            @Size(max = 160) String code,
            @Size(max = 120) String name,
            @Size(max = 12) String vehicleType,
            @Min(1900) @Max(2100) Integer yearFrom,
            @Size(max = 500) String note) {
    }

    /**
     * add-logos-marcas: a make logo (SVG, PNG or WEBP of at most 200 KB) in base64, with or without the data: prefix.
     * 200 KB in base64 are about 273 000 characters.
     */
    public record UploadLogo(@Size(max = 200) String fileName, @NotBlank @Size(max = 300_000) String contentBase64) {
    }

    /** add-logos-marcas: shows or withdraws the logo of a make in the portal. */
    public record SetLogoEnabled(@NotNull Boolean enabled) {
    }
}
