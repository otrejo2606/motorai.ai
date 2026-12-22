package ai.motoria.common.port;

import java.util.List;
import java.util.UUID;

/**
 * Implemented by {@code ai} (use case OBD_REPORT_READING, add-lectura-obd design D2). Reads a scanner report the rules
 * could not read: a photo of the scanner screen or of a printed report, a scanned PDF, or a text where the rules found
 * no code. The answer is only a proposal: the inspection module validates every code with the same format rules and
 * the workshop confirms it in the preview. Never throws for a model failure: the result says {@code ok = false}.
 */
public interface ObdReportReaderPort {

    ObdReading read(Request request);

    /**
     * @param text          text of the report, null for images
     * @param imagesBase64  images (JPEG, PNG, WEBP or HEIC, or PNG pages of a scanned PDF) in base64
     */
    record Request(UUID inspectionId, ObdProtocol protocol, String text, List<String> imagesBase64) {
    }

    /**
     * @param status ACTIVE, PERMANENT, PENDING, HISTORY or UNKNOWN as the model read it (validated by the caller)
     */
    record Code(String code, String status, String scannerDescription) {
    }

    /**
     * @param errorCode stable code when {@code ok} is false (AI_PROVIDER_UNAVAILABLE, AI_OUTPUT_INVALID...)
     */
    record ObdReading(boolean ok, String errorCode, UUID inferenceId, List<Code> codes, String vin, Integer odometerKm) {

        public static ObdReading failed(UUID inferenceId, String errorCode) {
            return new ObdReading(false, errorCode, inferenceId, List.of(), null, null);
        }
    }
}
