package ai.motoria.catalog.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Responses of the catalog endpoints (add-catalogo-vehiculos). Enumerations travel as their code; brand and model names
 * are never translated.
 */
public final class CatalogViews {

    private CatalogViews() {
    }

    /**
     * A make of the catalog.
     *
     * @param logoUrl     add-logos-marcas: public URL of the logo. The public reads carry it only while the logo is
     *                    enabled; the ADMIN list carries it whenever there is a file
     * @param logoType    SVG, PNG or WEBP; null when {@code logoUrl} is null
     * @param logoEnabled whether the portal shows the logo; only in the ADMIN list (null in the public reads)
     */
    public record MakeView(
            String code,
            String name,
            String manufacturerCode,
            List<String> vehicleTypes,
            String source,
            boolean active,
            String logoUrl,
            String logoType,
            Boolean logoEnabled) {

        public MakeView(String code, String name, String manufacturerCode, List<String> vehicleTypes, String source,
                        boolean active) {
            this(code, name, manufacturerCode, vehicleTypes, source, active, null, null, null);
        }
    }

    public record ModelView(
            String code,
            String makeCode,
            String name,
            String vehicleType,
            String source,
            boolean active) {
    }

    public record VersionView(
            String code,
            String modelCode,
            String name,
            int yearFrom,
            Integer yearTo,
            String bodyType,
            String fuelType,
            Integer displacementCc,
            String driveType,
            String transmission,
            Integer doors,
            String source,
            boolean active) {
    }

    /**
     * What the VIN says about the make (design D6). Only a suggestion: it never blocks a listing.
     *
     * @param valid          the VIN has 17 valid characters
     * @param checkDigitOk   check digit of 49 CFR 565.15; null when the VIN is not valid (optional outside America)
     * @param countryName    country of the manufacturer as vPIC publishes it (its address, not the WMI)
     * @param countryCode    ISO 3166-1 alpha-2 country of the WMI (ISO 3780); null when the range is not certain
     * @param makes          active makes of the manufacturer of the WMI; empty when the WMI is unknown
     * @param makeConsistent whether the {@code make} asked for is among {@code makes}; null when no make was asked or
     *                       the WMI is unknown
     */
    public record VinSuggestionView(
            String vin,
            boolean valid,
            Boolean checkDigitOk,
            String region,
            String wmi,
            String manufacturerCode,
            String manufacturerName,
            String countryName,
            String countryCode,
            String vehicleType,
            List<MakeView> makes,
            Boolean makeConsistent) {
    }

    public record PendingView(
            UUID id,
            String level,
            String proposedCode,
            String parentCode,
            String rawText,
            Integer modelYear,
            String origin,
            String suggestedCode,
            String status,
            String resolvedCode,
            String decidedBy,
            Instant decidedAt,
            String decisionNote,
            long listingCount,
            Instant createdAt) {
    }

    /** One rejected line of a CSV import; {@code line} counts from 1 with the header as line 1. */
    public record ImportError(int line, String field, String code, String message) {
    }

    /**
     * Result of a CSV import of versions.
     *
     * @param dryRun  true when nothing was written (validation only)
     * @param rows    data lines read (without the header)
     * @param created versions created (or that would be created on a dry run)
     * @param skipped lines left out because the version already exists
     * @param errors  lines rejected, with the reason
     */
    public record ImportReport(boolean dryRun, int rows, int created, int skipped, List<ImportError> errors) {
    }
}
