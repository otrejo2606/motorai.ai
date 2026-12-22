package ai.motoria.vehiclereport.service;

import ai.motoria.common.port.VehicleListingHistoryPort;
import ai.motoria.common.port.VehicleListingHistoryPort.MileageSample;
import ai.motoria.vehiclereport.domain.SectionStatus;
import ai.motoria.vehiclereport.dto.VehicleReportViews.HealthyMileageView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-informe-vehiculo: the comparison goes from the most specific group with enough listings to the most general, and
 * the answer says which one was used and with how many vehicles.
 */
class HealthyMileageServiceTest {

    private static final int YEAR = LocalDate.now().getYear();

    private final VehicleListingHistoryPort listings = mock(VehicleListingHistoryPort.class);
    private final List<MileageSample> samples = new ArrayList<>();
    private HealthyMileageService service;

    @BeforeEach
    void setUp() {
        service = new HealthyMileageService();
        service.listingHistoryPort = listings;
        service.settings = new VehicleReportSettings();
        service.settings.zone = "UTC";
        when(listings.mileageSamples("CR")).thenReturn(samples);
    }

    /** {@code count} listings of a model year observed now, all with the same kilometers per year. */
    private void add(int count, String category, String brand, String model, String bodyType, int modelYear,
                     int kmPerYear) {
        double age = YEAR - modelYear + 0.5;
        for (int index = 0; index < count; index++) {
            samples.add(new MileageSample(category, brand, model, bodyType, modelYear, (int) (kmPerYear * age), YEAR));
        }
    }

    private HealthyMileageView assess(String category, String bodyType, String brand, String model, Integer year,
                                      Integer km) {
        return service.assess(new HealthyMileageService.Subject(category, bodyType, brand, model, year, km,
                "LISTING_DECLARED", Instant.now()));
    }

    @Test
    void firstTheSameMakeModelAndYear() {
        int year = YEAR - 7;
        add(30, "CAR", "Hyundai", "Tucson", "SUV", year, 12000);
        add(40, "CAR", "Toyota", "RAV4", "SUV", year, 20000);
        HealthyMileageView view = assess("CAR", "SUV", " hyundai ", "TUCSON", year, 90000);
        assertEquals("MODEL_YEAR", view.basis());
        assertEquals(30, view.sampleSize());
        assertEquals("hyundai", view.comparedBrand().trim());
        assertEquals(year, view.comparedModelYear());
        assertNull(view.comparedBodyType());
        assertEquals(90000, view.median());
        assertEquals("EXPECTED", view.classification());
        assertEquals(12000, view.kmPerYear());
        assertEquals(SectionStatus.DISPONIBLE, view.meta().status());
    }

    @Test
    void theVehiclesOwnListingIsLeftOutOfTheGroup() {
        int year = YEAR - 7;
        add(30, "CAR", "Hyundai", "Tucson", "SUV", year, 12000);
        int ownKm = samples.get(0).mileage();
        HealthyMileageView view = service.assess(new HealthyMileageService.Subject("CAR", "SUV", "Hyundai", "Tucson",
                year, ownKm, "LISTING_DECLARED", Instant.now(), ownKm));
        // 29 others are left: no longer enough to compare with, and the count says so.
        assertEquals("CONFIGURED_AVERAGE", view.basis());
        assertEquals(29, view.sampleSize());
    }

    @Test
    void thenTheSameBodyTypeAndASimilarAge() {
        int year = YEAR - 7;
        add(10, "CAR", "Hyundai", "Tucson", "SUV", year, 12000);
        add(15, "CAR", "Toyota", "RAV4", "SUV", year + 1, 12000);
        add(10, "CAR", "Kia", "Sportage", "SUV", year - 1, 12000);
        add(60, "CAR", "Toyota", "Yaris", "SEDAN", year, 30000);
        add(60, "CAR", "Toyota", "RAV4", "SUV", year - 5, 30000);
        HealthyMileageView view = assess("CAR", "SUV", "Hyundai", "Tucson", year, 200000);
        assertEquals("BODY_AGE", view.basis());
        assertEquals(35, view.sampleSize());
        assertEquals("SUV", view.comparedBodyType());
        assertEquals(7, view.comparedAgeYears());
        assertNull(view.comparedBrand());
        assertEquals("HIGH", view.classification());
    }

    @Test
    void thenTheWholeSegmentAndNeverAnotherSegment() {
        int year = YEAR - 4;
        add(20, "CAR", "Toyota", "Yaris", "SEDAN", year - 6, 10000);
        add(15, "CAR", "Suzuki", "Swift", "HATCHBACK", year + 2, 10000);
        add(200, "MOTORCYCLE", "Honda", "XR150", "DUAL_SPORT", year, 3000);
        HealthyMileageView view = assess("CAR", "SUV", "Hyundai", "Tucson", year, 45000);
        assertEquals("SEGMENT", view.basis());
        assertEquals(35, view.sampleSize());
        assertEquals("CAR", view.segment());
        assertEquals(45000, view.median());
        assertNull(view.comparedBodyType());
        assertNull(view.comparedAgeYears());
    }

    @Test
    void withoutEnoughListingsTheConfiguredAverageIsUsedAndSaidSo() {
        add(12, "CAR", "Toyota", "Yaris", "SEDAN", YEAR - 3, 10000);
        HealthyMileageView view = assess("CAR", "SEDAN", "Toyota", "Yaris", YEAR - 3, 52500);
        assertEquals("CONFIGURED_AVERAGE", view.basis());
        // The listings Motoria had, though not enough, are still reported.
        assertEquals(12, view.sampleSize());
        assertEquals(30, view.minSample());
        assertEquals(52500, view.median());
        assertEquals("EXPECTED", view.classification());

        HealthyMileageView motorcycle = assess("MOTORCYCLE", null, "Honda", "XR150", YEAR - 3, 21000);
        assertEquals("MOTORCYCLE", motorcycle.segment());
        assertEquals(21000, motorcycle.median());
        assertEquals(0, motorcycle.sampleSize());
        assertEquals(87500, assess("TRUCK", null, "Isuzu", "NPR", YEAR - 3, 1).median());
    }

    @Test
    void withoutYearOrMileageThereIsNoConclusion() {
        HealthyMileageView noYear = assess("CAR", null, "Toyota", "Yaris", null, 50000);
        assertNull(noYear.classification());
        assertEquals(SectionStatus.SIN_DATOS, noYear.meta().status());
        assertEquals("MODEL_YEAR_UNKNOWN", noYear.meta().reason());
        assertNull(noYear.kmPerYear());

        HealthyMileageView noKm = assess("CAR", null, "Toyota", "Yaris", YEAR - 2, null);
        assertNull(noKm.classification());
        assertEquals("MILEAGE_UNKNOWN", noKm.meta().reason());
        assertNull(noKm.kmSource());
    }

    @Test
    void theListingsAreReadOnceAndKeptInMemory() {
        assess("CAR", null, "Toyota", "Yaris", YEAR - 2, 1000);
        assess("CAR", null, "Toyota", "Yaris", YEAR - 2, 1000);
        verify(listings, times(1)).mileageSamples("CR");
    }

    @Test
    void aFailingReadFallsBackToTheConfiguredAverage() {
        when(listings.mileageSamples("CR")).thenThrow(new IllegalStateException("no database"));
        assertEquals("CONFIGURED_AVERAGE", assess("CAR", null, "Toyota", "Yaris", YEAR - 2, 1000).basis());
    }
}
