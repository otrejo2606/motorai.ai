package ai.motoria.listing.dto;

import ai.motoria.listing.domain.Fuel;
import ai.motoria.listing.domain.Province;
import ai.motoria.listing.domain.Transmission;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Bringing listings from elsewhere (add-captacion-mercado D6): pasted text and the dealer CSV. */
public final class ListingImportViews {

    private ListingImportViews() {
    }

    public record ParseRequest(@NotNull @Size(max = 8000) String text) {
    }

    /** What could be read from the pasted text; the seller reviews it before anything is stored. */
    public record ParsedListing(
            String brand,
            String model,
            Integer year,
            BigDecimal price,
            String currency,
            Integer mileage,
            Transmission transmission,
            Fuel fuel,
            Province province,
            Boolean negotiable,
            String title,
            String description,
            List<String> warnings) {
    }

    /**
     * Result of one CSV row. A failed row says exactly what to fix: {@code field} is the CSV column, {@code reason} a
     * stable code (REQUIRED, NOT_A_NUMBER, OUT_OF_RANGE, UNKNOWN_VALUE, TOO_LONG) and {@code value} what the file
     * had. {@code warnings} (CANTON_MISSING, CANTON_UNKNOWN) never stop the row: the draft is created without canton.
     */
    public record ImportRow(int row, String plate, String status, UUID listingId, String errorCode, String message,
                            String field, String reason, String value, List<String> warnings) {

        public ImportRow(int row, String plate, String status, UUID listingId, String errorCode, String message) {
            this(row, plate, status, listingId, errorCode, message, null, null, null, List.of());
        }
    }

    public record ImportReport(int total, int created, int failed, List<ImportRow> rows) {
    }
}
