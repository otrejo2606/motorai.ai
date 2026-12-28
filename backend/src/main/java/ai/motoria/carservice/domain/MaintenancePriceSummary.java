package ai.motoria.carservice.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Summary of what the workshops charge for each kind of maintenance (add-costo-de-uso): minimum, median and maximum
 * of one price per workshop (its lowest for the kind and the size), only for the kinds with at least
 * {@code minWorkshops} workshops. Nothing is estimated nor filled in. Pure, tested by
 * {@code MaintenancePriceSummaryTest}.
 */
public final class MaintenancePriceSummary {

    /** One published price: a workshop, a kind and the amount for the size. */
    public record Offer(UUID partnerId, MaintenanceKind kind, BigDecimal price) {
    }

    public record Line(MaintenanceKind kind, BigDecimal min, BigDecimal median, BigDecimal max, int workshops) {
    }

    /**
     * @param lines    kinds with enough workshops, in the order of {@link MaintenanceKind}
     * @param withheld kinds with some price but fewer workshops than the minimum
     */
    public record Result(List<Line> lines, int withheld) {
    }

    private MaintenancePriceSummary() {
    }

    public static Result summarize(List<Offer> offers, int minWorkshops) {
        int minimum = Math.max(1, minWorkshops);
        Map<MaintenanceKind, Map<UUID, BigDecimal>> lowest = new EnumMap<>(MaintenanceKind.class);
        if (offers != null) {
            for (Offer offer : offers) {
                if (offer == null || offer.kind() == null || offer.partnerId() == null || offer.price() == null
                        || offer.price().signum() <= 0) {
                    continue;
                }
                lowest.computeIfAbsent(offer.kind(), kind -> new java.util.HashMap<>())
                        .merge(offer.partnerId(), offer.price(), BigDecimal::min);
            }
        }
        List<Line> lines = new ArrayList<>();
        int withheld = 0;
        for (Map.Entry<MaintenanceKind, Map<UUID, BigDecimal>> entry : lowest.entrySet()) {
            List<BigDecimal> prices = entry.getValue().values().stream().sorted().toList();
            if (prices.size() < minimum) {
                withheld++;
                continue;
            }
            lines.add(new Line(entry.getKey(), prices.get(0), median(prices), prices.get(prices.size() - 1),
                    prices.size()));
        }
        return new Result(List.copyOf(lines), withheld);
    }

    /** Median of a sorted list: the middle one, or the mean of the two in the middle rounded to the unit. */
    static BigDecimal median(List<BigDecimal> sorted) {
        int size = sorted.size();
        if (size % 2 == 1) {
            return sorted.get(size / 2);
        }
        return sorted.get(size / 2 - 1).add(sorted.get(size / 2))
                .divide(BigDecimal.valueOf(2), 0, RoundingMode.HALF_UP);
    }
}
