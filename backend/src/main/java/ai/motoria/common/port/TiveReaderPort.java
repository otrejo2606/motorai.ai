package ai.motoria.common.port;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Implemented by {@code ai} (use case TIVE_READING, add-lectura-tive-dekra design D2). Reads a TIVE card of DEKRA from
 * a photo or the pages of a scanned PDF. The answer is only a proposal: the inspection module normalizes every field
 * with the same rules as the text reading, validates it against the listing, and an analyst confirms it. Never throws
 * for a model failure: the result says {@code ok = false}.
 */
public interface TiveReaderPort {

    TiveReading read(Request request);

    /**
     * @param imagesBase64 photo (JPEG, PNG, WEBP or HEIC) or PNG pages of a scanned PDF, in base64
     */
    record Request(UUID listingId, List<String> imagesBase64) {
    }

    /** @param rating LEVE, GRAVE or MUY GRAVE as the model read it */
    record Defect(String code, String group, String description, String rating) {
    }

    /** @param kind OPACITY, SUSPENSION, ALIGNMENT, BRAKES or OTHER */
    record Measurement(String kind, String value) {
    }

    /**
     * @param fields    cardNumber, plate, vin, brand, style, model, modelYear, previousOdometerKm, odometerKm,
     *                  inspectionDate, reinspectionDeadline, validUntil, result, serviceType, station (text as read)
     * @param errorCode stable code when {@code ok} is false (AI_PROVIDER_UNAVAILABLE, AI_OUTPUT_INVALID...)
     */
    record TiveReading(boolean ok, String errorCode, UUID inferenceId, Map<String, String> fields, List<Defect> defects,
                       List<Measurement> measurements) {

        public static TiveReading failed(UUID inferenceId, String errorCode) {
            return new TiveReading(false, errorCode, inferenceId, Map.of(), List.of(), List.of());
        }
    }
}
