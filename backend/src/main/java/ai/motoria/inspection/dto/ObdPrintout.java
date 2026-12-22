package ai.motoria.inspection.dto;

import ai.motoria.common.port.ObdProtocol;
import ai.motoria.inspection.domain.DtcSeverity;
import ai.motoria.inspection.domain.DtcSystem;
import ai.motoria.inspection.domain.ObdCodeOrigin;
import ai.motoria.inspection.domain.ObdCodeStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Data of the printed OBD report (add-lectura-obd, design D7). Plate, VIN and analyst notes only travel for the seller
 * and the backoffice ({@code full}); the public version never carries them, like the buyer report.
 *
 * @param readAt when the scanner report was imported, otherwise when the capture was submitted
 */
public record ObdPrintout(
        UUID inspectionId,
        boolean full,
        String brand,
        String model,
        String year,
        String plate,
        String vin,
        String partnerName,
        Instant readAt,
        Integer odometerKm,
        ObdProtocol protocol,
        List<Line> codes,
        String analystNotes,
        List<String> sources,
        boolean aiUsed) {

    /**
     * @param catalogDescription description of Motoria's catalog; null when the catalog does not have the code
     * @param scannerDescription the scanner's (or the workshop's) own text, as written
     */
    public record Line(
            String code,
            String faultByte,
            ObdCodeStatus status,
            DtcSystem system,
            String catalogDescription,
            String scannerDescription,
            DtcSeverity severity,
            ObdCodeOrigin origin,
            boolean critical) {
    }

    /** Active codes of a severity. */
    public long count(DtcSeverity severity) {
        return codes.stream().filter(line -> line.severity() == severity && line.status().countsAsActive()).count();
    }
}
