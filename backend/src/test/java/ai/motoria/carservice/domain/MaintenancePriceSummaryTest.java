package ai.motoria.carservice.domain;

import ai.motoria.carservice.domain.MaintenancePriceSummary.Line;
import ai.motoria.carservice.domain.MaintenancePriceSummary.Offer;
import ai.motoria.carservice.domain.MaintenancePriceSummary.Result;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaintenancePriceSummaryTest {

    private static final UUID ROBLE = UUID.randomUUID();
    private static final UUID CERRO = UUID.randomUUID();
    private static final UUID CEIBA = UUID.randomUUID();
    private static final UUID LAGO = UUID.randomUUID();

    @Test
    void minimumMedianAndMaximumOfOnePricePerWorkshop() {
        Result result = MaintenancePriceSummary.summarize(List.of(
                offer(ROBLE, MaintenanceKind.OIL_CHANGE, 35000),
                // The same workshop sells a dearer oil too: only its lowest price counts.
                offer(ROBLE, MaintenanceKind.OIL_CHANGE, 60000),
                offer(CERRO, MaintenanceKind.OIL_CHANGE, 28000),
                offer(CEIBA, MaintenanceKind.OIL_CHANGE, 39000)), 3);

        assertEquals(0, result.withheld());
        Line oil = result.lines().get(0);
        assertEquals(MaintenanceKind.OIL_CHANGE, oil.kind());
        assertEquals(3, oil.workshops());
        assertEquals(new BigDecimal("28000"), oil.min());
        assertEquals(new BigDecimal("35000"), oil.median());
        assertEquals(new BigDecimal("39000"), oil.max());
    }

    @Test
    void theMedianOfAnEvenNumberIsTheMeanOfTheTwoInTheMiddle() {
        Result result = MaintenancePriceSummary.summarize(List.of(
                offer(ROBLE, MaintenanceKind.BRAKE_PADS, 48000), offer(CERRO, MaintenanceKind.BRAKE_PADS, 55000),
                offer(CEIBA, MaintenanceKind.BRAKE_PADS, 52000), offer(LAGO, MaintenanceKind.BRAKE_PADS, 70001)), 3);

        assertEquals(new BigDecimal("53500"), result.lines().get(0).median());
        assertEquals(new BigDecimal("48000"), result.lines().get(0).min());
        assertEquals(new BigDecimal("70001"), result.lines().get(0).max());
    }

    @Test
    void aKindWithFewerWorkshopsThanTheMinimumIsWithheldNeverShown() {
        List<Offer> offers = List.of(
                offer(ROBLE, MaintenanceKind.OIL_CHANGE, 35000), offer(CERRO, MaintenanceKind.OIL_CHANGE, 28000),
                offer(CEIBA, MaintenanceKind.OIL_CHANGE, 39000),
                offer(ROBLE, MaintenanceKind.TUNE_UP, 72000), offer(CERRO, MaintenanceKind.TUNE_UP, 82000),
                // Two prices of one workshop are one workshop.
                offer(CEIBA, MaintenanceKind.BATTERY, 66000), offer(CEIBA, MaintenanceKind.BATTERY, 90000));

        Result three = MaintenancePriceSummary.summarize(offers, 3);
        assertEquals(List.of(MaintenanceKind.OIL_CHANGE), three.lines().stream().map(Line::kind).toList());
        assertEquals(2, three.withheld());

        Result two = MaintenancePriceSummary.summarize(offers, 2);
        assertEquals(List.of(MaintenanceKind.OIL_CHANGE, MaintenanceKind.TUNE_UP),
                two.lines().stream().map(Line::kind).toList());
        assertEquals(1, two.withheld());
        assertEquals(new BigDecimal("77000"), two.lines().get(1).median());
    }

    @Test
    void nothingIsMadeUpWithoutOffers() {
        assertTrue(MaintenancePriceSummary.summarize(List.of(), 3).lines().isEmpty());
        assertTrue(MaintenancePriceSummary.summarize(null, 3).lines().isEmpty());
        List<Offer> broken = new ArrayList<>();
        broken.add(null);
        broken.add(new Offer(ROBLE, null, new BigDecimal("1000")));
        broken.add(new Offer(ROBLE, MaintenanceKind.COOLANT, BigDecimal.ZERO));
        Result result = MaintenancePriceSummary.summarize(broken, 0);
        assertTrue(result.lines().isEmpty());
        assertEquals(0, result.withheld());
    }

    @Test
    void aMinimumBelowOneCountsAsOne() {
        Result result = MaintenancePriceSummary.summarize(List.of(offer(ROBLE, MaintenanceKind.COOLANT, 30000)), 0);
        assertEquals(1, result.lines().size());
        assertEquals(new BigDecimal("30000"), result.lines().get(0).median());
    }

    @Test
    void aMaintenanceServiceNeedsItsKindAndOnlyThatCategoryHasOne() {
        UUID partner = UUID.randomUUID();
        CarService.Data detailing = CarServiceTestData.data(ServiceCategory.DETAILING,
                CarServiceTestData.prices(35000, 40000, 48000, 55000, 62000));
        CarService oil = CarService.create(partner, withKind(detailing, ServiceCategory.MAINTENANCE,
                MaintenanceKind.OIL_CHANGE));
        assertEquals(MaintenanceKind.OIL_CHANGE, oil.getMaintenanceKind());
        assertEquals(BookingMode.BOOK, oil.getBookingMode());

        assertEquals("maintenanceKind", assertThrows(IllegalArgumentException.class, () -> CarService.create(partner,
                withKind(detailing, ServiceCategory.MAINTENANCE, null))).getMessage());
        assertEquals("maintenanceKind", assertThrows(IllegalArgumentException.class, () -> CarService.create(partner,
                withKind(detailing, ServiceCategory.DETAILING, MaintenanceKind.OIL_CHANGE))).getMessage());
        assertTrue(ServiceCategory.allowedFor("WORKSHOP").contains(ServiceCategory.MAINTENANCE));
        assertTrue(ServiceCategory.allowedFor("DETAILING").stream().noneMatch(ServiceCategory.MAINTENANCE::equals));
    }

    private static CarService.Data withKind(CarService.Data base, ServiceCategory category, MaintenanceKind kind) {
        return new CarService.Data(category, base.title(), base.summary(), base.includes(), base.warranty(),
                base.durationMinutes(), base.prices(), false, null, List.of(), List.of(), List.of(),
                base.sortOrder(), kind);
    }

    private static Offer offer(UUID partner, MaintenanceKind kind, int price) {
        return new Offer(partner, kind, BigDecimal.valueOf(price));
    }
}
