package ai.motoria.inspection.domain;

import java.math.BigDecimal;

/**
 * Repair cost range of a severity, from configuration (F2 design D4: the model does not estimate costs).
 */
public record CostRange(
        BigDecimal min,
        BigDecimal max,
        String currency) {
}
