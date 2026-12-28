package ai.motoria.vehiclereport.domain;

import ai.motoria.vehiclereport.domain.HealthyMileage.Assessment;
import ai.motoria.vehiclereport.domain.HealthyMileage.Basis;
import ai.motoria.vehiclereport.domain.HealthyMileage.Classification;
import ai.motoria.vehiclereport.domain.HealthyMileage.Rates;
import ai.motoria.vehiclereport.domain.HealthyMileage.Sample;
import ai.motoria.vehiclereport.domain.HealthyMileage.Segment;
import ai.motoria.vehiclereport.domain.HealthyMileage.Settings;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-informe-vehiculo: «kilometraje saludable», percentiles of the sample, the configured average and the edges. */
class HealthyMileageTest {

    private static final Settings SETTINGS = new Settings(15000, 0.5, 1.5, 30, 0.4, 3);
    private static final int YEAR = 2026;

    private static Rates configured() {
        return HealthyMileage.configured(SETTINGS, 4);
    }

    @Test
    void theConfiguredAverageGivesARangeAroundIt() {
        Rates rates = configured();
        assertEquals(Basis.CONFIGURED_AVERAGE, rates.basis());
        assertEquals(4, rates.sampleSize());
        assertEquals(7500, rates.low());
        assertEquals(15000, rates.median());
        assertEquals(22500, rates.high());
    }

    @Test
    void percentilesComeFromTheKilometersPerYearOfTheSample() {
        List<Sample> samples = new ArrayList<>();
        // 101 vehicles of 10 years: 0, 1 000, 2 000 ... 100 000 km, that is 0 to 10 000 km per year.
        for (int index = 0; index <= 100; index++) {
            samples.add(new Sample(10, index * 1000));
        }
        Rates rates = HealthyMileage.fromSample(samples, 30, Basis.SEGMENT).orElseThrow();
        assertEquals(Basis.SEGMENT, rates.basis());
        assertEquals(101, rates.sampleSize());
        assertEquals(1000, rates.low(), 0.001);
        assertEquals(5000, rates.median(), 0.001);
        assertEquals(9000, rates.high(), 0.001);
    }

    @Test
    void aSampleBelowTheMinimumIsNotUsed() {
        List<Sample> samples = new ArrayList<>();
        for (int index = 0; index < 29; index++) {
            samples.add(new Sample(5, 60000));
        }
        samples.add(new Sample(5, -10));
        samples.add(null);
        assertEquals(Optional.empty(), HealthyMileage.fromSample(samples, 30, Basis.MODEL_YEAR));
        assertEquals(Optional.empty(), HealthyMileage.fromSample(null, 30, Basis.MODEL_YEAR));
        assertTrue(HealthyMileage.fromSample(samples, 29, Basis.MODEL_YEAR).isPresent());
    }

    @Test
    void aMileageIsPlacedInTheRangeOfItsAge() {
        // Model year 2019 in 2026: 7.5 years, expected 56 250 to 168 750 km, median 112 500.
        Assessment expected = HealthyMileage.assess(110000, 2019, YEAR, configured(), SETTINGS, 15);
        assertEquals(Classification.EXPECTED, expected.classification());
        assertEquals(7.5, expected.ageYears());
        assertEquals(56250, expected.low());
        assertEquals(112500, expected.median());
        assertEquals(168750, expected.high());
        assertEquals(Classification.HIGH,
                HealthyMileage.assess(200000, 2019, YEAR, configured(), SETTINGS, 15).classification());
        assertEquals(Classification.LOW,
                HealthyMileage.assess(40000, 2019, YEAR, configured(), SETTINGS, 15).classification());
        // Below 40 % of the lower edge (22 500 km) in a vehicle of more than three years: a warning to verify.
        assertEquals(Classification.SUSPICIOUSLY_LOW,
                HealthyMileage.assess(15000, 2019, YEAR, configured(), SETTINGS, 15).classification());
    }

    @Test
    void theEdgesOfTheRangeBelongToTheExpectedRange() {
        assertEquals(Classification.EXPECTED,
                HealthyMileage.assess(56250, 2019, YEAR, configured(), SETTINGS, 15).classification());
        assertEquals(Classification.EXPECTED,
                HealthyMileage.assess(168750, 2019, YEAR, configured(), SETTINGS, 15).classification());
    }

    @Test
    void aVehicleOfTheCurrentYearIsNeverLowNorSuspicious() {
        Assessment brandNew = HealthyMileage.assess(0, YEAR, YEAR, configured(), SETTINGS, 15);
        assertEquals(Classification.EXPECTED, brandNew.classification());
        assertEquals(0.5, brandNew.ageYears());
        // A model year ahead of the calendar counts as the current year.
        assertEquals(Classification.EXPECTED,
                HealthyMileage.assess(300, YEAR + 1, YEAR, configured(), SETTINGS, 15).classification());
        assertEquals(Classification.HIGH,
                HealthyMileage.assess(40000, YEAR, YEAR, configured(), SETTINGS, 15).classification());
    }

    @Test
    void zeroKilometersInAnOldVehicleIsSuspiciousAndInAYoungOneOnlyLow() {
        assertEquals(Classification.SUSPICIOUSLY_LOW,
                HealthyMileage.assess(0, 2015, YEAR, configured(), SETTINGS, 15).classification());
        // Two years old (2.5): below the range, but too young for the warning.
        assertEquals(Classification.LOW,
                HealthyMileage.assess(0, 2024, YEAR, configured(), SETTINGS, 15).classification());
    }

    @Test
    void withoutModelYearOrMileageNothingIsClassifiedButTheBandIsStillDrawn() {
        Assessment noYear = HealthyMileage.assess(80000, null, YEAR, configured(), SETTINGS, 15);
        assertNull(noYear.classification());
        assertNull(noYear.ageYears());
        assertNull(noYear.low());
        assertEquals(16, noYear.band().size());

        Assessment noKm = HealthyMileage.assess(null, 2019, YEAR, configured(), SETTINGS, 15);
        assertNull(noKm.classification());
        assertEquals(112500, noKm.median());
        assertNull(HealthyMileage.assess(-5, 2019, YEAR, configured(), SETTINGS, 15).classification());
    }

    @Test
    void theBandCoversTheAgeOfAnOldVehicle() {
        Assessment old = HealthyMileage.assess(300000, 2000, YEAR, configured(), SETTINGS, 15);
        // 26.5 years: the band reaches 29 years.
        assertEquals(30, old.band().size());
        assertEquals(0, old.band().get(0).median());
        assertEquals(15000L * 29, old.band().get(29).median());
    }

    @Test
    void categoriesMapToTheirSegment() {
        assertEquals(Segment.CAR, Segment.of("CAR"));
        assertEquals(Segment.CAR, Segment.of(null));
        assertEquals(Segment.CAR, Segment.of("RV"));
        assertEquals(Segment.MOTORCYCLE, Segment.of("MOTORCYCLE"));
        assertEquals(Segment.MOTORCYCLE, Segment.of("ATV"));
        assertEquals(Segment.COMMERCIAL, Segment.of("TRUCK"));
        assertEquals(Segment.COMMERCIAL, Segment.of("VAN"));
    }
}
