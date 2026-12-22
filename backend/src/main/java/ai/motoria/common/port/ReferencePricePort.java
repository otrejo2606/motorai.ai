package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Implemented by {@code ai} for the price guide (add-bluebook): the reference prices an ADMIN loaded from the
 * backoffice (add-comparador-precio), active and in force, with the source they declared and its date. Read only.
 */
public interface ReferencePricePort {

    /**
     * References of a model and year: the ones loaded with that catalog model code, plus the ones without a code whose
     * brand and model text match (case-insensitive).
     */
    List<Reference> inForce(String countryCode, String catalogModelCode, String brand, String model, int modelYear,
                            LocalDate today);

    record Reference(BigDecimal price, String currency, String sourceName, LocalDate sourceDate) {
    }
}
