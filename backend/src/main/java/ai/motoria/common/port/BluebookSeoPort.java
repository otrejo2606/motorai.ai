package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Implemented by {@code bluebook} for the pages search engines read (add-bluebook): only the groups with enough
 * sample, so that no page without figures gets indexed. Aggregates only.
 */
public interface BluebookSeoPort {

    /** Models and years with enough sample in the last daily snapshot; {@code modelYear} 0 is the whole model. */
    List<GuideEntry> indexable();

    /**
     * Current figures of a model ({@code modelYear} null) or of one of its years; empty below the minimum sample.
     */
    Optional<GuideFigures> figures(String makeKey, String modelKey, Integer modelYear);

    record GuideEntry(String makeKey, String modelKey, String brand, String model, int modelYear,
                      LocalDate snapshotDate) {
    }

    /** Prices in colones, rounded. */
    record GuideFigures(String brand, String model, Integer modelYear, int listings, BigDecimal average,
                        BigDecimal median, BigDecimal low, BigDecimal high, Integer mileageMedian) {
    }
}
