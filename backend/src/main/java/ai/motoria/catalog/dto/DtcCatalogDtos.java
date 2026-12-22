package ai.motoria.catalog.dto;

import ai.motoria.common.port.ObdProtocol;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Requests and views of the trouble code catalog (add-lectura-obd, design D1 and D5).
 */
public final class DtcCatalogDtos {

    private DtcCatalogDtos() {
    }

    /**
     * One row of the import. {@code make} is the make code of the vehicle catalog (TOYOTA, MERCEDES-BENZ); empty only
     * for a generic OBD-II code of the standard. System and severity are optional.
     */
    public record DtcRow(
            @NotNull ObdProtocol protocol,
            @Size(max = 40) String make,
            @Min(1950) @Max(2100) Integer yearFrom,
            @Min(1950) @Max(2100) Integer yearTo,
            @NotBlank @Size(max = 10) String code,
            @Size(max = 12) String system,
            @NotBlank @Size(max = 300) String description,
            @Size(max = 10) String severity,
            @NotBlank @Size(max = 120) String source) {
    }

    /**
     * Bulk load: all rows or none. With {@code replaceSource}, the active entries of that source are deactivated first
     * and the rows of the load activate their own again.
     */
    public record ImportDtcCodes(
            @NotNull @Size(min = 1, max = 1000) List<@NotNull @Valid DtcRow> rows,
            @Size(max = 120) String replaceSource) {
    }

    public record UpdateDtcCode(
            @NotBlank @Size(max = 300) String description,
            @Size(max = 10) String severity,
            @NotNull Boolean active) {
    }

    public record DtcCodeView(
            UUID id,
            ObdProtocol protocol,
            String makeCode,
            String makeName,
            Integer yearFrom,
            Integer yearTo,
            String code,
            String system,
            String description,
            String severity,
            String source,
            boolean active,
            Instant updatedAt,
            String updatedBy) {
    }

    public record ImportResult(int created, int updated, int deactivated) {
    }
}
