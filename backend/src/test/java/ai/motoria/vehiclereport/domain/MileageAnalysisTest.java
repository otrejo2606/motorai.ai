package ai.motoria.vehiclereport.domain;

import ai.motoria.vehiclereport.domain.MileageAnalysis.Point;
import ai.motoria.vehiclereport.domain.MileageAnalysis.Source;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-informe-vehiculo: a mileage lower than an earlier one is an «inconsistencia de kilometraje». */
class MileageAnalysisTest {

    private static Point point(String date, int km, Source source) {
        return new Point(Instant.parse(date + "T12:00:00Z"), km, source);
    }

    @Test
    void aMileageThatOnlyGrowsHasNoInconsistency() {
        MileageAnalysis.Result result = MileageAnalysis.analyze(List.of(
                point("2025-03-01", 92000, Source.LISTING_DECLARED),
                point("2024-01-10", 80000, Source.LISTING_DECLARED),
                point("2026-02-01", 105000, Source.INSPECTION_MEASURED)), 1000);
        assertTrue(result.inconsistencies().isEmpty());
        assertEquals(List.of(80000, 92000, 105000), result.points().stream().map(Point::km).toList());
    }

    @Test
    void aLaterListingWithLessMileageIsFlaggedWithTheDrop() {
        MileageAnalysis.Result result = MileageAnalysis.analyze(List.of(
                point("2024-01-10", 148000, Source.LISTING_DECLARED),
                point("2026-05-01", 96000, Source.LISTING_DECLARED)), 1000);
        assertEquals(1, result.inconsistencies().size());
        MileageAnalysis.Inconsistency inconsistency = result.inconsistencies().get(0);
        assertEquals(148000, inconsistency.earlier().km());
        assertEquals(96000, inconsistency.later().km());
        assertEquals(52000, inconsistency.dropKm());
    }

    @Test
    void aDropBetweenAnInspectionAndALaterListingIsAlsoFlagged() {
        MileageAnalysis.Result result = MileageAnalysis.analyze(List.of(
                point("2025-06-01", 120500, Source.INSPECTION_MEASURED),
                point("2025-09-01", 121000, Source.TECHNICAL_REVIEW),
                point("2026-01-01", 99000, Source.LISTING_DECLARED),
                point("2026-03-01", 100000, Source.LISTING_DECLARED)), 1000);
        // Both later points are below the highest reading seen before them.
        assertEquals(2, result.inconsistencies().size());
        assertEquals(Source.TECHNICAL_REVIEW, result.inconsistencies().get(0).earlier().source());
    }

    @Test
    void aDropWithinTheToleranceIsNotReported() {
        MileageAnalysis.Result result = MileageAnalysis.analyze(List.of(
                point("2025-06-01", 120500, Source.INSPECTION_MEASURED),
                point("2025-09-01", 120000, Source.LISTING_DECLARED)), 1000);
        assertTrue(result.inconsistencies().isEmpty());
    }

    @Test
    void pointsWithoutDateOrWithNegativeMileageAreIgnored() {
        List<Point> points = new ArrayList<>();
        points.add(null);
        points.add(new Point(null, 5000, Source.LISTING_DECLARED));
        points.add(point("2025-01-01", -1, Source.LISTING_DECLARED));
        MileageAnalysis.Result result = MileageAnalysis.analyze(points, 0);
        assertTrue(result.points().isEmpty());
        assertTrue(result.inconsistencies().isEmpty());
    }
}
