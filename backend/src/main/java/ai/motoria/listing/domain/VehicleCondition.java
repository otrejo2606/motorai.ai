package ai.motoria.listing.domain;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.listing.exception.ListingErrorCodes;

import java.util.List;

/**
 * General condition of the vehicle declared by the seller (add-busqueda-dinamica, design D7). Never verified by
 * Motoria: the portal labels it "Declarado por el vendedor". Null means "not declared".
 */
public enum VehicleCondition {
    EXCELLENT,
    VERY_GOOD,
    GOOD,
    FAIR,
    FOR_REPAIR;

    /**
     * Parses the code sent by the seller. Blank is "not declared"; an unknown code gives
     * {@code LISTING_CONDITION_UNKNOWN} (HTTP 400) with the code as detail.
     */
    public static VehicleCondition parse(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String normalized = code.trim();
        for (VehicleCondition value : values()) {
            if (value.name().equals(normalized)) {
                return value;
            }
        }
        throw new InvalidRequestException(ListingErrorCodes.LISTING_CONDITION_UNKNOWN,
                "Unknown vehicle condition", List.of(normalized));
    }
}
