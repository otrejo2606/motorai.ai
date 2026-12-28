package ai.motoria.ai.service;

import java.math.BigDecimal;

/**
 * A reference price for the cold start (add-comparador-precio, design D3): loaded by an ADMIN or, in the future, read
 * from an external source with permission (gate 3.1). Already filtered by country, brand, model, currency and validity.
 *
 * @param ref        id of the row or of the external record, for traceability in ai_inference
 * @param mileageMin null when the source gives no mileage (then there is no mileage adjustment)
 */
public record ReferencePoint(
        String ref,
        BigDecimal price,
        int modelYear,
        Integer mileageMin,
        Integer mileageMax,
        String source) {

    /** Middle of the declared mileage range; null without range. */
    public Integer mileageMidpoint() {
        if (mileageMin == null || mileageMax == null) {
            return null;
        }
        return (int) (((long) mileageMin + (long) mileageMax) / 2L);
    }
}
