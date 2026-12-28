package ai.motoria.vehiclereport.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Mileage of a vehicle along time, from what Motoria has: the mileage each listing declared, the odometer its
 * inspections measured and the one printed on a confirmed TIVE card. A point lower than an earlier one (beyond the
 * tolerance) is an «inconsistencia de kilometraje»: a fact about the numbers Motoria holds, not an accusation.
 */
public final class MileageAnalysis {

    public enum Source {
        /** Declared by the seller in a listing. */
        LISTING_DECLARED,
        /** Read from the odometer in an inspection (photo read by the AI or typed by the analyst). */
        INSPECTION_MEASURED,
        /** Printed on the TIVE card of the technical review (DEKRA) that Motoria confirmed. */
        TECHNICAL_REVIEW
    }

    public record Point(Instant at, int km, Source source) {
    }

    /** @param dropKm how much lower the later point is */
    public record Inconsistency(Point earlier, Point later, int dropKm) {
    }

    public record Result(List<Point> points, List<Inconsistency> inconsistencies) {
    }

    private MileageAnalysis() {
    }

    /**
     * @param toleranceKm slack for rounding and reading differences; a drop within it is not reported
     */
    public static Result analyze(List<Point> points, int toleranceKm) {
        List<Point> ordered = points.stream()
                .filter(point -> point != null && point.at() != null && point.km() >= 0)
                .sorted(Comparator.comparing(Point::at).thenComparing(Point::km))
                .toList();
        int tolerance = Math.max(0, toleranceKm);
        List<Inconsistency> inconsistencies = new ArrayList<>();
        Point highest = null;
        for (Point point : ordered) {
            if (highest != null && point.km() < highest.km() - tolerance) {
                inconsistencies.add(new Inconsistency(highest, point, highest.km() - point.km()));
            }
            if (highest == null || point.km() > highest.km()) {
                highest = point;
            }
        }
        return new Result(ordered, List.copyOf(inconsistencies));
    }
}
